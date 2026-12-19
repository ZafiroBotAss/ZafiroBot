# zafiro-mcp: conecta Claude Code con Zafiro

Servidor MCP para que **Claude Code en tu laptop** pueda usar tu teléfono a través de la app Zafiro:
preparar un WhatsApp, poner música, poner una alarma o abrir una app.

```
Claude Code (laptop) ──MCP──> zafiro-mcp ──adb──> Zafiro (teléfono) ──intents──> WhatsApp, Spotify, reloj…
```

## Cómo funciona

1. Claude Code llama a una herramienta del servidor (`zafiro_accion` o `zafiro_estado`).
2. El servidor abre un enlace `zafiro://accion?...` en el teléfono con `adb shell am start`.
3. Zafiro comprueba la **clave** (la ves en Ajustes > Asistente de voz > Conexión con Claude Code), hace la acción (las llamadas y los mensajes piden antes tu confirmación en el teléfono) y escribe el resultado en logcat con la etiqueta `ZafiroBridge`.
4. El servidor lee ese resultado y se lo devuelve a Claude Code.

Sin la clave correcta Zafiro rechaza el enlace, así que otra app o una página web no pueden usarlo.

## Requisitos

- Node.js 18 o más.
- `adb` (Android Platform Tools) en tu laptop.
- El teléfono conectado por USB o por **depuración inalámbrica** (Opciones de desarrollador > Depuración inalámbrica > Vincular con código, y luego `adb pair` y `adb connect`).
- Zafiro con "Conexión con Claude Code" activada en Ajustes > Asistente de voz.

## Instalación

```bash
cd mcp/zafiro-mcp
npm install
claude mcp add zafiro -e ZAFIRO_TOKEN=TU_CLAVE -- node "$(pwd)/server.mjs"
```

Variables opcionales: `ZAFIRO_ADB_SERIAL` si tienes varios dispositivos conectados, `ADB` con la ruta de adb si no está en el PATH y `ZAFIRO_PACKAGE` si instalaste una variante con otro identificador (por defecto `com.dremarc.grokbot`).

Luego, en Claude Code, prueba: "usa zafiro_estado" o "pon lo-fi en mi teléfono".

## Herramientas

| Herramienta | Qué hace |
|---|---|
| `zafiro_accion` | Ejecuta una de las acciones del teléfono: `abrir_app`, `llamar`, `whatsapp_mensaje`, `sms_mensaje`, `reproducir_musica`, `poner_alarma`, `poner_temporizador`, `abrir_mapa`, `buscar_en_navegador`, `listar_apps`, `leer_notificaciones`. |
| `zafiro_estado` | Lista los teléfonos conectados por adb y dice si hay clave. |

## Modo remoto (claude.ai web y app móvil)

Además del modo stdio para Claude Code, `http-server.mjs` expone las mismas herramientas por HTTP (Streamable HTTP en `/mcp`) para usarlo como **conector personalizado** de claude.ai y de la app móvil de Claude.

```
claude.ai / app móvil ──https──> Cloudflare Tunnel ──> 127.0.0.1:8787 (zafiro-mcp) ──adb──> Zafiro (teléfono)
```

### Cómo arrancarlo

```bash
cd mcp/zafiro-mcp
npm install
export ZAFIRO_TOKEN=TU_CLAVE_DE_ZAFIRO            # la misma del modo stdio
export ZAFIRO_ADMIN_SECRET="$(openssl rand -base64 24)"   # guárdala: la pedirá la página de aprobación
export ZAFIRO_PUBLIC_URL=https://TU-TUNEL.trycloudflare.com   # la URL https del túnel, sin /mcp
npm run start:http
```

- Escucha solo en `127.0.0.1` (puerto `ZAFIRO_PORT`, por defecto 8787).
- `ZAFIRO_ADMIN_SECRET` es obligatoria y de al menos 16 caracteres; sin ella el servidor no arranca. No la pongas en ningún archivo del repositorio.
- `ZAFIRO_PUBLIC_URL` se usa en los metadatos OAuth y debe ser la URL con la que Claude llega al servidor. Si cambia (túnel rápido nuevo), reinicia el servidor con la nueva.
- Los tokens se guardan (solo como hash, y los refresh tokens y clientes registrados) en `~/.config/zafiro-mcp/oauth-state.json` con permisos 0600; se puede cambiar la carpeta con `ZAFIRO_STATE_DIR`. Nunca dentro del repositorio.

