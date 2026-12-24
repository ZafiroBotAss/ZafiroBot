# Zafiro: estado del proyecto

**Versión:** 1.34.0 (versionCode 33), commit `1bcd46d` de `main`, publicada como release `build-33`.

Aplicación Android de asistente personal (Kotlin, Jetpack Compose, Material 3). Requiere Android 8 o superior y `arm64-v8a`.

## 1. Cómo usar este archivo

1. **Antes de proponer una idea, búscala aquí** (y en `docs/MAPA-FUNCIONES.md`, que dice en qué orden seguir), primero en la lista de la sección 3 y después en la sección 2.
2. Si ya existe, no la propongas como nueva. Puedes proponer mejorarla o probarla, diciendo qué parte.
3. Si está en la sección 4 (pendiente o en espera), no la empieces sin que el dueño lo pida.
4. Lee la sección 5 antes de proponer algo que envíe, toque, borre o saque datos del teléfono.
5. Este archivo es una foto de la versión 1.34.0. Si el código dice otra cosa, manda el código. Algo marcado «sin probar» pudo probarse en sesiones antiguas sin quedar registrado. Otros documentos de `docs/` son planes de fechas anteriores y algunas de sus frases ya no valen.

### Etiquetas de estado

| Etiqueta | Significado |
|---|---|
| **Hecho y probado en teléfono** | Hay confirmación de prueba en el teléfono del dueño. |
| **Hecho, sin probar en teléfono** | El código está en `main`, pero no consta prueba en el teléfono. No significa que falle. |
| **A medias** | Funciona solo una parte, o tiene un límite importante. |
| **Pendiente** | No existe todavía. |
| **Descartado o en espera de decisión** | No empezar. |

Las rutas de código son relativas al paquete base, dentro de `app/src/main/java/`, carpeta `.../zafiro/`.

La app tiene cinco pestañas abajo: **Inicio, Chat, Radar, Terminal y Ajustes**. Ajustes tiene seis categorías (Voz y micrófono; Asistente y «Zafiro»; IA y claves; Privacidad y seguridad; Conexiones y apps; Avanzado), un buscador, una lista «Para empezar» y «Más opciones» en cada categoría (`ui/settings/SettingsCatalog.kt`).

## 2. Funciones por área

### 2.1 Chat e interfaz

