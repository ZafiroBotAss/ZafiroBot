# Zafiro

[**Descargar el APK**](https://github.com/ZafiroBotAss/ZafiroBot/releases/latest/download/Z4firo.apk) · [Todas las versiones](https://github.com/ZafiroBotAss/ZafiroBot/releases)

Asistente personal para Android (Kotlin, Jetpack Compose, Material 3). Versión descrita aquí: **1.34.0**. Usa **Claude Code** dentro de un Linux que corre en la propia app, con tu cuenta de Claude, así que no necesita API key para lo básico. También puede usar otras IA con tus claves o una IA pequeña dentro del teléfono.

Guía para usuarios: [docs/GUIA-USUARIO.md](docs/GUIA-USUARIO.md) · Estado del proyecto: [docs/ESTADO.md](docs/ESTADO.md)

## Novedades de la 1.34.0

- **IA en el teléfono (Qwen)**: responde sin internet.
- **Órdenes escritas en el chat**: abrir apps, llamar y preparar mensajes.
- **Memoria en tu carpeta de notas** y avisos nuevos de batería y de lo que toca mañana.

### Qué es experimental

Estas funciones tienen código y, en parte, pruebas automáticas, pero **todavía no se han probado en un teléfono**:

- las órdenes escritas en el chat;
- la búsqueda en internet con Groq para las preguntas difíciles;
- la lectura completa de la carpeta `Zafiro.Obsidian`;
- los avisos nuevos (batería y «mañana»);
- el acceso de Qwen al calendario y los pendientes;
- la voz respondida por Qwen.

## Características

### Chat

- Chat con Claude, con historial, adjuntos (imagen, PDF, texto), búsqueda web, dictado con el reconocedor de voz del teléfono y lectura en voz alta. Mantén pulsado un chat del menú para borrar varias conversaciones.
- **Selector de modelo** junto al campo de texto (Fable 5.2, Opus 5.5, Sonnet 5.5, Haiku 5.5, automático u otra IA) y pantalla **Uso** con tokens por respuesta, de hoy, 7 y 30 días y por modelo, y límites de tu plan de Claude.
- **Órdenes escritas** (experimental): frases como «abre WhatsApp», «llama a mi mamá» o «manda un mensaje a mi mamá diciéndole que ya llego» no van a la IA: abren el panel de voz y se ejecutan. No cuentan como orden las preguntas, los textos de varias líneas ni los mensajes con adjuntos. Las llamadas y los mensajes piden tu confirmación.
- **Mensajes de WhatsApp**: después de tu «sí», Zafiro deja el mensaje preparado en WhatsApp y **lo envías tú**. Excepción: si activaste la accesibilidad de Zafiro y tiene el número del contacto, intenta pulsar **Enviar** él mismo. Si pides el mensaje con otras palabras, la IA puede mostrar una tarjeta editable; si el contacto tiene una notificación activa, se responde desde ella tras confirmar.
- Imágenes con `/imagine <descripción>`, mediante **Pollinations** (servicio independiente de Anthropic).

### IA en el teléfono (Qwen)

En **Ajustes → IA y claves → IA en el teléfono (Qwen)**. Descarga el motor oficial de llama.cpp y un modelo Qwen3.5, comprueba su SHA-256 y arranca el servidor solo cuando se usa (solo dentro del teléfono, con una clave aleatoria).

| Modelo | Descarga del modelo | Memoria libre que se busca |
|---|---|---|
| Qwen3.5-0.8B (por defecto) | 533 MB | unos 1,1 GB |
| Qwen3.5-2B | 1281 MB | unos 2,1 GB |

A eso se suma el motor, unos 89 MB de descarga (unos 310 MB ya descomprimido). Si no estás en Wi-Fi, pide permiso antes de usar datos móviles. Desde la misma pantalla puedes borrar todo lo descargado.

- **Qué esperar**: es un modelo pequeño. **A menudo se equivoca en los datos y se inventa información actual** (noticias, precios, resultados), aunque se le pide que no lo haga. Comprueba lo importante.
- Para que responda el chat, pulsa **Usar para responder el chat**. En Automático solo se usa si las demás IA gratis fallan.
- Sin internet, la conversación no sale del teléfono. Los mensajes que necesitan Claude (búsqueda web, Mi Google, Extensiones, imágenes o PDF) siguen yendo a Claude, aunque hayas elegido Qwen.
- Las respuestas son cortas y, para preguntas como «¿qué puedes hacer?», usa un texto fijo.
- **Calendario y pendientes** (experimental, apagado): «Qwen puede ver calendario y pendientes». Solo la IA del teléfono los lee y las respuestas con esos datos no se envían a la nube.
- **Buscar en internet las preguntas difíciles** (experimental, apagado): con Qwen elegido, usa **tu clave de Groq**. Sale la pregunta con las instrucciones generales del chat (personalidad), sin historial, notas, memoria ni calendario. Las preguntas sobre ti (con «mi», «yo», «tengo»…) se quedan en el teléfono. Sin conexión responde «Para responder esto, conéctate a una red».
- **Liberar memoria** (opcional, con la app Shizuku): si falta RAM al arrancar, puede cerrar apps de tu lista «Se pueden cerrar»; antes te las muestra y espera tu sí. Nunca cierra teléfono, mensajes, WhatsApp, reloj, teclado, inicio, apps del sistema, la app en pantalla ni la que está sonando.

### Voz y manos libres

- **Modo voz** (botón de onda junto al campo de texto): responde preguntas, conversa, recuerda el hilo durante unos minutos (solo en memoria) y hace hasta 3 acciones de una misma frase: abrir apps, llamar, enviar mensajes, alarmas, temporizadores, música o búsquedas. Las llamadas y los mensajes piden confirmación. La voz y la velocidad se eligen en **Ajustes → Voz y micrófono**.
- **Palabra «Zafiro»** (apagada por defecto): escucha sin internet con Vosk (antes hay que descargar el reconocimiento de voz). El micrófono queda encendido con una notificación fija y gasta algo de batería. Puedes dejar que siga conversando sin repetir la palabra.
- **Orbe flotante**: al decir «Zafiro» puede aparecer un orbe pequeño sobre la app que estás usando (permiso «Mostrar sobre otras apps»).
- También puedes elegir a Zafiro como asistente predeterminado o añadir su mosaico a los Ajustes rápidos.

### Control de apps

**Ajustes → Privacidad y seguridad → Control de apps**. Usa la accesibilidad de Android, solo en las apps que tú actives. Puedes pedir, por ejemplo, «en YouTube busca recetas de arroz» y elegir cuánto te pregunta. Nunca bancos, contraseñas ni navegadores, nada con la pantalla bloqueada, como mucho 8 pasos y 2 minutos, y se detiene si cambias de app. Enviar, pagar o borrar siempre se confirma con botón.

### Memoria y notas

- **Memoria**: di «recuerda que…» (u «olvida que…») en el chat. También **aprende sola** de frases como «me gusta…», «prefiero…», «me llamo…» o «vivo en…»; te avisa con «Aprendí: …» y puedes borrarlo en **Ajustes → Asistente y «Zafiro» → Memoria**, donde también se apaga la memoria.
- **Carpeta de Obsidian** (opcional): Zafiro escribe las conversaciones, la memoria y Pendientes dentro de `Zafiro/`. Con «Memoria en Zafiro-Memoria», cada «recuerda que…» crea una nota en `Zafiro-Memoria/`, y la IA Local recibe solo los fragmentos relevantes. También puedes hacer que lea una subcarpeta de tus notas como datos.
- **Bóveda propia** (experimental): si la carpeta que eliges se llama `Zafiro.Obsidian` y «Memoria en Zafiro-Memoria» está activada, la IA Local puede buscar en **todas** sus notas, no solo en `Zafiro-Memoria/`. Las notas que crea enlazan a `[[Neurona central]]`.

### Pendientes, Radar y avisos

- **Radar**: resumen del día (clima, dólar, feriados), pendientes, recordatorios y aviso diario.
- **Avisos por su cuenta** (todos apagados por defecto), en **Ajustes → Asistente y «Zafiro» → Pendientes**: antes de un evento del calendario, pendientes vencidos (como mucho cada 4 horas), batería al 20 % o menos y, a partir de las 21:00, lo que tienes mañana. Respetan las horas de silencio y pueden decirse en voz alta. Solo avisan; no hacen nada por ti.

### Conexiones y extras

- **Conexiones** (**Ajustes → Conexiones y apps → Conexiones, modelo y uso**, o el icono de enlace del chat): Google Drive, Google Tasks, Canvas (solo lectura) y otros servidores MCP, con inicio de sesión OAuth. En el chat necesitan tu API key de Anthropic. Detalle: [docs/CONEXIONES.md](docs/CONEXIONES.md).
- **Extensiones**: skills (instrucciones en `SKILL.md`) y servidores **MCP** remotos. Cada herramienta se marca a mano y los tokens se guardan cifrados. No se combinan con Mi Google.
- **Mi Google**: lectura de Gmail, Calendar y Drive con los conectores de tu cuenta de Claude. Solo lectura.
- **WhatsApp** (opcional): lee los mensajes de las notificaciones, los resume y redacta respuestas con Claude. No se guardan en el teléfono ni van a IA gratis; nada se envía sin tu confirmación.
- **Otras IA** (opcional, con tus claves), para chat simple: Groq, Gemini, NVIDIA y OpenRouter (planes gratis); OpenAI, Mistral, DeepSeek, Cerebras y Grok de xAI (de pago); **Local** (Qwen en la app, o un `llama-server` que montes tú en la Terminal; la vía manual está sin probar, ver [docs/IA-LOCAL.md](docs/IA-LOCAL.md)); y cualquier proveedor compatible con OpenAI. Puedes poner varias claves por proveedor y Zafiro pasa a la siguiente si una falla por autenticación, saldo o límite. En Automático las de pago no responden si no las eliges. Groq y Grok son empresas distintas.
- **Terminal**: Ubuntu (proot) descargable desde la app, con Claude Code instalado mediante su instalador oficial. Botones para instalar OpenCode, Gemini CLI, Codex CLI y Qwen Code, y opción (apagada por defecto) para pasarles tus claves.
- **Diseño Zafiro**: tema claro azul zafiro por defecto y **tema oscuro** opcional (casi negro azulado con acentos neón) en **Ajustes → Avanzado**. Iconos propios y movimiento reducido si lo pides en Android. Ver [docs/DISENO.md](docs/DISENO.md).
- **Mods** de órdenes de voz ([docs/MODS.md](docs/MODS.md)), copia de seguridad en JSON (sin claves ni memoria), idiomas descargables (inglés, portugués, francés) y actualizador interno.

## T-Code en la Terminal

En **Terminal → Herramientas de IA** aparece la tarjeta **T-Code** (editor de código para terminal) con estos botones:

- **Instalar** (o **Actualizar**, si ya está): copia el binario de la app al Ubuntu, en `/usr/local/bin/tcode`, y verifica su SHA-256 antes de dejarlo.
- **Abrir** (solo cuando está instalado): escribe `tcode` y Enter en la sesión de terminal activa. Si hay otro programa en primer plano, el texto le llega a él.

El binario es un build estático arm64 de T-CODE (rama `termux` de tcode-rs, commit `59863db`), incluido en `app/src/main/assets/linux/arm64/tcode` (4,6 MB). SHA-256: `060c983401863251aa5e182ae5406726990ff9af3cb04ea80f4626c52f196118`.

**Estado:** va incluido en el APK. El binario suelto se ejecutó a mano dentro del Ubuntu de la app y funcionó; instalarlo y abrirlo desde la tarjeta no consta como probado en un teléfono.

## Instalar

1. Descarga `Z4firo.apk` y permite instalar apps de esa fuente. Requiere Android 8 o superior y procesador `arm64-v8a`.
2. Abre el menú (☰) → **Terminal** e instala Linux.
3. En la terminal ejecuta `claude` e inicia sesión con tu cuenta.
4. Vuelve al chat y escribe.

Opcional: en **Ajustes → IA y claves → Claude Code** puedes poner una API key de Anthropic; el chat usará la API en lugar de Claude Code (salvo en Mi Google).

Las siguientes versiones se instalan desde **Ajustes → Avanzado → Actualizaciones**.

## Privacidad

- La app no lee ni guarda las credenciales de Claude. Claude Code se usa sin modificar.
- Las claves que pegues se guardan cifradas en el dispositivo (`EncryptedSharedPreferences`).
- Conversaciones y recordatorios se guardan en el teléfono. Lo que escribes a una IA en la nube se envía a ese proveedor.
- **La memoria viaja**: los recuerdos relevantes, incluidos los que aprendió sola, se envían con tu pregunta a la IA que responda, también a las gratis en la nube. Antes de guardar, Zafiro intenta filtrar contraseñas, claves y números de tarjeta, pero no es infalible.
- Con una carpeta de Obsidian, conversaciones, memoria y Pendientes también se escriben en ella. Zafiro solo escribe dentro de `Zafiro/` y `Zafiro-Memoria/`. Los fragmentos de notas que busca la IA Local no se reenvían después a la nube.
- El calendario y los pendientes que lee Qwen, y las respuestas que los usan, no se envían a la nube. Con la búsqueda de Groq sale la pregunta, sin historial, notas ni calendario.
- Los datos de Google y de servidores MCP no se envían a las IA gratis.
- La palabra «Zafiro» se reconoce en el teléfono, sin enviar audio a la IA.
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
├── data/     Room, ajustes cifrados, Linux (proot), Claude Code, IA gratis y local, copias, actualizador
├── domain/   modelos, interfaces y enrutado del chat
├── memory/   memoria        vault/  notas de Obsidian
├── voice/    órdenes y voz  wake/   palabra «Zafiro»   overlay/  orbe
├── system/   accesibilidad, notificaciones y control del teléfono
├── i18n/     textos y paquetes de idioma
└── ui/       Compose: chat, terminal, radar, ajustes
```

Las dependencias se crean a mano en `AppContainer`. Las versiones están en `gradle/libs.versions.toml`. Los paquetes de idioma están en `lang/`.

## Límites

- Máximo 5 adjuntos por mensaje. PDF hasta 20 MB, texto hasta 512 KB.
- Los adjuntos se envían solo en el turno en que se añaden.
- Qwen solo recibe una parte corta del historial y de los archivos de texto.
- Cuando responde Claude, el uso consume tu plan de Claude (o tu API key).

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
