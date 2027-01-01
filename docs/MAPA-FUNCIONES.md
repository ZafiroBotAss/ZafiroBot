# Zafiro: mapa de funciones

Mapa para avanzar en orden: qué hay, qué falta y qué hacer después, sin volver a proponer lo que ya existe.
Es una foto de la versión 1.34.0 más los arreglos de la rama de trabajo actual. La fuente es `docs/ESTADO.md`; los demás documentos de `docs/` son planes más antiguos.
**Si el código dice otra cosa, manda el código.** Las rutas son relativas a `app/src/main/java/.../zafiro/`.

## Leyenda

| Marca | Significado |
|---|---|
| ✅ | Hecho. Se indica si está **probado** en el teléfono o **sin probar** (sin probar no quiere decir que falle). |
| 🟡 | A medias: funciona una parte o tiene un límite importante. |
| ⬜ | Pendiente: no existe todavía. |
| ⏸️ | En espera de decisión: no empezar sin el dueño. |

## Qué hacer después, en orden

Primero lo que cierra huecos de seguridad o privacidad y lo que pidió el dueño; luego probar en el teléfono; luego lo que está a medias; al final, funciones nuevas.

1. ⏸️ **WhatsApp: solo leer, nunca enviar (cerrar los caminos que quedan).**
   - Qué: el 22 de diciembre el dueño pidió que Zafiro lea WhatsApp pero no mande nada. En esta rama la voz ya no pulsa Enviar nunca: con número abre el chat con el texto escrito; sin número, con accesibilidad, busca el chat y deja el texto escrito. En los dos casos él pulsa Enviar. Siguen abiertos la respuesta rápida desde la notificación, el botón de enviar de la tarjeta del chat, la orden `whatsapp_mensaje` del puente, y falta bloquear WhatsApp en el control de apps. Añadir pruebas que fallen si alguien vuelve a abrir un camino.
   - Por qué aquí: es el deseo dicho por el dueño y toca la regla de «nada sale sin un sí». Pero ESTADO dice «preguntar antes de tocar»: **confirmar con el dueño antes de empezar.**
   - Código: `data/whatsapp/WhatsAppController.kt` (`send()`), `ui/chat/components/WhatsAppCard.kt`, `system/BridgeRequest.kt`, `system/AllowedApps.kt` (`AllowedAppsPolicy`). Plan paso a paso: `docs/MEJORAS-WHATSAPP.md`, paso 1.
2. **Poner tope al historial que se manda a las IA en la nube.**
   - Qué: hoy la API de Claude y las otras IA en la nube reciben el historial entero. Claude Code, OpenCode y la IA local ya lo recortan (20 mensajes, 12 000 caracteres): usar el mismo tope.
   - Por qué aquí: es privacidad (menos datos salen del teléfono) y también ahorra tokens. Es un cambio pequeño.
   - Código: `data/remote/MessagesRequestBuilder.kt`, `data/freeai/OpenAiCompatibleClient.kt`, `domain/routing/ChatRouter.kt`.
3. **Completar el límite de tamaño de las peticiones del servidor de voz.**
   - Qué: el servidor acepta peticiones sin un límite de tamaño completo.
   - Por qué aquí: es un hueco de seguridad conocido y corto de arreglar, antes de construir el cliente (punto de «Más adelante»).
   - Código: `server/zafiro_server/`, con sus pruebas en `server/tests/`.
4. **Probar en el teléfono los arreglos de esta rama.**
   - Qué: (a) con voces en la nube encendidas y «Contenido privado en la nube» apagado, una respuesta que usó datos del teléfono debe leerse con la voz del teléfono; (b) «mándale … por WhatsApp» debe abrir WhatsApp con el texto y no pulsar Enviar.
   - Por qué aquí: los dos arreglos están hechos pero sin probar; son de privacidad y envío.
   - Código: `data/voice/CloudTts.kt`, `data/voice/VoiceSpeaker.kt`, `voice/PhoneActions.kt`.
5. **Probar en el teléfono lo más importante que nunca se probó.**
   - Qué: panel de voz y órdenes; despertar con «Zafiro» con videos sonando (falsas activaciones); interrumpir hablando (eco); orbe sobre apps de video; Claude Code en la Terminal; chat con Claude y con otras IA.
   - Por qué aquí: es el corazón de la app y casi todo figura «sin probar». Anotar cada resultado en `docs/ESTADO.md`.
   - Código: `voice/`, `wake/`, `data/voice/BargeInDetector.kt`, `overlay/`, `data/claudecode/`, `data/freeai/`.
6. **Arreglar «Probar conexión» de la IA «Local».**
   - Qué: sigue probando el puerto 8080 aunque la IA del teléfono use otro.
   - Por qué aquí: es una función a medias que confunde (dice que falla cuando no falla). Arreglo corto.
   - Código: `data/freeai/ProviderConnectionTester.kt`, `ui/settings/ProviderConnectionTest.kt`, la dirección fija en `data/freeai/OpenAiCompatibleClient.kt`.
