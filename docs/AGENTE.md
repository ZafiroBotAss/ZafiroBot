# Núcleo de seguridad del agente

Paquete `com.dremarc.zafiro.agent`. Lógica Kotlin pura (sin Android), probada con JUnit en la JVM. Toda acción que sale de la app pasa por `ActionGate`.

## Principios

- Denegar por defecto: nivel `READONLY`, modo `GATED`; una acción desconocida se clasifica como destructiva (nivel alto).
- El permiso lo decide el código, nunca el texto del modelo.
- Una aprobación vale para una acción exacta, no para otra parecida.
- Nada se repite sin saberlo: ante la duda se pregunta al dueño.
- No se guardan secretos: solo huella, nombre de acción, fechas y un resumen corto y censurado.

## Permiso efectivo: el más estricto

`ConnectionLevel` (`READONLY`, `SAFE`, `FULL`) lo fija la conexión; `RunMode` (`SUGGEST`, `AUTO`, `GATED`, `FULL`) fija el límite de la ejecución: `SUGGEST` limita a solo lectura, `AUTO` y `GATED` a `SAFE`, `FULL` no limita. Vale el menor de los dos.

| Riesgo | Efectivo READONLY | Efectivo SAFE, modo AUTO/FULL | Efectivo SAFE, modo GATED | Efectivo FULL |
|---|---|---|---|---|
| Leer | permitir | permitir | permitir | permitir |
| Escribir interno | denegar | permitir | aprobar (bajo) | permitir |
| Mensaje saliente | denegar | denegar | aprobar (medio) | aprobar (medio) |
| Destructivo | denegar | denegar | aprobar (alto) | aprobar (alto) |
| Dinero o credenciales | denegar | denegar | aprobar (alto) | aprobar (alto) |

Ni siquiera `FULL` ejecuta acciones peligrosas sin aprobación.

## Niveles de aprobación

`TRIVIAL`, `LOW`, `MEDIUM`, `HIGH`. `ApprovalMemory` solo puede recordar un "permitir siempre" para `TRIVIAL` y `LOW` (revocable por clave o en bloque); nunca para `MEDIUM` ni `HIGH`. `ApprovalGrants` guarda aprobaciones de un solo uso, con caducidad, ligadas al SHA-256 de la acción exacta (nombre y argumentos normalizados): cambiar un argumento exige aprobar de nuevo.

## Libro de una sola vez (`OnceLedger`)

Cada acción saliente se registra como `PENDING` antes de ejecutarse, `DONE` si termina, `FAILED` si falla de forma conocida y `UNKNOWN` si se interrumpe o si queda `PENDING` de un arranque anterior. Una huella `DONE` dentro de la ventana (60 s por defecto, configurable por acción) no se vuelve a ejecutar. `UNKNOWN` obliga a preguntar al dueño. Un fallo conocido permite reintentar. Almacenamiento tras `LedgerStore`: memoria (pruebas) o JSON en `filesDir/agent/ledger.json`.

## Auditoría

`AuditLog` solo añade. Registra denegaciones, aprobaciones, rechazos, duplicados, ejecuciones, fallos e interrupciones, con nivel, modo y un detalle censurado. En el teléfono: `filesDir/agent/audit.jsonl`.

## Uso actual

El envío por Telegram (`VoiceMessageViewModel`) pasa por `ActionGate` con nivel `SAFE` y modo `GATED`. Los 3 s de deshacer cuentan como aprobación del mensaje escrito o dictado por el dueño; un estado `UNKNOWN` previo no se aprueba solo y se informa en pantalla.

El control de apps deja una línea en `audit.jsonl` por plan: paquete, nivel de confirmación elegido (`EVERY_STEP`, `RISKY_ONLY`, `ONE_PER_PLAN`), pasos hechos y cuántos se hicieron sin preguntar. Nada de lo que había en pantalla.

Las escrituras en la carpeta de Obsidian (`vault/VaultWriter`) también pasan por `ActionGate`, con nivel `SAFE` y modo `AUTO`. Solo pueden tocar la subcarpeta `Zafiro/` (`GuardedVault`).

## Hoja de ruta

1. Recordatorios locales (notify, task, script) con `AlarmManager` y `WorkManager`; la hora la calcula el código, no el modelo.
2. Conector de GitHub por MCP, solo lectura, con herramientas clasificadas por `ActionClassifier`.
3. Google (Gmail, Calendar, Drive) mediante un servidor personal con OAuth; los tokens no viven en el teléfono.
4. Bots de terminal y agente delegado en modo `GATED`, con cola de aprobaciones por notificación (`ApprovalGrants`).
5. Pantalla de auditoría y de aprobaciones recordadas con revocación.