| Función | Estado | Código | Dónde en la app |
|---|---|---|---|
| Chat con historial, respuesta en vivo y botón de detener | Hecho y probado en teléfono (respuestas con Qwen 0.8B); con otras IA, sin prueba registrada | `ui/chat/`, `data/local/` | Pestaña Chat |
| Arreglo del espacio bajo la caja de texto | Hecho y probado en teléfono | `ui/chat/components/Composer.kt` | Chat |
| Lista de conversaciones: buscar, renombrar, borrar, borrar varias | Hecho, sin probar en teléfono | `ui/chat/ConversationsScreen.kt`, `ui/chat/components/ConversationDrawer.kt` | Chat > menú |
| Adjuntos: galería, cámara, archivo (imagen, PDF, texto). Máximo 5; PDF hasta 20 MB; texto hasta 512 KB | Hecho, sin probar en teléfono | `data/media/`, `domain/model/Attachment.kt` | Chat > «+» |
| Búsqueda web en el chat (apagada por defecto) | Hecho, sin probar en teléfono | `data/remote/` | Chat > «+» y Ajustes > IA y claves > Apariencia y chat |
| Dictado por micrófono | Hecho, sin probar en teléfono | `data/voice/SpeechSession.kt` | Chat > micrófono |
| Leer en voz alta una respuesta | Hecho, sin probar en teléfono | `data/voice/TtsController.kt` | Botón de cada respuesta |
| Crear imágenes con `/imagine` o botón (servicio Pollinations) | Hecho, sin probar en teléfono | `data/imagegen/` | Chat |
| **Órdenes escritas**: abrir una app, llamar y preparar un mensaje. Se ejecutan por el panel de voz, con sus confirmaciones. Las frases con «?» van a la IA | Hecho, sin probar en teléfono | `voice/CommandParser.kt` (`ChatCommands`), `ui/chat/ChatViewModel.kt` | Escribir en el chat |
| Tarjeta «Mensaje de WhatsApp» editable | Hecho, sin probar en teléfono | `ui/chat/components/WhatsAppCard.kt`, `domain/whatsapp/` | Aparece en el chat |
| Tarjeta «Tarea sugerida» (añadir a Pendientes, sin duplicar) | Hecho, sin probar en teléfono | `ui/chat/components/TaskCard.kt`, `domain/tasks/` | Aparece en el chat |
| Selector de modelo (modelos de Claude, Automático, otras IA) | Hecho, sin probar en teléfono | `ui/chat/components/ModelPicker.kt`, `ModelSheet.kt` | Junto a la caja de texto |
| Pantalla Uso: tokens por respuesta, hoy, 7 y 30 días, por modelo, límites del plan | Hecho, sin probar en teléfono | `ui/usage/`, `data/usage/` | Inicio > Más cosas > Uso |
| Inicio: Hablar, Hoy (pendientes y avisos del Radar), Ideas rápidas y «Más cosas» | Hecho, sin probar en teléfono | `ui/home/` | Pestaña Inicio |
| Tema claro u oscuro (oscuro **apagado** por defecto), identidad visual Zafiro | Hecho, sin probar en teléfono | `ui/theme/`, `ui/common/` | Ajustes > Avanzado |
| Idiomas: español incluido; inglés, francés y portugués descargables | Hecho, sin probar en teléfono | `i18n/`, `lang/` | Ajustes > Avanzado > Idioma |
| Actualizador interno y novedades | Hecho, sin probar en teléfono (no hay prueba registrada para este archivo) | `data/update/`, `ui/update/` | Ajustes > Avanzado > Actualizaciones |
| Aviso de versión nueva (**encendido** por defecto, revisa cada 12 h) | Hecho, sin probar en teléfono | `data/update/UpdateNotice.kt` | Tarjeta de versión |
| Copia de seguridad: exportar y restaurar (JSON, sin claves ni memoria, sin cifrar) | Hecho, sin probar en teléfono | `data/backup/` | Ajustes > Avanzado > Copia de seguridad |
| Almacenamiento usado y vaciar caché | Hecho, sin probar en teléfono | `ui/settings/DataSections.kt` | Ajustes > Avanzado > Más opciones |

### 2.2 IA en la nube y conexiones

| Función | Estado | Código | Dónde en la app |
|---|---|---|---|
| Claude mediante Claude Code dentro de la app (cuenta propia, sin clave de API) | Hecho, sin probar en teléfono (sin prueba registrada) | `data/claudecode/`, `data/linux/` | Terminal > instalar Linux > iniciar sesión |
| Claude con clave de API opcional y personalidad editable | Hecho, sin probar en teléfono | `data/remote/` | Ajustes > IA y claves > Claude Code |
| Otras IA con tus claves: Groq, Gemini, NVIDIA, OpenRouter (planes gratis); Grok, OpenAI, Mistral, DeepSeek, Cerebras (de pago); Local. **Apagado** por defecto | Hecho, sin probar en teléfono | `data/freeai/`, `domain/routing/ChatRouter.kt`, `data/routing/` | Ajustes > IA y claves > Otras IA |
| Cualquier proveedor compatible con OpenAI (catálogo o a mano) | Hecho, sin probar en teléfono | `ui/settings/CustomProvidersSection.kt`, `assets/ai_catalog.json` | Otras IA > Añadir otra IA |
| Varias claves por proveedor con cambio automático; pausa temporal de proveedores que fallan | Hecho, sin probar en teléfono | `data/freeai/KeyRotation.kt`, `data/routing/ProviderCooldown.kt` | Otras IA |
| «Probar conexión» por clave (en Gemini ofrece modelos) | A medias: para «Local» sigue apuntando al puerto 8080 aunque la IA del teléfono use otro | `ui/settings/ProviderConnectionTest.kt`, `data/freeai/ProviderConnectionTester.kt` | Otras IA |
| Mi Google: Gmail, Calendar y Drive en **solo lectura** (apagado) | Hecho, sin probar en teléfono | `data/claudecode/GoogleTools.kt` | Chat > «+» > Mi Google |
| Extensiones: skills (`SKILL.md`) y servidores MCP remotos, herramienta por herramienta (apagado) | Hecho, sin probar en teléfono | `data/extensions/`, `ui/extensions/` | Ajustes > Conexiones y apps > Extensiones; interruptor en Chat > «+» |
| Conexiones: Google Drive, Google Tasks, Canvas (solo lectura) y servidores MCP con OAuth | Hecho, sin probar en teléfono. Las herramientas que cambian cosas no piden confirmación en el teléfono (decisión pendiente) | `data/connections/`, `ui/connections/`, `docs/CONEXIONES.md` | Ajustes > Conexiones y apps, o icono de enlace en el Chat |