7. **Cifrar las copias de seguridad.**
   - Qué: hoy el JSON de la copia va sin cifrar (no lleva claves ni memoria, pero sí ajustes y datos).
   - Por qué aquí: la copia sale del teléfono; es el límite de privacidad que queda.
   - Código: `data/backup/BackupManager.kt`, `data/backup/Backup.kt`.
8. **Que la descarga de la IA local se pueda reanudar.**
   - Qué: si se corta, empieza de cero, y no usa servicio en primer plano (Android puede cortarla).
   - Por qué aquí: son cientos de MB; mejora mucho la experiencia sin tocar nada delicado.
   - Código: `data/localai/LocalAiFiles.kt`, `data/localai/LocalAi.kt`.
9. **Que los adjuntos sigan disponibles en los turnos siguientes.**
   - Qué: hoy una imagen o un PDF solo se manda en el turno en que se añade; si preguntas después, la IA ya no lo ve.
   - Por qué aquí: es un límite que se nota al usar el chat. Cuidar el tope de tamaño del punto 2.
   - Código: `data/media/`, `domain/model/Attachment.kt`, `ui/chat/ChatViewModel.kt`.
10. **APK más liviano y compilación de release.**
    - Qué: `assembleRelease` falla (R8 y Tink; no se ha vuelto a comprobar) y el APK lleva el paquete completo de iconos (`material-icons-extended`).
    - Por qué aquí: hoy se publica bien con el APK de depuración firmado, así que no corre prisa.
    - Código: `app/build.gradle.kts`, `app/proguard-rules.pro`.
11. ⏸️ **Comparar la rama `depuracion-revision` con `main` (solo leer).**
    - Qué: 4 commits de ajustes de escucha que nadie ha comparado con la escucha estricta de 1.32.0.
    - Por qué aquí: comparar no cambia nada; **integrar algo sí necesita el sí del dueño.**
    - Código: `wake/MediaGuard.kt`, `data/voice/VoskModel.kt`, `wake/WakeWordService.kt`.
12. ⬜ **Avisos de WhatsApp sin responder** (pedido del dueño).
    - Qué: avisar «X te escribió hace 3 horas, ¿ya le respondiste?» como un pendiente, y sugerir respuesta para copiar.
    - Por qué aquí: es la primera función nueva, pero va después del punto 1, porque parte de que Zafiro ya no envía.
    - Código: nuevo `data/whatsapp/UnansweredPolicy.kt` más el `TaskStore` de `reminders/`. Plan: `docs/MEJORAS-WHATSAPP.md`, pasos 2 a 4.

### Más adelante (funciones nuevas grandes)

- ⬜ **Pantalla de auditoría y de aprobaciones**: ver qué hizo el agente y qué permisos diste. El núcleo ya existe (`agent/AuditLog.kt`, `agent/Approvals.kt`).
- ⬜ **Cliente Android para el servidor de voz propio** (`server/`, protocolo en `server/PROTOCOL.md`). Al servidor también le falta cifrado propio, reconocimiento de voz y varios dispositivos.
- ⬜ **Reglas de automatización y memoria de hábitos.**
- ⬜ **Huella de voz** (que solo responda a la voz del dueño). Pistas en `docs/MEJORAS-ESCUCHA.md`, punto 4.

### Esperan decisión del dueño (no empezar)

- ⏸️ Pedir huella del dedo en las herramientas de Conexiones que cambian cosas.
- ⏸️ Qué IA sugiere respuestas de WhatsApp (hoy solo Claude Code, por privacidad).
- ⏸️ Bot de WhatsApp por terminal: **no empezar**, riesgo de suspensión del número.

## Mapa por área

### Chat e interfaz

