// Minimal single-owner OAuth 2.1 authorization server for the remote Zafiro MCP.
// Built on the SDK's OAuthServerProvider: the SDK handles PKCE, discovery and client auth;
// this file adds the owner approval step (ZAFIRO_ADMIN_SECRET) and token storage.
import { createHash, randomBytes, randomUUID, timingSafeEqual } from "node:crypto";
import { chmodSync, existsSync, mkdirSync, readFileSync, renameSync, writeFileSync } from "node:fs";
import { homedir } from "node:os";
import { join } from "node:path";
import { InvalidClientMetadataError, InvalidGrantError, InvalidTokenError } from "@modelcontextprotocol/sdk/server/auth/errors.js";

export const ACCESS_TOKEN_TTL_S = 3600;
export const REFRESH_TOKEN_TTL_S = 30 * 24 * 3600;
const CODE_TTL_MS = 5 * 60_000;
const PENDING_TTL_MS = 10 * 60_000;
const MAX_CLIENTS = 50;
const MAX_PENDING = 50;
const MAX_ATTEMPTS_PER_REQUEST = 5;
const GLOBAL_FAIL_LIMIT = 10;
const GLOBAL_FAIL_WINDOW_MS = 15 * 60_000;

const sha256 = (v) => createHash("sha256").update(v).digest("hex");
const newToken = () => randomBytes(32).toString("base64url");
const nowS = () => Math.floor(Date.now() / 1000);

export function defaultStateDir() {
  return process.env.ZAFIRO_STATE_DIR || join(homedir(), ".config", "zafiro-mcp");
}

/** Only claude.ai / claude.com callbacks over https, plus loopback http for local testing. */
export function isAllowedRedirectUri(value) {
  let u;
  try {
    u = new URL(value);
  } catch {
    return false;
  }
  if (u.username || u.password || u.hash) return false;
  if (u.protocol === "https:") return u.hostname === "claude.ai" || u.hostname === "claude.com";
  if (u.protocol === "http:") return u.hostname === "localhost" || u.hostname === "127.0.0.1";
  return false;
}

const escapeHtml = (s) =>
  String(s).replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[c]);

function safeEqual(a, b) {
  const ha = createHash("sha256").update(String(a)).digest();
  const hb = createHash("sha256").update(String(b)).digest();
  return timingSafeEqual(ha, hb);
}

export class ZafiroOAuthProvider {
  #adminSecret;
  #stateDir;
  #file;
  #clients = new Map();
  #refresh = new Map(); // sha256(refresh token) -> { clientId, scopes, resource, expiresAt }
  #access = new Map(); // sha256(access token) -> AuthInfo (memory only)
  #codes = new Map(); // sha256(code) -> { clientId, challenge, redirectUri, scopes, resource, expiresAt }
  #pending = new Map(); // txn -> { clientId, params, expiresAt, attempts }
  #failures = [];
  #persist;

  constructor({ adminSecret, stateDir = defaultStateDir(), persist = true } = {}) {
    if (typeof adminSecret !== "string" || adminSecret.length < 16) {
      throw new Error("ZAFIRO_ADMIN_SECRET es obligatoria y debe tener al menos 16 caracteres.");
    }
    this.#adminSecret = adminSecret;
    this.#stateDir = stateDir;
    this.#file = join(stateDir, "oauth-state.json");
    this.#persist = persist;
    if (persist) this.#load();
  }