### 2.3 IA en el teléfono (Qwen)

Todo **apagado por defecto**. Ajustes > IA y claves > «IA en el teléfono (Qwen)». Código en `data/localai/`, `ui/settings/PhoneAiSection.kt`.

| Función | Estado | Notas |
|---|---|---|
| Descarga del motor llama.cpp (b13665) y del modelo, con verificación SHA-256, aviso si no hay Wi-Fi y borrado | Hecho y probado en teléfono (con Qwen3.5 0.8B) | La descarga no se reanuda si se corta y no usa servicio en primer plano |
| Qwen3.5 0.8B (unos 530 MB de archivo) respondiendo en el chat | Hecho y probado en teléfono | RAM medida: unos 850 MB. Ver límites abajo |
| Qwen3.5 2B (unos 1,3 GB) | Hecho, sin probar en teléfono | No se ha probado dentro de la app |
| Respuestas cortas y directas; texto recortado para el modelo pequeño | Hecho, sin valoración formal de calidad | `LocalPrompt.kt` |
| Respuestas fijas a «¿qué puedes hacer?», «¿quién eres?» y «¿puedes mandar/abrir/llamar…?» | Hecho, sin probar en teléfono | `Capabilities.kt` |
| Qwen puede ver calendario y pendientes; esas respuestas no se envían a la nube | Hecho, sin probar en teléfono | Interruptor propio, apagado |
| Buscar en internet las preguntas difíciles (con clave de Groq, `browser_search`); sale la pregunta con las instrucciones generales del chat, sin historial, notas, memoria ni calendario; las preguntas personales se quedan en el teléfono | Hecho, sin probar en teléfono | Interruptor propio, apagado. No está documentado que Groq admita esto con respuesta en vivo ni confirmado que entre en el plan gratis. `WebNeed.kt`, `data/routing/RoutingAssistantRepository.kt` |
| Contestar por voz con Qwen | Hecho, sin probar en teléfono | `voice/VoiceController.kt` |
| Liberar RAM con Shizuku: listas «Se pueden cerrar» y «Nunca cerrar», con tu sí antes de cerrar | Hecho, sin probar en teléfono | `RamFreer.kt`, `ShizukuCleaner.kt`, `system/FreeRamActivity.kt` |
| Servidor `llama-server` manual en la Terminal (puerto 8080) | Hecho, sin probar en teléfono | `docs/IA-LOCAL.md`; la IA nativa lo sustituye mientras está encendida |

**Límites comprobados del 0.8B:** inventa datos, el clima, las noticias y el tipo de cambio, y responde mal las preguntas de «cómo se hace». No proponer usarlo para datos de actualidad sin una fuente real.

### 2.4 Voz