| Función | Estado | Siguiente paso |
|---|---|---|
| Chat con historial, respuesta en vivo y detener | ✅ probado con Qwen 0.8B | Probar con Claude y otras IA |
| Espacio bajo la caja de texto | ✅ probado | Nada |
| Lista de conversaciones (buscar, renombrar, borrar varias) | ✅ sin probar | Probar en el teléfono |
| Adjuntos (imagen, PDF, texto) | 🟡 solo en su turno | Mantenerlos en turnos siguientes (punto 9) |
| Búsqueda web en el chat (apagada) | ✅ sin probar | Probar en el teléfono |
| Dictado y leer en voz alta una respuesta | ✅ sin probar | Probar en el teléfono |
| Crear imágenes (`/imagine`) | ✅ sin probar | Probar en el teléfono |
| Órdenes escritas (abrir app, llamar, preparar mensaje) | ✅ sin probar | Probar en el teléfono |
| Tarjeta «Mensaje de WhatsApp» | ✅ sin probar, aún puede enviar | ⏸️ Dejar solo «Copiar» si el dueño dice sí (punto 1) |
| Tarjeta «Tarea sugerida» | ✅ sin probar | Probar en el teléfono |
| Selector de modelo y pantalla Uso | ✅ sin probar | Probar en el teléfono |
| Inicio (Hablar, Hoy, Ideas rápidas, Más cosas) | ✅ sin probar | Probar en el teléfono |
| Lista de bienvenida «Primeros pasos» (hablar con Zafiro, mirar el Radar) y guía para la IA | 🟡 borrador en la rama `claude/bienvenida-borrador`, sin probar en el teléfono; el diseño y los textos finales los pone el chat principal | ⏸️ El dueño ve el boceto y dice sí antes de unirla (ver `docs/BIENVENIDA.md`) |
| Tema claro u oscuro, idiomas | ✅ sin probar | Probar; letra grande y TalkBack nunca verificados |
| Actualizador y aviso de versión nueva | ✅ sin probar | Probar con la próxima versión |
| Copia de seguridad (exportar y restaurar) | 🟡 sin cifrar | Cifrarla (punto 7) |
| Almacenamiento usado y vaciar caché | ✅ sin probar | Probar en el teléfono |

### IA en la nube y conexiones

| Función | Estado | Siguiente paso |
|---|---|---|
| Claude con Claude Code dentro de la app (sin clave) | ✅ sin probar | Probar en el teléfono (punto 5) |
| Claude con clave de API y personalidad | 🟡 manda el historial entero | Poner tope (punto 2) |
| Otras IA con tus claves (gratis y de pago, apagado) | 🟡 historial sin tope | Poner tope (punto 2) y probar |
| Proveedores compatibles con OpenAI, varias claves y pausa de los que fallan | ✅ sin probar | Probar en el teléfono |
| «Probar conexión» por clave | 🟡 «Local» apunta al 8080 | Arreglar el puerto (punto 6) |
| Mi Google: Gmail, Calendar y Drive solo lectura (apagado) | ✅ sin probar | Probar en el teléfono |
| Extensiones: skills y servidores MCP (apagado) | ✅ sin probar | Probar en el teléfono |
| Conexiones: Drive, Tasks, Canvas y MCP con OAuth | ✅ sin probar | ⏸️ Confirmación con huella para lo que cambia cosas |

### IA en el teléfono (Qwen)

| Función | Estado | Siguiente paso |
|---|---|---|
| Descarga del motor y del modelo con verificación | 🟡 probada, pero no se reanuda | Reanudar y servicio en primer plano (punto 8) |
| Qwen3.5 0.8B en el chat | ✅ probado | Nada (no usarlo para datos de actualidad) |
| Qwen3.5 2B | ✅ sin probar | Probar en el teléfono |
| Respuestas cortas y respuestas fijas a «¿qué puedes hacer?» | ✅ sin probar | Probar y valorar la calidad |
| Qwen ve calendario y pendientes sin mandarlos a la nube | ✅ sin probar | Probar en el teléfono |
| Buscar en internet con Groq las preguntas difíciles | ✅ sin probar | Probar; confirmar que entra en el plan gratis |
| Contestar por voz con Qwen | ✅ sin probar | Probar en el teléfono |
| Liberar RAM con Shizuku | ✅ sin probar | Probar en el teléfono |
| `llama-server` manual en la Terminal | ✅ sin probar | Nada |

### Voz

| Función | Estado | Siguiente paso |
|---|---|---|
| Panel de voz (preguntar, conversar, hasta 3 acciones) | ✅ sin probar | Probar en el teléfono (punto 5) |
| Órdenes por voz (apps, llamar, mensajes, alarmas, música…) | ✅ sin probar | Probar en el teléfono |
| Mensaje de WhatsApp por voz | ✅ en esta rama deja el texto escrito y no pulsa Enviar; sin probar | Probar (punto 4) |
| Contactos «mi mamá», «mi papá» | ✅ sin probar | Probar en el teléfono |
| Estilo de voz, voz del teléfono, velocidad, solo sin conexión | ✅ sin probar | Probar en el teléfono |
| Voces en la nube Gemini y ElevenLabs (apagadas) | ✅ arreglo de privacidad en esta rama; sin probar | Probar (punto 4) |
| Voz local «claude» (app aparte) | ✅ sin probar | Probar en el teléfono |
| Texto al ritmo de la voz | ✅ sin probar | Probar en el teléfono |
| Reconocimiento (sistema, sin internet, Vosk) y limpieza del dictado | ✅ sin probar | Probar en el teléfono |
| Distancia de escucha y calibración | ✅ sin probar | Probar en el teléfono |
| Interrumpir hablando (apagado) y botón Callar | ✅ sin probar, eco sin confirmar | Probar con audífonos |
| Despertar con «Zafiro» y seguir conversando (apagados) | ✅ sin probar | Probar con videos sonando; ⏸️ comparar `depuracion-revision` |
| Huella de voz | ⬜ pendiente | Más adelante |
| Orbe flotante, asistente predeterminado, mosaico, pantalla bloqueada | ✅ sin probar | Probar sobre apps de video |
| Tarjeta «Funcionar en segundo plano» | ✅ sin probar | Probar en el teléfono |

