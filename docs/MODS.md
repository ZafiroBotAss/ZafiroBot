# Mods de Zafiro

Un mod es un paquete **declarativo** que añade órdenes de voz y acciones para la IA. No lleva código:
solo un `mod.json` que Zafiro valida antes de instalarlo. Cada paso que ejecuta un mod pasa por la
misma puerta de confirmación que la voz, así que las llamadas y los mensajes siempre piden un «sí».

Ejemplo completo: [`docs/mods/ejemplo-musica/mod.json`](mods/ejemplo-musica/mod.json).

## Formato `.zmod`

Un `.zmod` es un zip con `mod.json` en la raíz. Límites: 2 MB comprimido, 200 entradas, 1 MB por
archivo y 4 MB descomprimido. Solo se admiten archivos `.json`, `.md`, `.txt`, `.png`, `.webp`,
`.sig`, `LICENSE`, `NOTICE` y `COPYING`. Se rechazan rutas absolutas, con `..`, `\` o `:`.

```sh
cd docs/mods/ejemplo-musica
zip -r ../ejemplo-musica.zmod mod.json
```

Instalar: Ajustes → Mods → «Instalar desde archivo». Tras instalar se muestran los permisos y el mod
queda apagado hasta pulsar «Activar». El interruptor «Mods desactivados» apaga todos a la vez.

## Campos de `mod.json` (esquema 1)

| Campo | Obligatorio | Descripción |
|---|---|---|
| `schema` | no (1) | Versión del esquema. Solo existe la 1. |
| `id` | sí | `[a-z0-9-]{3,40}`. |
| `name` | sí | Nombre visible, hasta 60 caracteres. |
| `version` | sí | Números separados por puntos, por ejemplo `1.0.0`. |
| `description`, `author`, `license`, `notice`, `derivedFrom` | no | Textos de hasta 300 caracteres. |
| `minZafiro` | no | Versión mínima de la app. |
| `permissions` | no | Lista de permisos; con `?` al final el permiso es opcional. |
| `commands` | no | Hasta 50 órdenes: `{ "patterns": [...], "do": [...] }`. |
| `plannerTools` | no | Hasta 20 herramientas para la IA: `{ "name", "description", "args", "do" }`. |
| `settings` | no | Ajustes `{ "key", "label", "type": "string" \| "boolean" \| "number", "default" }`. |
| `i18n` | no | Traducciones `{ "en": { "texto": "text" } }`. |
| `entry` | no | `{ "type": "builtin" }` o `{ "type": "mcp", "url": "https://..." }` (MCP llegará más adelante). |

### Órdenes

- `patterns`: hasta 10 expresiones regulares de hasta 200 caracteres. Deben casar con la frase
  completa, sin distinguir mayúsculas. Los grupos con nombre `(?<nombre>...)` se pueden usar como
  `{nombre}` en los argumentos. Se rechazan cuantificadores anidados como `(a+)+`, referencias
  hacia atrás y más de tres `.*`/`.+`.
- `do`: de 1 a 10 pasos `{ "action": ..., "args": {...} }`. Los valores de `{nombre}` se insertan
  como texto literal (sin llaves ni caracteres de control, máximo 120 caracteres) y nunca se evalúan.
- Las órdenes integradas de Zafiro tienen prioridad; después se prueban los mods y, si nada casa,
  la IA.

### Acciones permitidas

`open_app`, `open_url`, `call`, `send_message`, `set_alarm`, `set_timer`, `navigate`, `web_search`,
`play_music`, `youtube_video`, `list_apps`, `read_notifications`, `reply`. Los argumentos son los mismos
que entiende la IA de voz (ver `AiActionParser`). `agent.run` está reservada y aún se rechaza.

### Herramientas para la IA

Con el permiso `ai.planner`, cada herramienta se añade al prompt de la IA como
`<id>.<name> {args}  (description)`. Si la IA la elige, se ejecutan sus pasos `do` sustituyendo
`{arg}` por los argumentos recibidos. El texto añadido está limitado a 2000 caracteres.

## Permisos

| Permiso | Qué permite |
|---|---|
| `voice.commands` | Añadir órdenes de voz. |
| `ai.planner` | Enseñar acciones nuevas a la IA de voz. |
| `network:<host>` | Conectarse a ese dominio (para mods MCP). Sin comodines. |

Los permisos `screen.*` aún no están disponibles y hacen que el mod se rechace.

## Confianza

- **Oficial**: firmado con ed25519 (`mod.sig` sobre los bytes de `mod.json`) con la clave de Zafiro.
  Mientras la clave pública no esté incluida en la app, ningún mod se marca como oficial.
- **Catálogo**: el SHA-256 del `.zmod` coincide con el fijado en el catálogo.
- **Local**: cualquier otro archivo. Se puede instalar, pero se muestra un aviso rojo.