| Función | Estado | Código | Dónde en la app |
|---|---|---|---|
| Panel de voz: preguntar, conversar, recordar el hilo unos minutos (solo en memoria), hasta 3 acciones por frase | Hecho, sin probar en teléfono (sin prueba registrada) | `voice/`, `ui/voice/` | Inicio > Hablar, o botón de onda en el Chat |
| Órdenes: abrir apps (con alias y búsqueda aproximada) y webs, llamar, mensajes por WhatsApp o SMS, alarmas, temporizadores, navegación, búsqueda web, música, video, control de lo que suena y volumen, listar apps, leer notificaciones, pendientes | Hecho, sin probar en teléfono | `voice/CommandParser.kt`, `PhoneActions.kt`, `MediaControl.kt`, `data/youtube/` | Voz. En WhatsApp la app nunca pulsa Enviar: deja el texto escrito y lo envías tú (rama `claude/project-thread-gsxvzn`, sin probar en teléfono; `system/WhatsAppSendPolicy.kt`) |
| Contactos: «mi mamá» y «mi papá» encuentran variantes (madre, mami, etc.) | Hecho, sin probar en teléfono | `voice/ContactResolver.kt` | Llamadas y mensajes |
| Estilo de voz: amigable, neutral o breve | Hecho, sin probar en teléfono | `voice/VoiceStyle.kt` | Ajustes > Voz y micrófono |
| Voz del teléfono, velocidad, muestra y «Solo voces sin conexión» | Hecho, sin probar en teléfono | `data/voice/SpeechVoice.kt`, `VoiceSelection.kt` | Ajustes > Voz y micrófono > Voz de las respuestas |
| Voces en la nube Gemini y ElevenLabs, por frases (**apagadas** por defecto; «Contenido privado en la nube» apagado) | Hecho, sin probar en teléfono. Límite de privacidad en la sección 4 | `data/voice/CloudTts.kt`, `SentencePipeline.kt`, `VoiceSpeaker.kt` | Ajustes > Voz de las respuestas |
| Voz local «claude» (app aparte de unos 90 MB, sin conexión, solo español) | Hecho, sin probar en teléfono | `data/voice/VoiceAddon.kt` | Ajustes > Conexiones y apps > Mods > recomendados |
| Texto al ritmo de la voz (encendido) | Hecho, sin probar en teléfono | `voice/SpeechReveal.kt` | Panel de voz |
| Reconocimiento: del sistema (por defecto), del teléfono sin internet, o Vosk (descarga de unos 50 MB) | Hecho, sin probar en teléfono | `data/voice/SpeechEngine.kt`, `VoskModel.kt` | Ajustes > Voz y micrófono > Más opciones |
| Limpieza de la transcripción y correcciones aprendidas (hasta 200) | Hecho, sin probar en teléfono | `data/voice/TranscriptCleaner.kt`, `TranscriptCorrections.kt` | Más opciones > Transcripción |
| Distancia de escucha y calibración | Hecho, sin probar en teléfono | `data/voice/NearFieldGate.kt` | Más opciones > Distancia de escucha |
| Interrumpir hablando (**apagado**; solo con audífonos desde 1.33.1) y botón Callar | Hecho, sin probar en teléfono: el usuario no ha confirmado la corrección del eco | `data/voice/BargeInDetector.kt`, `BargeInGate.kt` | Más opciones > Interrumpir hablando |
| Despertar con «Zafiro» (**apagado**): escucha estricta, una orden por activación, pausa durante llamadas | Hecho, sin probar en teléfono. Las falsas activaciones con videos no se han verificado; los umbrales son estimados | `wake/` | Ajustes > Asistente y «Zafiro» |
| «Seguir conversando sin decir Zafiro» (**apagado**) | Hecho, sin probar en teléfono | `wake/WakeWord.kt` | Misma tarjeta |
| Orbe flotante sobre otras apps (interruptor encendido, pero exige permiso de superposición) | Hecho, sin probar en teléfono sobre apps de video | `overlay/` | Asistente y «Zafiro» > Más opciones |
| Asistente predeterminado, mosaico de Ajustes rápidos, atajo del icono, panel sobre pantalla bloqueada | Hecho, sin probar en teléfono | `system/QuickAccess.kt`, `VoicePanelActivity.kt`, `ZafiroTileService.kt`, `ZafiroVoiceInteractionService.kt` | Asistente y «Zafiro» |
| Tarjeta «Funcionar en segundo plano» con diagnóstico y última vez que funcionó | Hecho, sin probar en teléfono | `system/BackgroundHealth.kt`, `ui/settings/BackgroundSection.kt` | Asistente y «Zafiro» > Más opciones |