### Exponerlo con Cloudflare Tunnel

`cloudflared` **no está instalado** en esta máquina. Instálalo tú (necesita sudo):

```bash
sudo pacman -S cloudflared
```

**Prueba rápida** (URL aleatoria que cambia en cada arranque):

```bash
cloudflared tunnel --url http://127.0.0.1:8787
```

Copia la URL `https://algo.trycloudflare.com` que imprime, úsala como `ZAFIRO_PUBLIC_URL` y arranca (o reinicia) el servidor.

**Uso permanente** (hostname estable en un dominio tuyo en Cloudflare):

```bash
cloudflared tunnel login
cloudflared tunnel create zafiro
cloudflared tunnel route dns zafiro zafiro.tudominio.com
```

Crea `~/.cloudflared/config.yml`:

```yaml
tunnel: zafiro
credentials-file: /home/TU_USUARIO/.cloudflared/<ID-DEL-TUNEL>.json
ingress:
  - hostname: zafiro.tudominio.com
    service: http://127.0.0.1:8787
  - service: http_status:404
```

y ejecútalo con `cloudflared tunnel run zafiro` (o como servicio de systemd). Entonces `ZAFIRO_PUBLIC_URL=https://zafiro.tudominio.com`.

### Añadirlo en claude.ai

1. En claude.ai: Configuración > Conectores > **Añadir conector personalizado**.
2. Pega `https://TU-HOST/mcp` (la URL pública más `/mcp`).
3. Claude te abrirá una página de Zafiro pidiendo la **clave de aprobación**: escribe tu `ZAFIRO_ADMIN_SECRET` y pulsa Aprobar.
4. Activa el conector en la conversación. La app móvil usa los conectores de la misma cuenta, así que aparece sin configurar nada más en el teléfono.

Los access tokens duran 1 hora y se renuevan solos con el refresh token (30 días, con rotación). Para revocar todo el acceso, borra `~/.config/zafiro-mcp/oauth-state.json` y reinicia, o cambia `ZAFIRO_ADMIN_SECRET`.

### Seguridad (léelo)

- **Quien tenga el conector controla lo que Zafiro le deja hacer a tu teléfono**: abrir apps, poner alarmas y temporizadores, listar las apps instaladas, **leer tus notificaciones** y preparar llamadas y mensajes. La laptop debe estar encendida y con adb conectado al teléfono para que funcione.
- Una persona que encuentre la URL del túnel no consigue token: `/authorize` exige tu `ZAFIRO_ADMIN_SECRET` (comparación en tiempo constante, máximo 5 intentos por solicitud y 10 fallos globales cada 15 minutos). Aun así, usa una clave larga y aleatoria.
- OAuth 2.1 con PKCE (S256), registro dinámico de clientes y solo se aceptan redirecciones a `https://claude.ai/*` y `https://claude.com/*` (y `http://localhost` / `127.0.0.1` para pruebas).
- Hay límite de peticiones en `/authorize`, `/token`, `/register`, `/consent` y `/mcp`, cuerpo máximo de 64 KB y validación de los argumentos de las herramientas igual que en modo stdio. Se rechazan cabeceras `Host` ajenas a la URL pública.
- **Última barrera:** las llamadas y los mensajes (`llamar`, `whatsapp_mensaje`, `sms_mensaje`) siguen pasando por el diálogo de confirmación (`ConfirmationGate`) en el teléfono; sin que lo aceptes en la pantalla no se envía nada, venga la orden de donde venga.
- Si no lo usas, apaga el servidor y el túnel.

## Pruebas

```bash
npm test
```

Usan un `adb` simulado, así que no hace falta un teléfono. Las pruebas del modo remoto (`test/http.test.mjs`) arrancan el servidor en un puerto aleatorio, hacen el flujo OAuth + PKCE completo con `fetch` y llaman a las herramientas con el cliente Streamable HTTP del SDK.

## Límites y siguientes pasos

- `llamar`, `whatsapp_mensaje` y `sms_mensaje` esperan a que aceptes un aviso en el teléfono (hasta 30 s); sin tu confirmación no se hace nada.
- Necesita adb: el teléfono y la laptop deben estar conectados por USB o en la misma red Wi-Fi.
- Las respuestas vuelven por logcat; Zafiro solo escribe ahí un resumen corto de cada acción.
- Idea para más adelante: que Zafiro también pueda llamar a Claude Code (al revés), por ejemplo con un pequeño servidor en la laptop al que la app le mande encargos.
