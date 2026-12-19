// Talks to the Zafiro app on the phone through adb (USB or wireless debugging).
// Each request is a zafiro:// link opened with `am start`; the app answers in logcat
// with a line "<id>|OK|text" or "<id>|ERROR|text" under the tag ZafiroBridge.
import { execFile } from "node:child_process";
import { randomUUID } from "node:crypto";
import { promisify } from "node:util";

const run = promisify(execFile);
// applicationId of the Android app (the Kotlin package is com.dremarc.zafiro). Override with ZAFIRO_PACKAGE.
export const PACKAGE = process.env.ZAFIRO_PACKAGE || "com.dremarc.grokbot";

/** Same names as BridgeRequest.ACTIONS in the app (system/BridgeRequest.kt). */
export const ACTIONS = {
  abrir_app: "Abre una app por su nombre (args: nombre).",
  llamar: "Abre el marcador con el número; el usuario confirma en el teléfono (args: contacto? o telefono?).",
  whatsapp_mensaje: "Manda un WhatsApp; el usuario lo confirma en el teléfono (args: mensaje, contacto? o telefono?).",
  sms_mensaje: "Prepara un SMS; el usuario lo confirma en el teléfono (args: mensaje, contacto? o telefono?).",
  reproducir_musica: "Pone música (args: consulta, app?: nombre de la app de música).",
  poner_alarma: "Crea una alarma (args: hora 0-23, minuto 0-59, etiqueta?).",
  poner_temporizador: "Inicia un temporizador (args: segundos, etiqueta?).",
  abrir_mapa: "Navega a un destino (args: destino).",
  buscar_en_navegador: "Abre una búsqueda de Google (args: consulta).",
  listar_apps: "Lista las apps instaladas (sin args).",
  leer_notificaciones: "Lee las notificaciones recientes; necesita el acceso a notificaciones (sin args).",
};

/** encodeURIComponent plus the characters it leaves alone that break the adb shell quote. */
export function encode(value) {
  return encodeURIComponent(value).replace(/[!'()*]/g, (c) => "%" + c.charCodeAt(0).toString(16).toUpperCase());
}

export function buildLink(path, params) {
  const query = Object.entries(params)
    .filter(([, v]) => v !== undefined && v !== null)
    .map(([k, v]) => `${encode(k)}=${encode(String(v))}`)
    .join("&");
  return `zafiro://${path}?${query}`;
}

export class ZafiroBridge {
  constructor({ token, serial, adb = "adb", timeoutMs = 30_000 } = {}) {
    this.token = token;
    this.serial = serial;
    this.adb = adb;
    this.timeoutMs = timeoutMs;
  }

  #adbArgs(...args) {
    return this.serial ? ["-s", this.serial, ...args] : args;
  }

  async devices() {
    const { stdout } = await run(this.adb, ["devices", "-l"]);
    return stdout
      .split("\n")
      .slice(1)
      .map((l) => l.trim())
      .filter(Boolean);
  }

  async action(name, args = {}) {
    if (!(name in ACTIONS)) throw new Error(`Acción desconocida: ${name}`);
    return this.#send("accion", { nombre: name, args: JSON.stringify(args ?? {}) });
  }

  async #send(path, params) {
    if (!this.token) {
      throw new Error("Falta ZAFIRO_TOKEN: cópiala en Zafiro > Ajustes > Asistente de voz > Conexión con Claude Code.");
    }
    const id = randomUUID().slice(0, 8);
    const link = buildLink(path, { ...params, token: this.token, id });
    // The link only holds %XX escapes, so single quotes keep it intact in the phone's shell.
    const command = `am start -a android.intent.action.VIEW -d '${link}' -p ${PACKAGE}`;
    await run(this.adb, this.#adbArgs("shell", command));
    return this.#waitForResult(id);
  }

  async #waitForResult(id) {
    const deadline = Date.now() + this.timeoutMs;
    while (Date.now() < deadline) {
      const { stdout } = await run(this.adb, this.#adbArgs("logcat", "-d", "-t", "300", "-s", "ZafiroBridge:I"));
      const line = stdout.split("\n").find((l) => l.includes(` ${id}|`) || l.includes(`: ${id}|`));
      if (line) {
        const payload = line.slice(line.indexOf(`${id}|`) + id.length + 1);
        const [status, ...rest] = payload.split("|");
        return { ok: status === "OK", text: rest.join("|").trim() };
      }
      await new Promise((r) => setTimeout(r, 500));
    }
    return {
      ok: false,
      text: "Zafiro no respondió a tiempo. ¿Está el teléfono desbloqueado, la conexión activada en Ajustes y la app con la versión nueva? Si la acción pide confirmación, acéptala en el teléfono.",
    };
  }
}