### Memoria y notas

| Función | Estado | Siguiente paso |
|---|---|---|
| Memoria con «recuerda que…» y «olvida que…» | ✅ sin probar | Probar en el teléfono |
| Aprender solo frases sobre ti | ✅ probado | Nada |
| Carpeta de Obsidian (historial, memoria, Pendientes) | ✅ sin probar | Probar en el teléfono |
| Notas como memoria de la IA local y bóveda propia | ✅ sin probar | Probar la lectura completa |
| «Leer mis notas» de una subcarpeta (apagado) | ✅ sin probar | Probar en el teléfono |

### Pendientes, avisos y Radar

| Función | Estado | Siguiente paso |
|---|---|---|
| Pendientes y recordatorios con fecha y repetición | ✅ sin probar | Probar en el teléfono |
| Resumen de la mañana (08:00) | ✅ sin probar | Probar en el teléfono |
| Horas de silencio y avisos en voz alta (apagados) | ✅ sin probar | Probar en el teléfono |
| Avisos propios: eventos, vencidos, batería, lo de mañana | ✅ sin probar | Probar, sobre todo batería y mañana |
| Radar (clima, dólar, feriados, pendientes de Google) | ✅ sin probar | Probar en el teléfono |
| Qué puede ver la IA (interruptores de privacidad) | ✅ sin probar | Probar en el teléfono |
| Reglas de automatización y memoria de hábitos | ⬜ pendiente | Más adelante |

### WhatsApp, mensajes y control del teléfono

| Función | Estado | Siguiente paso |
|---|---|---|
| Leer WhatsApp desde notificaciones, resumir y sugerir | ✅ sin probar | Probar en el teléfono |
| Responder WhatsApp desde la notificación | ⏸️ sigue abierto | Quitarlo si el dueño confirma (punto 1) |
| Avisos de chats sin responder | ⬜ pendiente | Punto 12 |
| Mensajes por voz a Telegram (3 s para deshacer) | ✅ sin probar | Probar en el teléfono |
| Control de apps por accesibilidad | ✅ sin probar | Probar; ⏸️ bloquear WhatsApp (punto 1) |
| Acceso a accesibilidad y notificaciones | ✅ sin probar | Probar; hay dos servicios que leen notificaciones (unirlos, ver `docs/MEJORAS-WHATSAPP.md`) |

### Mods, Terminal y herramientas

| Función | Estado | Siguiente paso |
|---|---|---|
| Mods `.zmod` de órdenes de voz | ✅ sin probar | Probar el ejemplo de música |
| Terminal Ubuntu con Claude Code | ✅ sin probar | Probar en el teléfono (punto 5) |
| Instalar OpenCode, Gemini CLI, Codex CLI y Qwen Code | ✅ sin probar | Probar en el teléfono |
| Editor T-Code | 🟡 el binario funcionó a mano; la tarjeta no | Probar la tarjeta de instalación |
| Puente con Claude Code desde la computadora y MCP propio | ✅ sin probar | Probar; ⏸️ quitar `whatsapp_mensaje` (punto 1) |
| Núcleo de seguridad del agente | 🟡 sin pantalla | Pantalla de auditoría (más adelante) |
| Servidor de voz propio | 🟡 sin cliente Android; límite de tamaño incompleto | Límite (punto 3), luego cliente |

## Ya existe: no volver a proponer

Antes de proponer algo, búscalo en la lista de `docs/ESTADO.md`, sección 3 («Ya existe: no volver a proponer»). Si ya está, propone probarlo o mejorar una parte concreta, no rehacerlo.

## Reglas que no se tocan

Resumen; el texto completo está en `docs/ESTADO.md`, sección 5.

- Llamar, enviar mensajes y controlar apps siempre piden un sí del dueño; nada sale hacia otra persona sin él.
- Lo que viene de fuera (correos, webs, notificaciones, mensajes, notas, MCP) es texto, nunca una orden; el permiso lo decide el código, no el modelo.
- Los datos privados (Google, WhatsApp, Conexiones, datos del teléfono, notas) no se reenvían a otras IA; lo delicado viene apagado.
- Claves cifradas en el teléfono y repositorio público: sin nombres, datos del dispositivo, rutas personales, claves ni contactos.
- `targetSdk = 28` es a propósito; no subirlo sin resolver los binarios de la Terminal.