  #load() {
    if (!existsSync(this.#file)) return;
    try {
      const data = JSON.parse(readFileSync(this.#file, "utf8"));
      for (const c of data.clients ?? []) this.#clients.set(c.client_id, c);
      for (const [k, v] of Object.entries(data.refresh ?? {})) if (v.expiresAt > nowS()) this.#refresh.set(k, v);
    } catch {
      // A corrupt state file just means the owner has to approve again.
    }
  }

  #save() {
    if (!this.#persist) return;
    mkdirSync(this.#stateDir, { recursive: true, mode: 0o700 });
    const tmp = `${this.#file}.${process.pid}.tmp`;
    const data = { clients: [...this.#clients.values()], refresh: Object.fromEntries(this.#refresh) };
    writeFileSync(tmp, JSON.stringify(data), { mode: 0o600 });
    chmodSync(tmp, 0o600);
    renameSync(tmp, this.#file);
  }

  get clientsStore() {
    return {
      getClient: (id) => this.#clients.get(id),
      registerClient: (client) => {
        const uris = client.redirect_uris ?? [];
        if (!uris.length || !uris.every((u) => isAllowedRedirectUri(String(u)))) {
          throw new InvalidClientMetadataError("redirect_uris no permitido: solo callbacks de claude.ai y claude.com (https) o localhost.");
        }
        const full = { ...client, client_id: client.client_id ?? randomUUID(), client_id_issued_at: client.client_id_issued_at ?? nowS() };
        if (this.#clients.size >= MAX_CLIENTS) this.#clients.delete(this.#clients.keys().next().value);
        this.#clients.set(full.client_id, full);
        this.#save();
        return full;
      },
    };
  }

  #prune() {
    const now = Date.now();
    for (const [k, v] of this.#codes) if (v.expiresAt < now) this.#codes.delete(k);
    for (const [k, v] of this.#pending) if (v.expiresAt < now) this.#pending.delete(k);
    for (const [k, v] of this.#access) if (v.expiresAt < nowS()) this.#access.delete(k);
    this.#failures = this.#failures.filter((t) => t > now - GLOBAL_FAIL_WINDOW_MS);
  }

  #page(res, status, { txn, client, params, error }) {
    const host = (() => {
      try {
        return new URL(params.redirectUri).host;
      } catch {
        return "?";
      }
    })();
    res.status(status);
    res.setHeader("Content-Type", "text/html; charset=utf-8");
    res.setHeader("Cache-Control", "no-store");
    res.setHeader("X-Frame-Options", "DENY");
    res.setHeader("Content-Security-Policy", "default-src 'none'; style-src 'unsafe-inline'; frame-ancestors 'none'");
    res.setHeader("Referrer-Policy", "no-referrer");
    res.send(`<!doctype html>
<html lang="es"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Zafiro: aprobar conexión</title>
<style>body{font-family:system-ui,sans-serif;max-width:28rem;margin:3rem auto;padding:0 1rem;color:#111}
input,button{font:inherit;padding:.6rem;width:100%;box-sizing:border-box;margin-top:.5rem}
button{background:#1a56db;color:#fff;border:0;border-radius:.4rem;cursor:pointer}.err{color:#b00020}.box{background:#f4f4f5;padding:.7rem;border-radius:.4rem}</style></head>
<body><h1>Zafiro</h1>
<p>Una aplicación pide acceso a tu teléfono a través de Zafiro.</p>
<div class="box"><b>Aplicación:</b> ${escapeHtml(client.client_name ?? "(sin nombre)")}<br><b>Vuelve a:</b> ${escapeHtml(host)}</div>
<p>Podrá pedirle al teléfono abrir apps, poner alarmas, listar apps, leer notificaciones y preparar llamadas o mensajes (el teléfono te pedirá confirmar estos dos últimos).</p>
<p>Si no iniciaste tú esta conexión, cierra esta página.</p>
${error ? `<p class="err">${escapeHtml(error)}</p>` : ""}
<form method="post" action="/consent" autocomplete="off">
<input type="hidden" name="txn" value="${escapeHtml(txn)}">
<label>Clave de aprobación (ZAFIRO_ADMIN_SECRET)<input type="password" name="secret" required autofocus></label>
<button type="submit">Aprobar</button>
</form></body></html>`);
  }

  async authorize(client, params, res) {
    this.#prune();
    if (this.#pending.size >= MAX_PENDING) {
      res.status(429).type("text/plain").send("Demasiadas solicitudes pendientes. Inténtalo más tarde.");
      return;
    }
    const txn = newToken();
    this.#pending.set(txn, { clientId: client.client_id, params, expiresAt: Date.now() + PENDING_TTL_MS, attempts: 0 });
    this.#page(res, 200, { txn, client, params });
  }

  /** Handles the POST of the approval form. Returns nothing; writes the response. */
  consent(req, res) {
    this.#prune();
    const { txn, secret } = req.body ?? {};
    const pending = typeof txn === "string" ? this.#pending.get(txn) : undefined;
    if (!pending) {
      res.status(400).type("text/plain").send("Solicitud caducada o desconocida. Vuelve a empezar desde Claude.");
      return;
    }
    const client = this.#clients.get(pending.clientId);
    if (this.#failures.length >= GLOBAL_FAIL_LIMIT) {
      res.status(429).type("text/plain").send("Demasiados intentos fallidos. Espera 15 minutos.");
      return;
    }
    if (typeof secret !== "string" || !safeEqual(secret, this.#adminSecret)) {
      this.#failures.push(Date.now());
      pending.attempts += 1;
      if (pending.attempts >= MAX_ATTEMPTS_PER_REQUEST) {
        this.#pending.delete(txn);
        res.status(403).type("text/plain").send("Clave incorrecta demasiadas veces. Vuelve a empezar desde Claude.");
        return;
      }
      this.#page(res, 403, { txn, client, params: pending.params, error: "Clave incorrecta." });
      return;
    }
    this.#pending.delete(txn);
    const code = newToken();
    const { params } = pending;
    this.#codes.set(sha256(code), {
      clientId: client.client_id,
      challenge: params.codeChallenge,
      redirectUri: params.redirectUri,
      scopes: params.scopes ?? [],
      resource: params.resource?.href,
      expiresAt: Date.now() + CODE_TTL_MS,
    });
    const target = new URL(params.redirectUri);
    target.searchParams.set("code", code);
    if (params.state !== undefined) target.searchParams.set("state", params.state);
    res.setHeader("Cache-Control", "no-store");
    res.setHeader("Referrer-Policy", "no-referrer");
    res.redirect(303, target.href);
  }

  #takeCode(client, authorizationCode) {
    this.#prune();
    const key = sha256(authorizationCode);
    const entry = this.#codes.get(key);
    if (!entry || entry.clientId !== client.client_id) throw new InvalidGrantError("Código de autorización inválido o caducado.");
    return { key, entry };
  }

  async challengeForAuthorizationCode(client, authorizationCode) {
    return this.#takeCode(client, authorizationCode).entry.challenge;
  }

  async exchangeAuthorizationCode(client, authorizationCode, _codeVerifier, redirectUri) {
    const { key, entry } = this.#takeCode(client, authorizationCode);
    this.#codes.delete(key); // single use
    if (redirectUri !== undefined && redirectUri !== entry.redirectUri) throw new InvalidGrantError("redirect_uri no coincide.");
    return this.#issue(client.client_id, entry.scopes, entry.resource);
  }

  async exchangeRefreshToken(client, refreshToken, scopes) {
    this.#prune();
    const key = sha256(refreshToken);
    const entry = this.#refresh.get(key);
    if (!entry || entry.clientId !== client.client_id || entry.expiresAt < nowS()) {
      throw new InvalidGrantError("Refresh token inválido o caducado.");
    }
    const granted = scopes?.length ? scopes.filter((s) => entry.scopes.includes(s)) : entry.scopes;
    this.#refresh.delete(key); // rotation
    return this.#issue(client.client_id, granted, entry.resource);
  }

  #issue(clientId, scopes, resource) {
    const access = newToken();
    const refresh = newToken();
    this.#access.set(sha256(access), {
      token: "redacted",
      clientId,
      scopes,
      expiresAt: nowS() + ACCESS_TOKEN_TTL_S,
      ...(resource ? { resource: new URL(resource) } : {}),
    });
    this.#refresh.set(sha256(refresh), { clientId, scopes, resource, expiresAt: nowS() + REFRESH_TOKEN_TTL_S });
    this.#save();
    return {
      access_token: access,
      token_type: "Bearer",
      expires_in: ACCESS_TOKEN_TTL_S,
      refresh_token: refresh,
      ...(scopes.length ? { scope: scopes.join(" ") } : {}),
    };
  }

  async verifyAccessToken(token) {
    this.#prune();
    const info = this.#access.get(sha256(token));
    if (!info || info.expiresAt < nowS()) throw new InvalidTokenError("Token inválido o caducado.");
    return info;
  }

  async revokeToken(client, { token }) {
    const key = sha256(token);
    if (this.#access.get(key)?.clientId === client.client_id) this.#access.delete(key);
    if (this.#refresh.get(key)?.clientId === client.client_id) {
      this.#refresh.delete(key);
      this.#save();
    }
  }
}
