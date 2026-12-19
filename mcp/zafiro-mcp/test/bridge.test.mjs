import { test } from "node:test";
import assert from "node:assert/strict";
import { mkdtempSync, writeFileSync, chmodSync, readFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { ZafiroBridge, buildLink, encode } from "../bridge.mjs";

test("links only contain safe characters for the adb shell quote", () => {
  const link = buildLink("accion", { nombre: "abrir_app", args: JSON.stringify({ nombre: "Doctor's (app)!" }), token: "t" });
  assert.ok(!link.includes("'"));
  assert.ok(!/[ ()!*"{}]/.test(link));
  assert.equal(decodeURIComponent(encode("¿Qué tal? 2+2")), "¿Qué tal? 2+2");
});

test("action round trip through a fake adb", async () => {
  // Fake adb: remembers the am start link and answers logcat with the id it saw.
  const dir = mkdtempSync(join(tmpdir(), "zafiro-"));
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
  const bridge = new ZafiroBridge({ token: "secreto", adb: fake, timeoutMs: 3000 });
  const result = await bridge.action("poner_alarma", { hora: 7, minuto: 30 });
  assert.deepEqual(result, { ok: true, text: "Alarma puesta a las 07:30." });
  const sent = readFileSync(join(dir, "last"), "utf8");
  assert.match(sent, /zafiro:\/\/accion\?nombre=poner_alarma&args=%7B%22hora%22%3A7%2C%22minuto%22%3A30%7D&token=secreto&id=/);
  assert.match(sent, /-p com\.dremarc\.grokbot/);
  assert.deepEqual(await bridge.devices(), ["abc123 device model:Redmi"]);
});

test("unknown actions and missing token are refused before touching adb", async () => {
  const bridge = new ZafiroBridge({ token: "", adb: "/no/existe" });
  await assert.rejects(() => bridge.action("poner_alarma", {}), /ZAFIRO_TOKEN/);
  await assert.rejects(() => new ZafiroBridge({ token: "x" }).action("borrar_todo"), /desconocida/);
});