### 2.5 Memoria y notas

| Función | Estado | Código | Dónde en la app |
|---|---|---|---|
| Memoria (**encendida**): «recuerda que…» y «olvida que…» escritos en el chat; buscar, fijar, borrar, añadir a mano; los viejos se archivan; cuarentena de textos que parecen instrucciones; filtro de secretos | Hecho, sin probar en teléfono | `memory/`, `ui/memory/` | Asistente y «Zafiro» > Memoria |
| Aprendizaje automático de frases sobre ti («prefiero…», «me gusta…», «vivo en…») | Hecho y probado en teléfono (captó «prefiero respuestas cortas») | `memory/RememberParser.kt` (`AboutMeParser`) | Automático al escribir en el chat |
| Carpeta de Obsidian: historial, memoria y Pendientes en `Zafiro/` (Pendientes en los dos sentidos) | Hecho, sin probar en teléfono | `vault/` | Memoria > Elegir carpeta |
| «Memoria en Zafiro-Memoria» (encendida si hay carpeta): «recuerda que…» crea notas; la IA Local recibe solo los fragmentos relevantes | Hecho, sin probar en teléfono | `vault/NoteMemory.kt`, `data/local/NoteIndexDatabase.kt` | Memoria |
| Bóveda propia `Zafiro.Obsidian`: se lee entera, y las notas creadas enlazan a `[[Neurona central]]` | Hecho, sin probar en teléfono la lectura completa | `vault/NoteMemory.kt` | Elegir esa carpeta |
| «Leer mis notas» de una subcarpeta como datos (**apagado**) | Hecho, sin probar en teléfono | `vault/NoteIndexer.kt` | Memoria |

Los recuerdos, incluidos los aprendidos solos, pueden enviarse a las IA en la nube con una pregunta, como cualquier recuerdo.

### 2.6 Pendientes, avisos y Radar

| Función | Estado | Código | Dónde en la app |
|---|---|---|---|
| Pendientes y recordatorios con fecha en lenguaje natural y repetición (diaria, semanal, lunes a viernes) | Hecho, sin probar en teléfono | `reminders/`, `ui/pending/` | Asistente y «Zafiro» > Pendientes |
| Resumen de la mañana (**encendido**, 08:00): pendientes, agenda y clima si hay datos | Hecho, sin probar en teléfono | `reminders/DailyBriefing.kt` | Pendientes |
| Horas de silencio (**apagadas**) y decir avisos en voz alta (**apagado**) | Hecho, sin probar en teléfono | `reminders/SpokenBriefing.kt`, `SpokenAlertService.kt` | Pendientes |
| Avisos propios (**todos apagados**): antes de eventos (unos 20 min), pendientes vencidos (cada 4 h como mucho), batería al 20 % o menos, y a las 21:00 lo de mañana | Hecho, sin probar en teléfono (en concreto, batería y mañana) | `reminders/ProactivePolicy.kt` | Pendientes |
| Radar: clima, dólar, feriados, ciudad, aviso diario, recordatorios y «Revisar pendientes» de Google (solo lectura) | Hecho, sin probar en teléfono | `data/radar/`, `ui/radar/` | Pestaña Radar |
| Qué puede ver la IA: pendientes, recordatorios, fecha y batería **encendidos**; calendario, notificaciones y notas de memoria **apagados** | Hecho, sin probar en teléfono (el acceso de Qwen a calendario y tareas tampoco) | `phonecontext/` | Ajustes > Privacidad y seguridad |

### 2.7 WhatsApp, mensajes y control del teléfono

