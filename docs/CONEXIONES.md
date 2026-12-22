# Conexiones (Google Drive, Google Tasks, Canvas y servidores MCP)

Pantalla nueva: **Ajustes > Conexiones, modelo y uso**, o el icono de enlace arriba en el Chat.

Arriba hay un resumen (modelo del chat, uso y qué conexiones están activas). Debajo, tus conexiones y cómo agregar más. Diseño sencillo, sin animaciones: filas de 56 dp, texto del tema (respeta el tamaño de letra del teléfono) y nombres para TalkBack en cada control.

## Cómo funciona

- **Servidores MCP remotos** (Drive, Tasks u otro por dirección `https://`): se guardan cifrados en el mismo almacén que Extensiones. En el chat con tu clave de Anthropic, Zafiro los pasa a la API de Claude con el **conector MCP** (`mcp_servers` + `mcp_toolset`, cabecera beta `mcp-client-2025-11-20`). Anthropic se conecta al servidor; solo van las herramientas que tú encendiste.
- **Iniciar sesión**: OAuth 2.1 con PKCE, como pide MCP. Zafiro busca cómo iniciar sesión en el servidor, se registra solo si el servidor lo permite y abre el navegador. La vuelta llega a `http://127.0.0.1:47253/callback` (solo dentro del teléfono). Los tokens se refrescan solos antes de caducar.
- **Canvas** (aula virtual): solo lectura. Si tu mensaje habla de tareas, cursos o entregas, Zafiro pide a Canvas las entregas de los próximos 14 días y se las pasa a Claude como datos. Se guarda 10 minutos para no gastar datos.
- Las respuestas que usaron conexiones llevan la marca "vía Conexiones" y nunca se mandan a otra IA.
- El servidor `mcp/zafiro-mcp` (Claude Code controlando Zafiro) no cambia.

## Google Drive y Google Tasks

Google no deja que una app se registre sola, así que necesitas tu propio cliente (es gratis):

1. En Google Cloud, crea un proyecto y usa la configuración rápida "Personal mode onboarding" de la guía de servidores MCP de Workspace, o activa a mano `drivemcp.googleapis.com` (y la API de Drive) o `tasksmcp.googleapis.com`.
2. Crea un cliente OAuth de tipo **App de escritorio** (Desktop app).
3. En Zafiro: Conexiones > Google Drive (o Tasks) > pega el Client ID y el secreto > Agregar > Ver detalles > Iniciar sesión.
4. Enciende las herramientas que quieras. "Activar solo las de lectura" es lo más seguro.

Por defecto se pide permiso de **solo lectura** (`drive.readonly`, `tasks.readonly`).

## Canvas

1. En Canvas: Cuenta > Configuración > **Nuevo token de acceso**.
2. En Zafiro: Conexiones > Canvas > escribe la dirección de tu aula (la que ves en el navegador) y pega el token > Guardar y probar.

## Cuidado

- Las herramientas que cambian cosas (crear, borrar, enviar…) las ejecuta la API **sin pedirte confirmación** en el teléfono. La pantalla las marca; déjalas apagadas salvo que confíes en el servidor.
- HyperOS puede cerrar Zafiro mientras estás en el navegador. Si el inicio de sesión no vuelve, inténtalo otra vez con Zafiro abierto.

## Archivos

- `data/connections/RemoteMcpClient.kt`: lista herramientas (`initialize` + `tools/list`).
- `data/connections/McpOAuthFlow.kt` y `LoopbackReceiver.kt`: inicio de sesión.
- `data/connections/Canvas.kt`: Canvas (almacén cifrado, cliente y bloque de contexto).
- `data/connections/ConnectionsController.kt`: lógica de la pantalla.
- `ui/connections/ConnectionsScreen.kt`: la pantalla.
- `data/remote/MessagesRequestBuilder.kt`: añade `mcp_servers` a la petición.
