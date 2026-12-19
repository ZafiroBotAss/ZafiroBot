// Tool definitions shared by the stdio server (server.mjs) and the HTTP server (http-server.mjs).
import { McpServer } from "@modelcontextprotocol/sdk/server/mcp.js";
import { z } from "zod";
import { ACTIONS } from "./bridge.mjs";

export function createZafiroServer(bridge) {
  const server = new McpServer({ name: "zafiro", version: "0.1.0" });

  const text = (t) => ({ content: [{ type: "text", text: t }] });

  server.registerTool(
    "zafiro_accion",
    {
      title: "Acción en el teléfono",
      description:
        "Pide a Zafiro (la app del teléfono del usuario) una acción: poner música, abrir una app, poner una alarma, " +
        "abrir el mapa, etc. Las llamadas y los mensajes nunca salen solos: el teléfono pide confirmación " +
        "al usuario y hay que esperar su respuesta. Acciones disponibles:\n" +
        Object.entries(ACTIONS).map(([k, v]) => `- ${k}: ${v}`).join("\n"),
      inputSchema: {
        accion: z.enum(Object.keys(ACTIONS)).describe("Nombre de la acción."),
        argumentos: z.record(z.any()).optional().describe("Argumentos de la acción como objeto JSON."),
      },
    },
    async ({ accion, argumentos }) => {
      try {
        const result = await bridge.action(accion, argumentos ?? {});
        return { ...text(result.text), isError: !result.ok };
      } catch (e) {
        return { ...text(`No pude hablar con el teléfono: ${e.message}`), isError: true };
      }
    },
  );

  server.registerTool(
    "zafiro_estado",
    {
      title: "Estado de la conexión",
      description: "Muestra los teléfonos conectados por adb y si hay clave configurada.",
      inputSchema: {},
    },
    async () => {
      try {
        const devices = await bridge.devices();
        return text(
          [
            devices.length ? `Teléfonos conectados:\n${devices.join("\n")}` : "No hay teléfonos conectados por adb.",
            bridge.token ? "Clave configurada." : "Falta ZAFIRO_TOKEN.",
          ].join("\n"),
        );
      } catch (e) {
        return { ...text(`adb no está disponible: ${e.message}`), isError: true };
      }
    },
  );

  return server;
}