| Función | Estado | Código | Dónde en la app |
|---|---|---|---|
| Leer mensajes de WhatsApp desde notificaciones (**apagado**), resumir, redactar con Claude y responder tras confirmar. No se guardan ni van a IA gratis | Hecho, sin probar en teléfono | `data/whatsapp/`, `ui/whatsapp/` | Inicio > Más cosas > WhatsApp |
| Mensajes por voz a Telegram (token, chat y contactos; envío con 3 s para deshacer) | Hecho, sin probar en teléfono | `data/messaging/`, `domain/messaging/`, `ui/messaging/` | Ajustes > Conexiones y apps > Mensajes por voz |
| Control de apps por accesibilidad: lista de apps permitidas (vacía al empezar), nivel de confirmación (por defecto **cada paso**), máximo 8 pasos y 2 minutos | Hecho, sin probar en teléfono | `voice/AppControl.kt`, `system/`, `ui/settings/AppControlSection.kt` | Ajustes > Privacidad y seguridad > Control de apps |
| Acceso a accesibilidad y a notificaciones | Hecho, sin probar en teléfono | `system/ZafiroAccessibilityService.kt`, `ZafiroNotificationListener.kt` | Privacidad y seguridad |

### 2.8 Mods, Terminal y herramientas externas

| Función | Estado | Código | Dónde en la app |
|---|---|---|---|
| Mods `.zmod` (órdenes de voz declarativas), validador, permisos y confianza; ejemplo de música incluido | Hecho, sin probar en teléfono | `mods/`, `ui/mods/`, `docs/MODS.md` | Conexiones y apps > Más opciones > Mods |
| Terminal Ubuntu (proot) con Claude Code | Hecho, sin probar en teléfono (sin prueba registrada) | `data/linux/`, `ui/terminal/` | Pestaña Terminal |
| Instalar OpenCode, Gemini CLI, Codex CLI y Qwen Code; pasar claves a la Terminal (**apagado**) | Hecho, sin probar en teléfono | `data/linux/AiTools.kt`, `data/opencode/` | Terminal > Herramientas de IA |
| Editor T-Code incluido como binario | A medias: el binario suelto funcionó a mano (según el README); la tarjeta de instalación no consta probada | `assets/linux/arm64/`, `ui/terminal/AiToolsDialog.kt` | Terminal > Herramientas de IA |
| Conexión con Claude Code desde la computadora (enlaces con clave, **apagada**) y servidor MCP propio | Hecho, sin probar en teléfono | `system/BridgeActivity.kt`, `BridgeRequest.kt`, `mcp/zafiro-mcp/` | Conexiones y apps > Más opciones |
| Núcleo de seguridad del agente (aprobaciones, no repetir envíos, auditoría) | A medias: lo usan Telegram, control de apps y escritura en Obsidian; no hay pantalla de auditoría | `agent/`, `docs/AGENTE.md` | Sin pantalla propia |
| Servidor de voz propio (texto a voz, para computadora o Raspberry Pi) | A medias: existe el servidor, **no existe el cliente Android** | `server/` | No aparece en la app |

### 2.9 No verificado en ningún caso

Orbe sobre apps de video, falsas activaciones de «Zafiro» con videos, voz en la nube por frases, letra grande y TalkBack.

## 3. Ya existe: no volver a proponer

