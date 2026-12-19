import { test, before, after } from "node:test";
import assert from "node:assert/strict";
import { createHash, randomBytes } from "node:crypto";
import { mkdtempSync, writeFileSync, chmodSync, statSync, readFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { Client } from "@modelcontextprotocol/sdk/client/index.js";
import { StreamableHTTPClientTransport } from "@modelcontextprotocol/sdk/client/streamableHttp.js";
import { ZafiroBridge } from "../bridge.mjs";
import { startServer } from "../http-server.mjs";

const ADMIN = "clave-de-prueba-0123456789";
const REDIRECT = "https://claude.ai/api/mcp/auth_callback";
let server, base, stateDir;

const b64u = (b) => b.toString("base64url");

before(async () => {
  const dir = mkdtempSync(join(tmpdir(), "zafiro-http-"));
  stateDir = join(dir, "state");
  const fake = join(dir, "adb");
  writeFileSync(
    fake,
    `#!/bin/sh
state="${dir}/last"
case "$*" in
  *"am start"*) echo "$*" > "$state"; echo "Starting: Intent";;
  *logcat*) id=$(sed -n 's/.*id=\\([a-z0-9-]*\\).*/\\1/p' "$state"); echo "12-19 01:00:00.000  1  1 I ZafiroBridge: $id|OK|Alarma puesta a las 07:30.";;
  *devices*) printf 'List of devices attached\\nabc123 device model:Redmi\\n';;
esac
`,
  );
  chmodSync(fake, 0o755);
  const bridge = new ZafiroBridge({ token: "token-del-telefono", adb: fake, timeoutMs: 3000 });
  const { createServer } = await import("node:net");
  const port = await new Promise((r) => { const n = createServer().listen(0, "127.0.0.1", () => { const p = n.address().port; n.close(() => r(p)); }); });
  server = await startServer({ port, publicUrl: `http://127.0.0.1:${port}`, adminSecret: ADMIN, bridge, stateDir });
  base = `http://127.0.0.1:${port}`;
});

after(() => server.close());

async function register(redirect = REDIRECT) {
  return fetch(`${base}/register`, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({ client_name: "Prueba", redirect_uris: [redirect], token_endpoint_auth_method: "none", grant_types: ["authorization_code", "refresh_token"], response_types: ["code"] }),
  });
}

function pkce() {
  const verifier = b64u(randomBytes(32));
  return { verifier, challenge: b64u(createHash("sha256").update(verifier).digest()) };
}

async function authorizePage(clientId, challenge) {
  const url = new URL(`${base}/authorize`);
  url.search = new URLSearchParams({
    response_type: "code", client_id: clientId, redirect_uri: REDIRECT, code_challenge: challenge,
    code_challenge_method: "S256", state: "xyz", resource: `${base}/mcp`,
  });
  const res = await fetch(url);
  const html = await res.text();
  return { res, html, txn: /name="txn" value="([^"]+)"/.exec(html)?.[1] };
}

