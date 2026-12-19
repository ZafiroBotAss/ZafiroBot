#!/usr/bin/env node
// Remote (HTTP) mode of the Zafiro MCP server, for claude.ai / the Claude mobile app as a custom connector.
// Listens on 127.0.0.1 only; expose it with a Cloudflare tunnel. See README.
import express from "express";
import { rateLimit } from "express-rate-limit";
import { pathToFileURL } from "node:url";
import { StreamableHTTPServerTransport } from "@modelcontextprotocol/sdk/server/streamableHttp.js";
import { mcpAuthRouter, getOAuthProtectedResourceMetadataUrl } from "@modelcontextprotocol/sdk/server/auth/router.js";
import { requireBearerAuth } from "@modelcontextprotocol/sdk/server/auth/middleware/bearerAuth.js";
import { ZafiroBridge } from "./bridge.mjs";
import { createZafiroServer } from "./tools.mjs";
import { ZafiroOAuthProvider } from "./oauth.mjs";

const limiter = (windowMs, limit, what) =>
  rateLimit({
    windowMs,
    limit,
    standardHeaders: true,
    legacyHeaders: false,
    message: { error: "too_many_requests", error_description: `Demasiadas solicitudes a ${what}.` },
  });

/**
 * Builds the express app. Options (all but publicUrl/adminSecret optional):
 *  publicUrl, adminSecret, bridge, stateDir, persist, port (for Host check), limits { mcp, authorize, token, consent }.
 */
export function createApp({ publicUrl, adminSecret, bridge, stateDir, persist = true, port, limits = {} }) {
  const base = new URL(publicUrl);
  if (base.protocol !== "https:" && !["localhost", "127.0.0.1"].includes(base.hostname)) {
    throw new Error("ZAFIRO_PUBLIC_URL debe ser https (la URL del túnel de Cloudflare).");
  }
  const issuerUrl = new URL(base.origin);
  const mcpUrl = new URL("/mcp", issuerUrl);
  const provider = new ZafiroOAuthProvider({ adminSecret, stateDir, persist });

  const allowedHosts = new Set([base.host]);
  if (port) for (const h of ["127.0.0.1", "localhost"]) allowedHosts.add(`${h}:${port}`);

  const app = express();
  app.disable("x-powered-by");
  app.set("trust proxy", "loopback");

  app.use((req, res, next) => {
    if (!allowedHosts.has(String(req.headers.host ?? "").toLowerCase())) {
      res.status(421).json({ error: "misdirected_request" });
      return;
    }
    next();
  });

  const L = { mcp: [60_000, 120], authorize: [15 * 60_000, 60], token: [15 * 60_000, 60], consent: [15 * 60_000, 20], ...limits };

  app.post("/consent", limiter(...L.consent, "/consent"), express.urlencoded({ extended: false, limit: "4kb" }), (req, res) =>
    provider.consent(req, res),
  );

  app.use(
    mcpAuthRouter({
      provider,
      issuerUrl,
      baseUrl: issuerUrl,
      resourceServerUrl: mcpUrl,
      resourceName: "Zafiro",
      authorizationOptions: { rateLimit: { windowMs: L.authorize[0], limit: L.authorize[1] } },
      tokenOptions: { rateLimit: { windowMs: L.token[0], limit: L.token[1] } },
      clientRegistrationOptions: { rateLimit: { windowMs: 60 * 60_000, limit: 20 } },
    }),
  );

  // claude.ai may probe the root form of the protected-resource metadata.
  app.get("/.well-known/oauth-protected-resource", (_req, res) =>
    res.json({ resource: mcpUrl.href, authorization_servers: [issuerUrl.href], resource_name: "Zafiro" }),
  );

  const auth = requireBearerAuth({
    verifier: provider,
    resourceMetadataUrl: getOAuthProtectedResourceMetadataUrl(mcpUrl),
  });

  const handleMcp = async (req, res) => {
    const server = createZafiroServer(bridge);
    const transport = new StreamableHTTPServerTransport({ sessionIdGenerator: undefined });
    res.on("close", () => {
      transport.close();
      server.close();
    });
    try {
      await server.connect(transport);
      await transport.handleRequest(req, res, req.body);
    } catch (e) {
      if (!res.headersSent) res.status(500).json({ jsonrpc: "2.0", error: { code: -32603, message: "Internal server error" }, id: null });
    }
  };

  app.post("/mcp", limiter(...L.mcp, "/mcp"), auth, express.json({ limit: "64kb" }), handleMcp);
  app.all("/mcp", limiter(...L.mcp, "/mcp"), auth, (_req, res) => {
    res.setHeader("Allow", "POST");
    res.status(405).json({ jsonrpc: "2.0", error: { code: -32000, message: "Method not allowed (modo sin sesión)." }, id: null });
  });

  app.use((err, _req, res, _next) => {
    if (res.headersSent) return;
    const status = err.status && err.status >= 400 && err.status < 500 ? err.status : 500;
    res.status(status).json({ error: status === 413 ? "payload_too_large" : "error" });
  });

  return { app, provider };
}

export function startServer({ port = 8787, ...opts } = {}) {
  const { app } = createApp({ ...opts, port });
  return new Promise((resolve, reject) => {
    const server = app.listen(port, "127.0.0.1", () => resolve(server));
    server.once("error", reject);
  });
}

const isMain = process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href;
if (isMain) {
  const adminSecret = process.env.ZAFIRO_ADMIN_SECRET;
  const publicUrl = process.env.ZAFIRO_PUBLIC_URL;
  if (!adminSecret || adminSecret.length < 16) {
    console.error("Falta ZAFIRO_ADMIN_SECRET (mínimo 16 caracteres). Ejemplo: export ZAFIRO_ADMIN_SECRET=$(openssl rand -base64 24)");
    process.exit(1);
  }
  if (!publicUrl) {
    console.error("Falta ZAFIRO_PUBLIC_URL (la URL https del túnel, p. ej. https://zafiro.tudominio.com).");
    process.exit(1);
  }
  if (!process.env.ZAFIRO_TOKEN) console.error("Aviso: falta ZAFIRO_TOKEN; las acciones al teléfono fallarán.");
  const port = Number(process.env.ZAFIRO_PORT || 8787);
  const bridge = new ZafiroBridge({
    token: process.env.ZAFIRO_TOKEN,
    serial: process.env.ZAFIRO_ADB_SERIAL || undefined,
    adb: process.env.ADB || "adb",
  });
  try {
    await startServer({ port, publicUrl, adminSecret, bridge });
    console.error(`Zafiro MCP remoto en http://127.0.0.1:${port}/mcp (público: ${new URL("/mcp", publicUrl).href})`);
  } catch (e) {
    console.error(`No pude arrancar: ${e.message}`);
    process.exit(1);
  }
}
