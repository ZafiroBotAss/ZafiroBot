# Z4firo

[**Descargar el APK**](https://github.com/ZafiroBotAss/ZafiroBot/releases/latest/download/Z4firo.apk) · [Todas las versiones](https://github.com/ZafiroBotAss/ZafiroBot/releases)

Asistente personal para Android (Kotlin, Jetpack Compose, Material 3). Usa **Claude Code** dentro de un Linux que corre en la propia app, con tu cuenta de Claude. No necesita API key.

Guía para usuarios: [docs/GUIA-USUARIO.md](docs/GUIA-USUARIO.md)

## Características

- **Terminal**: Ubuntu (proot) descargable desde la app, con Claude Code instalado mediante su instalador oficial. Botón para instalar OpenCode, Gemini CLI, Codex CLI y Qwen Code, y opción (apagada por defecto) para pasarles tus claves.
- **Selector de modelo** junto al campo de texto (Fable 5.2, Opus 5.5, Sonnet 5.5, Haiku 5.5, automático u otra IA) y pantalla **Uso** con tokens por respuesta, de hoy, 7 y 30 días y por modelo, y límites de tu plan de Claude.
- **Extensiones**: skills (instrucciones en `SKILL.md`) y servidores **MCP** remotos en el chat. Cada herramienta MCP se marca a mano; los tokens se guardan cifrados. No se combinan con Mi Google. Un chat con servidores MCP sigue en Claude: sus datos no van a IA gratis.
- **Chat** con Claude, con historial, adjuntos (imagen, PDF, texto), búsqueda web, dictado (con el reconocedor de voz del teléfono) y lectura en voz alta.
- **Modo voz** (botón de onda junto al campo de texto): responde preguntas y conversa, recuerda el hilo de la conversación de voz durante unos minutos (solo en memoria) y hace hasta 3 acciones de una misma frase. Las llamadas y los mensajes piden confirmación. En **Ajustes → Asistente predeterminado** eliges la voz y la velocidad.
- **Memoria**: di «recuerda que…» en el chat y Zafiro guarda ese dato para usarlo cuando venga al caso. Con una carpeta de Obsidian, Zafiro escribe las conversaciones, la memoria y Pendientes dentro de `Zafiro/`, y puede leer una subcarpeta de tus notas como datos.
- **Diseño** negro AMOLED con barras acrílicas. Mantén pulsado un chat del menú para borrar varias conversaciones.
- **Mensajes de WhatsApp desde el chat**: pide uno y aparece una tarjeta editable. Si el contacto tiene una notificación activa, se responde desde ella tras confirmar; si no, se abre WhatsApp y lo envías allí.
- **Mi Google**: lectura de Gmail, Calendar y Drive con los conectores de tu cuenta de Claude. Solo lectura.
- **Radar**: resumen del día (clima, dólar, feriados), pendientes, recordatorios y aviso diario.
- **WhatsApp** (opcional): lee los mensajes de las notificaciones, los resume y redacta respuestas con Claude. No se guardan en el teléfono ni van a IA gratis; nada se envía sin tu confirmación.
- **Otras IA** (opcional, con tus claves), para chat simple: Groq, Gemini, NVIDIA y OpenRouter (planes gratis); OpenAI, Mistral, DeepSeek, Cerebras y Grok de xAI (de pago); **Local**, un `llama-server` que instalas en la Terminal del teléfono (sin probar con ningún modelo; ver [docs/IA-LOCAL.md](docs/IA-LOCAL.md)); y cualquier proveedor compatible con OpenAI, elegido de un catálogo o añadido a mano. Puedes poner varias claves por proveedor y Zafiro pasa a la siguiente si una da error de autenticación, saldo o límite de peticiones. En Automático solo se usan las gratis, Local y las añadidas que actives; las de pago responden si las eliges. Un proveedor que falla se salta un rato en Automático. Groq y Grok son empresas distintas. Los datos de Google nunca se envían a estos servicios.
- Imágenes con `/imagine <descripción>`, mediante **Pollinations** (servicio independiente de Anthropic).
- Copia de seguridad en JSON (sin claves ni memoria), idiomas descargables (inglés, portugués, francés) y actualizador interno.

## T-Code en la Terminal

En **Terminal → Herramientas de IA** aparece la tarjeta **T-Code** (editor de código para terminal) con estos botones:

- **Instalar** (o **Actualizar**, si ya está): copia el binario de la app al Ubuntu, en `/usr/local/bin/tcode`, y verifica su SHA-256 antes de dejarlo.
- **Abrir** (solo cuando está instalado): escribe `tcode` y Enter en la sesión de terminal activa. Si hay otro programa en primer plano, el texto le llega a él.

El binario es un build estático arm64 de T-CODE (rama `termux` de tcode-rs, commit `59863db`), incluido en `app/src/main/assets/linux/arm64/tcode` (4,6 MB). SHA-256: `060c983401863251aa5e182ae5406726990ff9af3cb04ea80f4626c52f196118`.

**Estado:** sin compilar (la PC de desarrollo no tiene Android SDK) y sin probar como APK en un teléfono. El binario suelto se ejecutó a mano con adb dentro del Ubuntu de la app y funcionó.

## Instalar

1. Descarga `Z4firo.apk` y permite instalar apps de esa fuente. Requiere Android 8 o superior y procesador `arm64-v8a`.
2. Abre el menú (☰) → **Terminal** e instala Linux.
3. En la terminal ejecuta `claude` e inicia sesión con tu cuenta.
4. Vuelve al chat y escribe.

Opcional: en **Ajustes → Claude** puedes poner una API key de Anthropic; el chat usará la API en lugar de Claude Code (salvo en Mi Google).

Las siguientes versiones se instalan desde **Ajustes → Actualizaciones**.

## Privacidad

- La app no lee ni guarda las credenciales de Claude. Claude Code se usa sin modificar.
- Las claves que pegues se guardan cifradas en el dispositivo (`EncryptedSharedPreferences`).
- Conversaciones y recordatorios se guardan en el teléfono.
- Con una carpeta de Obsidian, esas conversaciones, la memoria y Pendientes también se escriben en ella, dentro de `Zafiro/`. Zafiro no escribe fuera de esa subcarpeta.
- Los recuerdos relevantes para una pregunta se envían con ella a la IA que responda, también a las gratis. Antes de guardar un recuerdo, Zafiro intenta ocultar contraseñas, claves y números de tarjeta.
- Las voces «en línea» del teléfono envían el texto leído a Google. Con «Solo voces sin conexión», la voz del teléfono no lo saca del aparato.
- Voz en la nube (opcional, apagada por defecto): si eliges Gemini o ElevenLabs, el texto leído se envía a ese proveedor con tu clave y puede gastar cuota o costar dinero; en el plan gratuito de Gemini, Google puede usarlo para mejorar sus productos. Mensajes, notificaciones, confirmaciones, recordatorios y la lectura del chat no se envían salvo que actives «Contenido privado en la nube».
- Voz local (opcional, en **Mods → Mods recomendados**): una app aparte de unos 90 MB que lee en español sin conexión, también el contenido privado. Incluye espeak-ng (GPL-3.0); ver [THIRD_PARTY.md](THIRD_PARTY.md).
- Las IA que añades reciben tu clave y tus mensajes; la app muestra a qué servidor van antes de guardarla.

## Compilar

Requisitos: JDK 17, Android SDK (plataforma 35 y build-tools) y `ANDROID_HOME` apuntando al SDK.

```bash
./gradlew assembleDebug testDebugUnitTest
```

En Windows usa `gradlew.bat`. El APK queda en `app/build/outputs/apk/debug/app-debug.apk`. Un APK firmado con otra clave no se instala encima del publicado.

`targetSdk = 28` es intencional: permite ejecutar los binarios descargados.

## Arquitectura

```
com.dremarc.zafiro
├── data/     Room, ajustes cifrados, Linux (proot), Claude Code, IA gratis, Radar, copias, actualizador
├── domain/   modelos, interfaces y enrutado del chat
├── i18n/     textos y paquetes de idioma
└── ui/       Compose: chat, terminal, radar, ajustes
```

Las dependencias se crean a mano en `AppContainer`. Las versiones están en `gradle/libs.versions.toml`. Los paquetes de idioma están en `lang/`.

## Límites

- Máximo 5 adjuntos por mensaje. PDF hasta 20 MB, texto hasta 512 KB.
- Los adjuntos se envían solo en el turno en que se añaden.
- El uso del chat y del Radar consume tu plan de Claude (o tu API key).

## Créditos

Software de terceros incluido y compatible: [THIRD_PARTY.md](THIRD_PARTY.md).

Imágenes, logos, fuentes y bibliotecas: [docs/licenses/CREDITOS-IMAGENES.md](docs/licenses/CREDITOS-IMAGENES.md).

### Inspiración y créditos del ecosistema

Zafiro es una compilación y síntesis de ideas de la comunidad de agentes personales. **Ideas reimplementadas, sin copiar código**: los proyectos de referencia son Python, Go o servidores web, y el núcleo de seguridad de Zafiro (`com.dremarc.zafiro.agent`) está escrito desde cero en Kotlin. No se incluye código, texto ni datos de terceros, así que no hay licencias adicionales en `docs/licenses/`. Estrellas y fechas comprobadas con la API de GitHub el 2026-12-19. Detalle del modelo: [docs/AGENTE.md](docs/AGENTE.md).

| Proyecto | URL | Licencia | Estrellas | Idea tomada |
|---|---|---|---|---|
| OpenJarvis | https://github.com/open-jarvis/openjarvis | Apache-2.0 | 22 816 | Cuatro niveles de aprobación (trivial, bajo, medio, alto) con memoria de decisiones; guardia de bucles (hash de herramienta y argumentos); memoria con nivel de confianza |
| Javis OS | https://github.com/blogminhquy/javis-os | MIT | 1 119 | `once_ledger` (huella de cada acción externa, ejecución una sola vez, estado desconocido pregunta al dueño); matriz `allowed()` (el permiso efectivo es el más estricto entre conexión y modo); modos de recordatorio (notify, task, script) |
| OpenClaw | https://github.com/openclaw/openclaw | MIT | 396 468 | Despachador de comandos del teléfono con puertas (gated) y política de reenvío de notificaciones con valor por defecto seguro |
| Open-AutoGLM | https://github.com/zai-org/Open-AutoGLM | Apache-2.0 | 26 812 | Patrón del bucle de agente de pantalla (observar, decidir acción, ejecutar) |
| AppAgent | https://github.com/TencentQQGYLab/AppAgent | MIT | 6 935 | Bucle de agente de pantalla con exploración y verificación |
| MobileAgent | https://github.com/X-PLUG/MobileAgent | MIT | 9 454 | Bucle de agente de pantalla multiagente |
| droidrun (mobilerun) | https://github.com/droidrun/mobilerun | MIT | 10 413 | Bucle planificador-ejecutor sobre el árbol de accesibilidad |
| mobile-use | https://github.com/minitap-ai/mobile-use | Apache-2.0 | 3 481 | Ciclo planificador, ejecutor y verificador |
| android_world | https://github.com/google-research/android_world | Apache-2.0 | 1 053 | Entorno y tareas de evaluación de agentes de pantalla |
| github-mcp-server | https://github.com/github/github-mcp-server | MIT | 35 405 | Conector previsto de GitHub por MCP, solo lectura al principio |
| google_workspace_mcp | https://github.com/taylorwilsdon/google_workspace_mcp | MIT | 3 679 | Conector previsto de Gmail, Calendar y Drive por MCP en servidor propio |

Las estrellas no prueban calidad ni seguridad; ningún código de estos proyectos se ejecutó ni se instaló para esta investigación.

## Licencia

Apache 2.0, © 2026 dremarc. Ver [LICENSE](LICENSE) y [NOTICE](NOTICE). El software de terceros conserva sus propias licencias.