const consent = (txn, secret) =>
  fetch(`${base}/consent`, {
    method: "POST", redirect: "manual",
    headers: { "content-type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({ txn, secret }),
  });

const token = (params) =>
  fetch(`${base}/token`, { method: "POST", headers: { "content-type": "application/x-www-form-urlencoded" }, body: new URLSearchParams(params) });

async function fullFlow() {
  const reg = await (await register()).json();
  const { verifier, challenge } = pkce();
  const { txn } = await authorizePage(reg.client_id, challenge);
  const ok = await consent(txn, ADMIN);
  assert.equal(ok.status, 303);
  const loc = new URL(ok.headers.get("location"));
  assert.equal(loc.origin + loc.pathname, REDIRECT);
  assert.equal(loc.searchParams.get("state"), "xyz");
  const code = loc.searchParams.get("code");
  const tr = await token({ grant_type: "authorization_code", code, code_verifier: verifier, client_id: reg.client_id, redirect_uri: REDIRECT, resource: `${base}/mcp` });
  assert.equal(tr.status, 200);
  return { reg, tokens: await tr.json(), code, verifier };
}

test("discovery metadata and 401 with WWW-Authenticate", async () => {
  const as = await (await fetch(`${base}/.well-known/oauth-authorization-server`)).json();
  assert.equal(as.issuer, `${base}/`);
  assert.ok(as.code_challenge_methods_supported.includes("S256"));
  assert.equal(as.registration_endpoint, `${base}/register`);
  const rs = await (await fetch(`${base}/.well-known/oauth-protected-resource/mcp`)).json();
  assert.equal(rs.resource, `${base}/mcp`);
  const rs2 = await (await fetch(`${base}/.well-known/oauth-protected-resource`)).json();
  assert.equal(rs2.resource, `${base}/mcp`);
  const r = await fetch(`${base}/mcp`, { method: "POST", headers: { "content-type": "application/json" }, body: "{}" });
  assert.equal(r.status, 401);
  assert.match(r.headers.get("www-authenticate"), /resource_metadata="[^"]*oauth-protected-resource\/mcp"/);
});

test("requests with a wrong token get 401", async () => {
  const r = await fetch(`${base}/mcp`, { method: "POST", headers: { "content-type": "application/json", authorization: "Bearer nope" }, body: "{}" });
  assert.equal(r.status, 401);
});

test("registration rejects foreign redirect URIs", async () => {
  for (const bad of ["https://evil.example/cb", "https://claude.ai.evil.example/cb", "http://claude.ai/cb", "javascript:alert(1)"]) {
    assert.equal((await register(bad)).status, 400, bad);
  }
  assert.equal((await register("https://claude.com/api/mcp/auth_callback")).status, 201);
  assert.equal((await register("http://localhost:3000/cb")).status, 201);
});

test("wrong admin secret is rejected and gives no code", async () => {
  const reg = await (await register()).json();
  const { challenge } = pkce();
  const { txn } = await authorizePage(reg.client_id, challenge);
  const bad = await consent(txn, "incorrecta-incorrecta");
  assert.equal(bad.status, 403);
  assert.equal(bad.headers.get("location"), null);
  const missing = await consent("desconocido", ADMIN);
  assert.equal(missing.status, 400);
});

test("authorize with an unregistered redirect_uri is refused", async () => {
  const reg = await (await register()).json();
  const url = new URL(`${base}/authorize`);
  url.search = new URLSearchParams({ response_type: "code", client_id: reg.client_id, redirect_uri: "https://evil.example/cb", code_challenge: pkce().challenge, code_challenge_method: "S256" });
  assert.equal((await fetch(url)).status, 400);
});

test("full OAuth + PKCE flow, then tools through the SDK client", async () => {
  const { tokens, code, reg, verifier } = await fullFlow();
  assert.equal(tokens.token_type, "Bearer");
  assert.equal(tokens.expires_in, 3600);
  assert.ok(tokens.refresh_token);

  const replay = await token({ grant_type: "authorization_code", code, code_verifier: verifier, client_id: reg.client_id, redirect_uri: REDIRECT });
  assert.equal(replay.status, 400, "code is single use");

  const client = new Client({ name: "test", version: "0" });
  const transport = new StreamableHTTPClientTransport(new URL(`${base}/mcp`), { requestInit: { headers: { authorization: `Bearer ${tokens.access_token}` } } });
  await client.connect(transport);
  const tools = await client.listTools();
  assert.deepEqual(tools.tools.map((t) => t.name).sort(), ["zafiro_accion", "zafiro_estado"]);

  const alarm = await client.callTool({ name: "zafiro_accion", arguments: { accion: "poner_alarma", argumentos: { hora: 7, minuto: 30 } } });
  assert.equal(alarm.isError, false);
  assert.equal(alarm.content[0].text, "Alarma puesta a las 07:30.");
  const estado = await client.callTool({ name: "zafiro_estado", arguments: {} });
  assert.match(estado.content[0].text, /abc123/);
  assert.match(estado.content[0].text, /Clave configurada/);

  await assert.rejects(client.callTool({ name: "zafiro_accion", arguments: { accion: "borrar_todo" } }).then((r) => { if (r.isError) throw new Error("validación"); }));
  await client.close();
});

test("refresh token rotates and the old one stops working", async () => {
  const { tokens, reg } = await fullFlow();
  const r1 = await token({ grant_type: "refresh_token", refresh_token: tokens.refresh_token, client_id: reg.client_id });
  assert.equal(r1.status, 200);
  const t2 = await r1.json();
  assert.notEqual(t2.refresh_token, tokens.refresh_token);
  const again = await token({ grant_type: "refresh_token", refresh_token: tokens.refresh_token, client_id: reg.client_id });
  assert.equal(again.status, 400);
  const ok = await fetch(`${base}/mcp`, { method: "POST", headers: { "content-type": "application/json", accept: "application/json, text/event-stream", authorization: `Bearer ${t2.access_token}` }, body: JSON.stringify({ jsonrpc: "2.0", id: 1, method: "tools/list" }) });
  assert.equal(ok.status, 200);
});

test("PKCE: wrong verifier is refused", async () => {
  const reg = await (await register()).json();
  const { challenge } = pkce();
  const { txn } = await authorizePage(reg.client_id, challenge);
  const code = new URL((await consent(txn, ADMIN)).headers.get("location")).searchParams.get("code");
  const r = await token({ grant_type: "authorization_code", code, code_verifier: b64u(randomBytes(32)), client_id: reg.client_id, redirect_uri: REDIRECT });
  assert.equal(r.status, 400);
});

test("state file is 0600 and holds no plaintext tokens or admin secret", async () => {
  const { tokens } = await fullFlow();
  const file = join(stateDir, "oauth-state.json");
  assert.equal(statSync(file).mode & 0o777, 0o600);
  const content = readFileSync(file, "utf8");
  assert.ok(!content.includes(tokens.refresh_token) && !content.includes(tokens.access_token) && !content.includes(ADMIN));
});

test("oversized bodies are rejected", async () => {
  const { tokens } = await fullFlow();
  const r = await fetch(`${base}/mcp`, { method: "POST", headers: { "content-type": "application/json", authorization: `Bearer ${tokens.access_token}` }, body: JSON.stringify({ x: "a".repeat(100_000) }) });
  assert.equal(r.status, 413);
});

test("foreign Host headers are refused", async () => {
  const { request } = await import("node:http");
  const status = await new Promise((resolve, reject) => {
    const req = request({ host: "127.0.0.1", port: new URL(base).port, path: "/.well-known/oauth-authorization-server", headers: { host: "evil.example" } }, (res) => { res.resume(); resolve(res.statusCode); });
    req.on("error", reject);
    req.end();
  });
  assert.equal(status, 421);
});

test("refuses to start without a strong admin secret, and rate limits /mcp", async () => {
  const { createApp } = await import("../http-server.mjs");
  assert.throws(() => createApp({ publicUrl: "https://x.example", adminSecret: "corta", bridge: {}, persist: false }), /ZAFIRO_ADMIN_SECRET/);
  assert.throws(() => createApp({ publicUrl: "http://x.example", adminSecret: ADMIN, bridge: {}, persist: false }), /https/);
  const { createServer } = await import("node:net");
  const port = await new Promise((r) => { const n = createServer().listen(0, "127.0.0.1", () => { const p = n.address().port; n.close(() => r(p)); }); });
  const srv = await startServer({ port, publicUrl: `http://127.0.0.1:${port}`, adminSecret: ADMIN, bridge: {}, persist: false, limits: { mcp: [60_000, 3] } });
  try {
    const url = `http://127.0.0.1:${port}/mcp`;
    const codes = [];
    for (let i = 0; i < 5; i++) codes.push((await fetch(url, { method: "POST", headers: { "content-type": "application/json" }, body: "{}" })).status);
    assert.deepEqual(codes, [401, 401, 401, 429, 429]);
  } finally {
    srv.close();
  }
});