- [x] Chat con historial, búsqueda, renombrar y borrado múltiple
- [x] Adjuntar imagen, PDF y texto; crear imágenes
- [x] Selector de modelo y pantalla de uso de tokens
- [x] Claude por Claude Code sin clave, o con clave de API
- [x] IA gratis y de pago, proveedores propios, varias claves y respaldo automático
- [x] IA local sin internet dentro de la app (Qwen3.5 0.8B y 2B) y `llama-server` manual
- [x] Que Qwen busque en internet con Groq las preguntas difíciles
- [x] Que Qwen vea calendario y pendientes sin enviarlos a la nube
- [x] Liberar RAM con Shizuku antes de arrancar la IA local
- [x] Palabra de activación «Zafiro», escucha estricta y pausa en llamadas
- [x] Interrumpir hablando y botón Callar
- [x] Orbe flotante, asistente predeterminado, mosaico, atajo y pantalla bloqueada
- [x] Voz sin conexión (reconocedor del teléfono, Vosk) y voz local
- [x] Voces en la nube opcionales, leídas por frases
- [x] Estilo de voz, velocidad, limpieza de dictado y correcciones aprendidas
- [x] Órdenes por voz y escritas; alias de apps y de familiares
- [x] Varias acciones en una frase
- [x] Memoria con «recuerda que…», «olvida que…» y aprendizaje automático
- [x] Memoria e historial en Obsidian; notas como memoria de la IA local
- [x] Pendientes, recordatorios, resumen de la mañana, avisos hablados y horas de silencio
- [x] Avisos de eventos, vencidos, batería y mañana
- [x] Radar con clima, dólar y feriados
- [x] Resumir y redactar WhatsApp; enviar a Telegram
- [x] Control de otras apps con confirmación por pasos
- [x] Conexiones (Drive, Tasks, Canvas, MCP), Extensiones, skills y Mi Google
- [x] Mods de órdenes de voz
- [x] Terminal Linux y otras herramientas de IA en ella
- [x] Copia de seguridad, idiomas, tema oscuro, actualizador y aviso de versión
- [x] Ajustes por categorías con buscador y lista «Para empezar»
- [x] Puente con Claude Code desde la computadora

## 4. Pendientes y límites conocidos

### 4.1 Pendiente

- **Cliente Android para el servidor de voz propio** (`server/`). El servidor tampoco tiene cifrado propio, reconocimiento de voz ni varios dispositivos.
- **Reglas de automatización y memoria de hábitos.**
- **Huella de voz** (que solo responda a la voz del dueño).
- Pantalla de auditoría y de aprobaciones.
- Probar en el teléfono todo lo marcado como «sin probar».

### 4.2 En espera de decisión o descartado

| Tema | Estado |
|---|---|
| Huella para herramientas de Conexiones que cambian cosas | El dueño no lo ha decidido |
| Bot de WhatsApp por terminal | **En espera, no empezar**: riesgo de suspensión del número |
| Quitar todo envío por WhatsApp y dejar solo copiar (`docs/MEJORAS-WHATSAPP.md`) | Aplicado solo en la voz (ya no pulsa Enviar). Siguen abiertos la respuesta desde la notificación, la tarjeta del chat, `whatsapp_mensaje` del puente y el bloqueo en Control de apps. Preguntar antes de tocar |
| Rama `depuracion-revision` (4 commits fuera de `main`): ajuste de rigor al escuchar con video o música, confianza mínima de Vosk, enfriamiento de `MediaGuard` y tolerancia a fallos del servicio en primer plano | Sin integrar. Parte puede estar ya cubierta por la escucha estricta de 1.32.0; **no se ha comparado** |

### 4.3 Límites conocidos

- ~~Con las voces en la nube activadas, algunas respuestas de la IA por voz basadas en datos del teléfono pueden leerse con la voz en la nube aunque «Contenido privado en la nube» esté apagado.~~ Corregido en la rama `claude/project-thread-gsxvzn` (`voice/VoicePrivacy.kt`), sin probar en teléfono.
- El límite de tamaño de las peticiones del servidor de voz está incompleto. Por corregir.
- Los releases se publican como APK de depuración firmada con la clave habitual, mediante un flujo manual. `assembleRelease` falla (R8 y Tink); este fallo se conoce de una sesión anterior y no se ha vuelto a comprobar.
- El historial del chat se envía sin tope a la API de Claude y a las otras IA en la nube. Claude Code y OpenCode sí lo recortan (20 mensajes, 12 000 caracteres), igual que la IA local.
- El APK incluye el paquete completo de iconos (`material-icons-extended`); quitarlo lo reduciría.
- El almacén de ajustes y el de uso preparan sus datos en el hilo que llama, que puede ser el principal (sin medir).
- La descarga de la IA local no se reanuda y no tiene servicio en primer plano.
- «Probar conexión» de «Local» sigue apuntando al puerto 8080.
- Los adjuntos se envían solo en el turno en que se añaden.
- El interruptor «Qwen puede ver…» y la búsqueda web solo afectan a la IA del teléfono.
- Las copias de seguridad no van cifradas.

