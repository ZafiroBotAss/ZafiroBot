#!/usr/bin/env node
// MCP server "zafiro": lets Claude Code on your laptop use your phone through the Zafiro app.
// Run by Claude Code over stdio:  claude mcp add zafiro -e ZAFIRO_TOKEN=... -- node /ruta/server.mjs
import { StdioServerTransport } from "@modelcontextprotocol/sdk/server/stdio.js";
import { ZafiroBridge } from "./bridge.mjs";
import { createZafiroServer } from "./tools.mjs";

const bridge = new ZafiroBridge({
  token: process.env.ZAFIRO_TOKEN,
  serial: process.env.ZAFIRO_ADB_SERIAL || undefined,
  adb: process.env.ADB || "adb",
});

const server = createZafiroServer(bridge);

await server.connect(new StdioServerTransport());