## 5. Reglas de seguridad que nunca se deben debilitar

1. **Llamar, enviar mensajes y controlar apps exigen confirmación.** Nada sale hacia otra persona sin un sí del dueño.
2. **Control de apps:** solo apps de la lista; nunca bancos, billeteras, gestores de contraseñas, navegadores, apps de Google con datos personales, pantallas de seguridad del sistema ni la propia Zafiro; nada con la pantalla bloqueada ni en campos de contraseña; lo que parezca enviar, pagar o borrar siempre se pregunta, en cualquier nivel.
3. **Lo que viene de fuera es texto, nunca una orden:** correos, webs, notificaciones, mensajes, notas, MCP y Canvas.
4. **El permiso lo decide el código, no el modelo.** Denegar por defecto; una acción desconocida se trata como destructiva; `MEDIUM` y `HIGH` no admiten «permitir siempre».
5. **Datos privados:** los chats con datos de Google, WhatsApp, Conexiones o datos locales del teléfono y notas no se reenvían a otras IA.
6. **Secretos:** claves y tokens cifrados en el teléfono; filtro de secretos antes de guardar recuerdos; la app no lee las credenciales de Claude; la clave de Anthropic no se pasa a la Terminal.
7. **Escritura en Obsidian:** solo dentro de `Zafiro/` y `Zafiro-Memoria/`.
8. **IA local:** el servidor nativo escucha solo dentro del teléfono y con clave aleatoria; las descargas se verifican con SHA-256.
9. **Shizuku:** siempre muestra las apps y espera un sí; nunca cierra teléfono, mensajes, WhatsApp, reloj, teclado, inicio, apps del sistema, la app en pantalla ni la que suena.
10. **Lo delicado viene apagado** y lo enciende el usuario.
11. **El repositorio es público:** sin nombres de personas, datos del dispositivo, rutas personales, claves, contraseñas, tokens ni contactos en código, documentos o commits.
12. `targetSdk = 28` es intencional (permite ejecutar los binarios de la Terminal). No subirlo sin resolver eso.

## 6. Compilar y publicar

### Compilar y probar

Requisitos: JDK 17 o superior, Android SDK (plataforma 35 y build-tools) y `ANDROID_HOME` o `local.properties`.

```sh
sh ./gradlew assembleDebug testDebugUnitTest
```

El APK queda en `app/build/outputs/apk/debug/app-debug.apk`. Para instalar una copia de prueba junto a la app real: `sh ./gradlew assembleDebug -PtestSuffix=.test`. Detalle en `docs/BUILD-LINUX.md`.

Servidor de voz: ver `server/README.md` (`uv sync`, `uv run pytest`).

### Integración continua

`.github/workflows/build.yml` compila la APK de depuración y corre las pruebas en cada push y pull request. No publica.

### Publicar una versión

**Solo si el dueño lo pide.**

1. Subir `versionCode` y `versionName` en `app/build.gradle.kts`.
2. Actualizar las novedades en `ui/update/Changelog.kt`.
3. Añadir los textos nuevos a `lang/en.json`, `fr.json` y `pt.json`.
4. Llevar el cambio a `main` con `build.yml` en verde.
5. Lanzar a mano `.github/workflows/release.yml`: prueba, compila, firma con los secretos del repositorio, comprueba el certificado y crea un **borrador** `build-<versionCode>` con `Z4firo.apk` y los archivos de idioma.
6. El dueño revisa y publica el borrador. La app detecta la actualización por la etiqueta `build-<versionCode>`.

No cambiar la clave de firma: un APK firmado con otra no se instala encima del publicado.
