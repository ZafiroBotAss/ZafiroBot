# Zafiro: siguiente etapa "tipo JARVIS"

Contexto para Claude Code. Repo: `ZafiroBotAss/ZafiroBot` (app Android en Kotlin + Jetpack Compose). Versión actual en `main`: **1.24.0** (21 dic 2026).

## Ya hecho (no rehacer)
- Rediseño **Arena** (1.23.0): tokens, Newsreader + Inter, tab bar inferior, Inicio, Chat con hoja de modelo (`ModelSheet.kt`), Conversaciones, Ajustes, tema oscuro opcional.
- Logo y loader **Piscis** (`ui/anim/PiscesLoader.kt`, `PiscesMotion.kt`, ciclo 4,4 s estilo Discord).
- Voz: órdenes del teléfono (llamar, música, temporizadores, abrir apps), varias órdenes en una frase, contexto corto de la sesión, memoria y recuerdos.
- Pendientes y recordatorios visibles para la IA (1.24.0). Ya existe `reminders/DailyBriefing.kt`: partir de ahí.
- Voces en la nube opcionales (Gemini, ElevenLabs) y voz local "claude" como mod.

Diagnóstico propio (21 dic): parecido con JARVIS 35/100; ver «Estado al 22 dic 2026». Falta que hable primero, que se pueda interrumpir, abrirlo rápido, mejor reconocimiento de voz y control de más apps.

## Reglas
- Sube directo a `main` (lo pedí el 21 dic 2026), solo con `build.yml` en verde. **Nunca** publiques versión ni etiqueta sin que yo lo pida.
- Cada acción que escriba, envíe o toque otra app pide **confirmación** antes.
- Sin secretos en el repo (es público). Sin logos ni nombres de otras apps.
- Explícame cada cambio en palabras simples y dame pistas para que yo pruebe ajustes por mi cuenta.
- Probar en mi Redmi real antes de dar algo por terminado.

## Estado al 22 dic 2026
Leer esto primero: resume lo que ya pasó después de escribir el plan.

### Ya en `main` y compilando en verde
- **Avisos hablados** (paso 1): `reminders/SpokenBriefing.kt`, alarma exacta y voz que respeta el silencio. Se activa en Pendientes.
- **Resumen de la mañana + tareas + memoria**: agenda y clima en el resumen, eventos de todo el día bien en hora de Lima, tarjeta «Tarea sugerida» en el chat, «olvida que…» en `memory/MemoryService.kt` y enganche `TaskSyncHub` listo para Google Tasks.
- **Interrumpir la voz** (paso 2): botón Callar + `BargeInGate.kt`. Apagado por defecto.
- **Acceso rápido** (paso 3): mosaico, atajo del icono y panel sobre la pantalla bloqueada (`VoicePanelActivity.kt`, `ui/settings/QuickAccessSection.kt`).
- **Voz sin conexión** (paso 4): `data/voice/SpeechEngine.kt`; reconocedor del teléfono y Vosk como descarga aparte.
- **Palabra de activación «Zafiro»**: `wake/WakeLogic.kt`, Vosk + filtro de volumen, vuelve a reposo tras 5 s.

### Compilación (CI)
- `.github/workflows/build.yml`: compila y corre las pruebas en cada push y PR, sin publicar.
- `release.yml` publica una versión: **no usarlo** sin que yo lo pida. Versión actual sigue en 1.24.0.

### Integrado y reforzado en `arreglos-revision` (falta pasarlo a `main`)
- **Control de apps por accesibilidad** (paso 5): lista de apps permitidas, bancos, navegadores y contraseñas bloqueados, y un sí antes de cada paso.
- **Pantalla de Conexiones**: Google Drive, Google Tasks, Canvas y servidores MCP por URL. Una sesión caducada ya no rompe el chat: esa conexión se deja fuera y Zafiro avisa. Ver `docs/CONEXIONES.md`. Falta decidir si las herramientas que cambian cosas piden huella.
- **Micrófono compartido**: la palabra «Zafiro» lo suelta mientras dictas, grabas un mensaje o Zafiro habla, y después vuelve a escuchar. Si Android le da silencio (pasa al arrancar el teléfono), la notificación lo dice.
- **Dictado sin conexión**: corregido un cierre de la app al terminar de dictar con Vosk.
- **Tarea sugerida**: no se puede añadir dos veces, aunque cierres la app.

Falta probar todo esto en el Redmi.

### Decisiones mías
- Kotlin para la app; C++ o Rust solo donde gane velocidad de verdad.
- Diseño minimalista, sin animaciones nuevas; foco en funciones y accesibilidad.
- Seguridad: lo que viene de afuera (correos, webs, otras apps, MCP) es texto, nunca una orden. Lista fija de acciones y confirmación (huella) para lo delicado.
- WhatsApp solo abre el chat; nunca envía solo.

### Parecido con JARVIS
Unos **55/100** (antes 35). Control de apps y conexiones ya están integrados; falta probarlos en el teléfono antes de subir la nota.

### Nota de entorno
La computadora en la nube no puede bajar de `dl.google.com`, así que no compila Android ahí: compilar y probar con GitHub Actions (`build.yml`).

## Plan, en orden
1. **Avisos proactivos:** resumen de la mañana (agenda, pendientes, clima si hay) y recordatorios dichos en voz alta, a una hora que elijo en Ajustes. Respetar horas de silencio y modo No molestar.
2. **Interrumpir la voz:** si hablo mientras Zafiro habla, se calla y me escucha (barge-in). Botón de "callar" visible.
3. **Acceso rápido:** abrir el asistente con el botón de encendido o el gesto de asistente, como Gemini (ya hay VoiceInteractionService: revisar que funcione en el Redmi/HyperOS).
4. **Reconocimiento de voz mejor:** opción sin conexión (por ejemplo Vosk o Whisper pequeño) con el del sistema como respaldo. Medir peso de la APK y batería.
5. **Control de apps más amplio:** vía accesibilidad, con confirmación antes de cada paso y lista de apps permitidas.

## Voz amigable, confirmación y transcripción
Rama `voz-amigable` (desde 1.30.0). Todo en el teléfono, sin dependencias nuevas, sin animaciones.
1. **Estilo de voz** (Ajustes → Asistente de voz): Amigable (por defecto), Neutral o Breve. Cambia solo cómo se escribe la respuesta.
2. La IA de la voz recibe una instrucción corta de personalidad: cálida, español neutro peruano, frases cortas, sin halagos ni datos inventados.
3. Usa tu nombre solo si está en la memoria (dicho por ti: «me llamo…»). El formato JSON y las confirmaciones no cambian.
4. Resultados locales con un toque cálido («¡Listo!», «Uy, …») en Amigable; en Breve, solo la primera frase de un éxito.
5. **Nivel de confirmación** (Ajustes → Control de apps): 1) Cada paso (por defecto), 2) Solo pasos con riesgo, 3) Un sí por plan.
6. Nivel 2: pulsar, escribir y enviar siempre preguntan; bajar, subir y volver se hacen solos (avisando en voz alta).
7. Nivel 3: el sí del plan vale para lo seguro; escribir, enviar, salir de la app (volver) y palabras delicadas preguntan.
8. Ningún nivel toca: lista de apps, bloqueo de bancos, contraseñas y navegadores, campo de contraseña, pantalla bloqueada, máximo 8 pasos y 2 minutos, parar si cambia la app, y el sí de cada paso solo con botón.
9. `ConfirmationPolicy` es pura y con pruebas; la tarjeta muestra el riesgo del paso y el registro de auditoría guarda el nivel.
10. **Vocabulario**: nombres de contactos (si ya diste permiso), apps instaladas, nombres de la memoria y palabras corregidas sesgan el reconocedor de Android 13+.
11. Vosk no se sesga: su gramática solo deja decir las palabras de la lista y rompería el dictado libre.
12. **Correcciones aprendidas**: si editas un dictado antes de enviarlo, Zafiro guarda «oído → querido» (máx. 200, se borra lo más viejo) y lo aplica antes de entender la orden.
13. Se ven y se borran en Ajustes → Asistente de voz → Transcripción. Solo aprenden de tus ediciones y nunca salen del teléfono.
14. **Limpieza del texto**: quita «eh», «mmm» y palabras repetidas, pasa «las ocho y media» a 8:30 y «veinte minutos» a 20, y en dictados pone mayúscula y punto.
15. Un interruptor «Texto tal cual» desactiva la limpieza. Falta probar todo en el Redmi.

## Pendiente de mi parte
- Probar la voz local "claude" en el Redmi (1.24.0). Si me gusta, se publica.
- **Bot de WhatsApp por terminal:** cualquier conexión no oficial (incluida la de terminal) puede hacer que suspendan el número, aunque mande pocos mensajes. Si lo hago, primero con un chip aparte; la vía oficial es la API de WhatsApp Business (tiene costo). No empezar este punto hasta que yo decida.

## Éxito de esta etapa
- Cada punto en su PR, compila (`assembleDebug`), pruebas en verde y probado en el Redmi.
- Al final, nueva nota de parecido con JARVIS y qué falta.

## Investigación (21 dic 2026)
Notas para cada paso del plan, revisadas contra el código de `main` 1.24.0 y la documentación oficial. Son ideas de partida: confirma cada una en el Redmi.

**Ojo general:** la app apunta a Android 9 (`targetSdk = 28`, por proot). Eso hoy facilita cosas (alarmas exactas sin permiso extra, menos límites en segundo plano), pero Google Play pide `targetSdk` 36 desde el 31 ago 2026, así que con este valor solo se reparte por GitHub. Si algún día sube el `targetSdk`, revisar los pasos 1 y 5.

### 1. Avisos proactivos hablados
- **Idea:** ya existe `BriefingWorker` (WorkManager), pero WorkManager no da hora exacta y HyperOS lo retrasa. Usar `AlarmManager.setExactAndAllowWhileIdle` para el resumen y los recordatorios; al sonar, decidir si se habla o solo se notifica.
- **Antes de hablar, revisar:** horas de silencio (ya está `QuietHours`), No molestar (`NotificationManager.getCurrentInterruptionFilter()` distinto de `INTERRUPTION_FILTER_ALL` = solo notificación), modo silencio o vibración (`AudioManager.ringerMode`) y si hay una llamada. Pedir foco de audio `AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK` para bajar la música mientras habla.
- **Contenido:** `DailyBriefing.build()` + agenda (`AndroidPhoneContext`, ya lee el calendario) + clima opcional con una API gratuita (revisar sus condiciones). Dejar en la notificación un botón "Escuchar" por si no habló.
- **Riesgos en HyperOS:** mata las apps en segundo plano. Hay que pedir al usuario "Inicio automático" y "Ahorro de batería: Sin restricciones" (dontkillmyapp.com/xiaomi). Un botón en Ajustes que abra la ficha de la app ayuda.
- **Archivos:** `reminders/ReminderWork.kt`, `ReminderConfig.kt` (añadir "hablar en voz alta" y hora), `ReminderScheduler.kt`, `ReminderNotifications.kt`, `data/voice/TtsController.kt`, uno nuevo tipo `reminders/SpokenBriefing.kt`, y la pantalla de Ajustes.

### 2. Interrumpir la voz (barge-in)
- **Fase A (fácil):** botón "Callar" grande en `VoicePanel` y tocar la esfera para cortar; llama a `TtsController.stop()` / `VoiceSpeaker.stop()` y pasa a escuchar.
- **Fase B:** mientras Zafiro habla, abrir el micrófono con `AudioRecord` y la fuente `VOICE_COMMUNICATION`, activar `AcousticEchoCanceler` y `NoiseSuppressor` si `isAvailable()`, y pasar el audio por un detector de voz. Si detecta voz ~300 ms seguidos: callar, soltar el micrófono y arrancar el reconocedor normal.
- **Librerías:** detector Silero VAD (licencia MIT), que se puede usar con sherpa-onnx (Apache 2.0, la misma familia de la voz "claude"). Para empezar, un umbral de volumen simple sirve para probar.
- **Riesgos:** la cancelación de eco cambia mucho entre teléfonos; en el altavoz del Redmi puede confundir la propia voz de Zafiro con la tuya. Probar primero con audífonos y subir el umbral si se corta solo.
- **Archivos:** `voice/VoiceController.kt` (estado `Speaking` y `say()`), `data/voice/TtsController.kt`, `data/voice/VoiceSpeaker.kt`, `ui/voice/VoicePanel.kt`, uno nuevo `data/voice/BargeInDetector.kt`.

### 3. Abrir con el botón de encendido o el gesto
- **Lo que hay:** `ZafiroVoiceInteractionService` con `supportsAssist` y la sesión que abre `VoicePanelActivity`. En emulador ya funcionó como asistente.
- **En el Redmi:** elegir Zafiro en Ajustes > Aplicaciones > Aplicaciones predeterminadas > Asistente digital. Luego buscar "botón de encendido" en el buscador de Ajustes y poner "asistente" al mantenerlo pulsado. En algunos Xiaomi ese botón solo abre Google/Gemini; el gesto de deslizar desde la esquina suele abrir el predeterminado. Probar los dos.
- **Mejoras:** mosaico en Ajustes rápidos (`TileService` + `startActivityAndCollapse`; en Android 13+ se puede pedir añadirlo con `requestAddTileService`), atajo al mantener el icono (`shortcuts.xml`), y que el panel se vea sobre la pantalla bloqueada (`setShowWhenLocked(true)` y `setTurnScreenOn(true)` en `VoicePanelActivity`). En Ajustes, un botón que abra la pantalla de apps predeterminadas y diga si Zafiro ya es el asistente (`RoleManager.isRoleHeld(ROLE_ASSISTANT)`).
- **Archivos:** `system/ZafiroVoiceInteractionService.kt`, `system/VoicePanelActivity.kt`, `AndroidManifest.xml`, nuevo `system/ZafiroTileService.kt`, `res/xml/shortcuts.xml`, `ui/settings/VoiceAssistantSection.kt`.

### 4. Reconocimiento de voz sin conexión
- **Orden recomendado:**
  1. **El del propio teléfono sin internet:** `SpeechRecognizer.createOnDeviceSpeechRecognizer` (Android 12+), y en Android 13+ `checkRecognitionSupport` y `triggerModelDownload` para bajar el paquete de español. No pesa nada en la APK. Depende de que el Redmi tenga el servicio de voz de Google.
  2. **Vosk** como descarga aparte (igual que la voz "claude"), no dentro de la APK: modelo `vosk-model-small-es-0.42`, 39 MB, Apache 2.0, da texto mientras hablas. Error de ~16 % en Common Voice frente a ~7,5 % del modelo grande (1,4 GB, no apto para el teléfono). Usa ~300 MB de RAM.
  3. **whisper.cpp** (MIT): mejor español, pero tiny pesa 75 MB y base 142 MB, no da texto en vivo y gasta más batería. Mejor para dictados largos que para conversar.
- **Respaldo:** si el sin conexión falla o entiende poco, volver al reconocedor actual (`SpeechRecognizers.create`).
- **Medir:** peso con Android Studio > Build > Analyze APK. Batería con `adb shell dumpsys batterystats --reset`, usar 10 minutos, luego `adb shell dumpsys batterystats com.dremarc.grokbot`.
- **Riesgos:** HyperOS puede cerrar el proceso si usa mucha RAM; el modelo pequeño se equivoca más con ruido.
- **Archivos:** `data/voice/SpeechInput.kt`, `data/voice/SpeechRecognizers.kt`, `voice/VoiceController.kt` (crea su propio reconocedor: unir los dos detrás de una interfaz común), `data/voice/VoiceAddon.kt` (modelo de descarga), `ui/settings/VoiceAssistantSection.kt`.

### 5. Control de apps más amplio
- **Lo que hay:** `SystemBridge` ya toca, desliza, lee la pantalla, pulsa por texto, escribe y hace scroll; `ScreenActionPolicy` bloquea bancos, gestores de contraseñas y apps personales de Google; `SensitiveStepPolicy` pide confirmar palabras como "enviar" o "pagar"; ya hay `agent/AuditLog.kt`.
- **Idea:** lista de apps permitidas que elijo en Ajustes (vacía por defecto). La IA arma un plan de pasos; cada paso se muestra y se dice ("Voy a pulsar 'Buscar' en YouTube, ¿sí?") y solo se hace con un sí. Botón flotante y palabra para parar, y límite de pasos y de tiempo.
- **Google Play:** Zafiro es un asistente, no una herramienta para personas con discapacidad, así que no puede marcar `isAccessibilityTool`. Play prohíbe usar accesibilidad para que la app "inicie, planee y ejecute acciones por su cuenta"; solo permite reglas fijas escritas por una persona, con aviso destacado y consentimiento dentro de la app. Con IA decidiendo los pasos no pasaría en Play; por GitHub sí, con las confirmaciones.
- **Riesgos:** en Android 13+ una APK instalada desde el navegador tiene "ajustes restringidos": para activar la accesibilidad hay que ir a Información de la app > ⋮ > Permitir ajustes restringidos. HyperOS muestra una espera de aviso al activarla y puede apagar el servicio si mata la app (de nuevo, Inicio automático). Pantallas con `FLAG_SECURE` salen en negro en la captura.
- **Archivos:** `system/SystemBridge.kt`, `system/ScreenActionPolicy.kt`, `system/SensitiveStepPolicy.kt`, `agent/ActionGate.kt`, `agent/PermissionPolicy.kt`, `res/xml/accessibility_service_config.xml` (añadir `android:isAccessibilityTool="false"`), una sección nueva en Ajustes y `voice/VoiceController.kt`.

### Fuentes
- Alarmas exactas: https://developer.android.com/about/versions/14/changes/schedule-exact-alarms
- Xiaomi en segundo plano: https://dontkillmyapp.com/xiaomi
- Cancelación de eco (Android 10+): https://source.android.com/devices/audio/implement-pre-processing
- Roles de Android (asistente): https://source.android.com/docs/core/permissions/android-roles
- Mosaicos de Ajustes rápidos: https://developer.android.com/develop/ui/views/quicksettings-tiles
- Reconocedor de voz: https://developer.android.com/reference/android/speech/SpeechRecognizer
- Modelos Vosk: https://alphacephei.com/vosk/models
- sherpa-onnx (VAD, palabra clave): https://k2-fsa.github.io/sherpa/onnx/
- whisper.cpp (tamaños): https://huggingface.co/ggerganov/whisper.cpp
- Accesibilidad en Google Play: https://support.google.com/googleplay/android-developer/answer/10964491
- Nivel de API en Play: https://support.google.com/googleplay/android-developer/answer/11926878
- Ajustes restringidos: https://support.google.com/android/answer/12623953

## Mejoras 22 dic 2026
Rama `mejoras-jarvis` (desde 1.30.0). Próxima versión 1.30.5, de arreglos: primero lo que corrige fallos reales.
1. **Segundo plano** (`system/BackgroundHealth.kt`): tarjeta en Ajustes que mira batería sin restricciones, alarmas exactas, notificaciones, accesibilidad y asistente predeterminado, y abre cada pantalla del sistema (Inicio automático de Xiaomi con respaldo a la ficha de la app).
2. Estado honesto: guarda la última vez que la palabra «Zafiro» escuchó de verdad y la última vez que sonó un aviso; nada que la app no pueda comprobar.
3. Alarmas y escucha ya se rearman al encender y al actualizar (`ReminderBootReceiver`, `WakeBootReceiver`): se revisa, no se duplica.
4. **Control de apps** (`voice/AppControl.kt`): sinónimos de botones (buscar/search/rechercher…), sin tildes ni mayúsculas, un reintento solo sobre el mismo nodo confirmado.
5. Motivos claros al parar: distinguir «no respondiste» de «dijiste parar»; las reglas de seguridad no cambian.
6. **Voz más natural** (`data/voice/SpeechText.kt`): quitar markdown, enlaces y emojis antes de hablar; expandir números, horas, fechas, porcentajes y abreviaturas en español.
7. Trocear en frases con pausas cortas en la voz del teléfono; tono ajustable junto a la velocidad. Voz «claude» y voces en la nube siguen opcionales y apagadas.
8. **Avisos con criterio** (solo si queda tiempo, apagado por defecto): clase pura que decide cuándo avisar (clase en 20 min, pendientes vencidos) con horas de silencio, No molestar y espera por tipo.
9. **Hábitos** (solo si queda tiempo): aprendizaje local, apagado por defecto, visible y borrable; solo sugiere, nunca actúa sin un sí; no va a la IA sin un interruptor nuevo en «Qué puede ver la IA».
10. Código mínimo: funciones puras, regex compiladas una vez, sin servicios ni sondeos nuevos, historial con tope.
11. Cada punto con pruebas unitarias en la JVM y `testDebugUnitTest assembleDebug` en verde antes de cada commit.
12. Textos en español en el código y traducidos en `lang/en|pt|fr.json`.
13. Seguridad intacta: confirmación antes de escribir, enviar o tocar otra app; lista permitida, sí por paso, bloqueo de contraseñas, bancos y navegadores; pantalla bloqueada protegida.
14. Lo de afuera (correo, web, notificaciones, MCP, Canvas) sigue siendo texto, nunca orden. WhatsApp solo abre el chat.
15. Falta probar en el Redmi: pantallas de HyperOS, Inicio automático y la voz troceada.

## Audio: sincronía y ruido
Rama `audio-sincronia` (desde 1.30.5). Quejas: el texto sale antes que la voz y tarda; mucho ruido; oye a gente a 2 m y corta.
1. **Texto al ritmo de la voz** (interruptor, encendido): el panel muestra la respuesta a medida que suena; voz del teléfono con `onRangeStart` (palabra a palabra), nube y «claude» por frase con `onStart`. Sin voz o si falla, todo el texto al momento.
2. Confirmaciones y errores siempre enteros y al momento: nunca se oculta lo que se va a enviar.
3. Primera frase partida en un trozo corto (60-80 caracteres en coma, dos puntos o conjunción) para que la voz arranque antes; el resto entero y en cola (`QUEUE_ADD`), sin huecos.
4. Voz ya caliente: panel (también al abrirlo con «Zafiro») y lectura del chat crean el motor antes de hablar.
5. Atributos de asistente (`USAGE_ASSISTANT`, `CONTENT_TYPE_SPEECH`) y foco de audio `GAIN_TRANSIENT_MAY_DUCK`, soltado al terminar o al callar.
6. Registro de tiempos con etiqueta `ZafiroTiming` (enviar, primer token, primera frase, voz empieza), apagado en release salvo que se active en Ajustes; sin datos del usuario.
7. Micrófonos propios (palabra «Zafiro», interrumpir hablando, dictado con Vosk): supresor de ruido y cancelador de eco si existen; nunca control automático de ganancia.
8. **Puerta de voz cercana** (`data/voice/NearFieldGate.kt`, pura y con pruebas): fondo de ruido adaptable + nivel mínimo de cerca; 280 ms de voz para empezar, 800 ms de silencio para terminar.
9. Ajuste «Distancia de escucha»: Cerca (por defecto), Normal, Lejos, con calibración opcional de 3 s que solo guarda un número.
10. El reconocedor del sistema no se puede filtrar: solo se le piden silencios más largos, y Ajustes lo dice claro.
11. La voz en la nube usa MediaPlayer (no AudioTrack propio): callar ya la suelta al momento. Piper y sherpa quedan fuera (complemento aparte).
12. Reglas intactas: confirmaciones, lista permitida, pantalla bloqueada, contenido privado fuera de la nube, panel cerrado = micrófono cerrado.
6. Voz en la nube por frases: `SentencePipeline.kt` pide la frase siguiente mientras suena la actual, en orden y sin solaparse; si una frase falla o tarda más de 1,5 s, el resto lo lee la voz del teléfono. El texto aparece frase a frase. Gemini lleva una instrucción de estilo (`GeminiTts.STYLE`) que nunca se muestra; ElevenLabs envía `voice_settings`. `SpeechText.pauses` normaliza la puntuación para ambas voces.

## Diagnóstico: Zafiro no responde sobre otras apps
Revisado el 22 dic 2026 con el código de `main` (71c447c) y consultas de solo lectura al Redmi (compilación instalada 1.30.5, no esta rama). Zafiro ya es el asistente predeterminado en el teléfono y tiene «Mostrar sobre otras apps» concedido.

1. **El micrófono «se activa solo» son falsas activaciones en bucle** (confianza alta en el mecanismo, media en qué sonido las provoca).
   - Evidencia: `dumpsys activity`/logcat muestran 11 arranques de `VoicePanelActivity` desde el propio uid de Zafiro (ruta del asistente, `pid -1`) cada 17-19 s entre 14:23:30 y 14:26:29, sin que el dueño hablara. `dumpsys audio` muestra el patrón: VOICE_RECOGNITION de la escucha (wake) se cierra, aparece 1 s de VOICE_COMMUNICATION y 9-10 s de VOICE_RECOGNITION, y vuelve la escucha.
   - Quién es quién: VOICE_COMMUNICATION (~1 s) es `data/voice/BargeInDetector.kt:56`, que se arma mientras Zafiro habla («No he entendido la orden»); VOICE_RECOGNITION (~10 s) es la sesión de Vosk del panel (`data/voice/SpeechSession.kt:363`), y entre ambos la de `WakeWordService`. El panel manos libres se cierra tras 5 s sin voz (`wake/WakeLogic.kt` `SILENCE_CLOSE_MS`), la escucha vuelve y, 10 s después, se dispara otra vez.
   - Por qué se dispara: la puerta de voz cercana (`NearFieldGate`) aprende el fondo muy despacio cuando hay sonido fuerte (8 s, `LOUD_RISE_TAU_MS`), así que un vídeo o música sostenidos mantienen la puerta abierta y Vosk oye al altavoz del propio teléfono; con dos parciales seguidos que digan «Zafiro» (`WakeConfirm`) basta. No había ninguna defensa ante la reproducción propia ni castigo tras una activación falsa.
2. **Micrófono compartido**: el servicio declara `foregroundServiceType="microphone"` y `FOREGROUND_SERVICE_MICROPHONE` (`AndroidManifest.xml`), arranca con `startForeground(..., TYPE_MICROPHONE)` (`WakeWordService.kt`) y el sistema lo confirma (tipos 0x80, `RECORD_AUDIO` en uso). Refutado como causa. Lo que sí fallaba: tras 10 fallos de `AudioRecord` o de lectura el servicio se rendía y se paraba (`MIC_RETRIES`, `fail()`), sin reintentos con espera; y no distinguía «otra app tiene el micrófono» (Android entrega ceros) de un fallo. El detector de micrófono mudo exige ceros exactos durante 5 s, así que la reproducción de medios no lo dispara: refutado como causa del parpadeo, pero se alarga a 15 s con medios activos por prudencia.
3. **Abrir el panel desde segundo plano** (confianza media). Android 10+ bloquea `startActivity` desde un servicio sin ventana visible. En el teléfono, `appops` muestra `MIUIOP(10021)` en `ignore` con un rechazo en el mismo instante que la consulta de `SYSTEM_ALERT_WINDOW`: es el permiso de HyperOS «Mostrar ventanas emergentes mientras se ejecuta en segundo plano», que parece estar denegado; `MIUIOP(10020)` (pantalla de bloqueo) sí está permitido. Hoy el panel sí se abre porque Zafiro es el asistente (`showSession`, `BAL_ALLOW_VISIBLE_WINDOW`), pero la ruta directa (`openPanel` con `SYSTEM_ALERT_WINDOW`) puede fallar sin aviso en HyperOS. Con el orbe, el servicio tiene una ventana visible y no depende de eso.
4. **«Abre WhatsApp»**: se ejecuta en `PhoneActions.launch` (`voice/PhoneActions.kt:99`) con `getLaunchIntentForPackage` y `FLAG_ACTIVITY_NEW_TASK` desde el contexto de la app. Desde el panel (actividad visible) o con la ventana del orbe visible está permitido; no se encontró fallo en esta ruta. Lo que no se puede verificar sin la voz del dueño: si sobre YouTube la activación ni siquiera ocurre (la puerta, ya abierta por el vídeo, no da un inicio claro) o si el reconocedor del panel oye al vídeo en lugar de la orden. Confianza media; pendiente de prueba en el teléfono.
5. **Carrera menor**: la pausa `WakePause.PANEL` la comparten el panel, el temporizador de gracia (15 s) y ahora el orbe; que uno la suelte libera a los demás. El orbe y la entrega al panel la reponen en orden.

### Cambios de esta rama
- Orbe flotante (`overlay/OrbOverlayService.kt`): ventana `TYPE_APPLICATION_OVERLAY` no enfocable con el orbe existente, estado, una línea de texto y botón «Callar». Solo con permiso y si el interruptor está encendido (`wake/WakeRoute.kt`); si no, panel como antes. Con el teléfono bloqueado no se usa.
- Las confirmaciones no viven en el orbe: si una orden pide confirmar, el orbe entrega a `VoicePanelActivity` (`EXTRA_RESUME`), donde siguen los botones de siempre. Lista permitida, bloqueos y confirmaciones no cambian.
- Escucha estable (`wake/WakeMachine.kt`): estados IDLE_LISTENING, CAPTURING, RELEASED_FOR_PANEL, SUSPENDED_BY_OTHER_MIC y ERROR_BACKOFF; reintento con espera de 2 s a 30 s; un solo `AudioRecord` a la vez; aviso una sola vez; registro `ZafiroWake` sin texto.
- No reaccionar al sonido del teléfono: fuente VOICE_COMMUNICATION con cancelador de eco y supresor de ruido si existen (si no, VOICE_RECOGNITION), `MediaGuard`: con medios sonando la puerta sube 8 dB, pide 220 ms más de voz y aprende el fondo en 1,5 s; solo se acepta un resultado final que sea exactamente «zafiro», «oye zafiro» o «hola zafiro». Tras una activación sin orden real el margen sube 4 dB por fallo (hasta 12) durante 60 s y no se vuelve a activar en 10 s por fallo.
- No se usa MediaProjection/AudioPlaybackCapture: sería la forma real de restar lo que suena, pero pide un permiso de pantalla cada vez que se inicia y un aviso permanente.
- Límite físico: si la voz y el vídeo suenan igual de fuerte desde el altavoz del teléfono, el micrófono no puede separarlos. Lo fiable es audífonos o bajar el volumen (hay una pista en Ajustes).

## Aviso de actualización
Un trabajo periódico de WorkManager (`data/update/UpdateNotice.kt`, cada 12 horas, con red y batería no baja) hace una sola petición anónima a la API pública de GitHub (releases de ZafiroBotAss/ZafiroBot, sin token ni datos personales) y no descarga nada. Si hay una versión más nueva, muestra una notificación por versión (canal «Actualizaciones»; se recuerda la última avisada) que abre la app con la tarjeta de actualización. Sin permiso de notificaciones no avisa y no lo pide. El interruptor «Avisarme cuando haya una actualización» (Ajustes, tarjeta de versión; activo por defecto) cancela el trabajo y con él las peticiones.
## Parámetros de audio
Rama `parametros-comandos`. Todos los valores ajustables viven en `data/voice/AudioTuning.kt`; las constantes antiguas (`NearFieldGate.START_MS`, `BargeInGate.DEFAULT_*`, `MediaGuard.*`, `WakeSpec.*`…) apuntan a él. Sin teléfono a mano: «Medir» marca lo que es una suposición y hay que probar en el Redmi.

| Parámetro | Antes | Ahora | Dónde | Qué afecta | Razón |
|---|---|---|---|---|---|
| Voz para empezar (`Gate.START_MS`) | 280 ms | 280 ms | `NearFieldGate` | Cuánta voz seguida abre la puerta | Una sílaba tónica dura 150-250 ms: 280 ms descarta golpes y toses sin perder el inicio gracias al pre-roll. Se mantiene. |
| Silencio para terminar (`Gate.HANGOVER_MS`) | 800 ms | 800 ms | `NearFieldGate` (Vosk) | Corte de la frase con Vosk | Las pausas entre palabras al dictar llegan a 400-600 ms; 800 ms protege el dictado. Se mantiene. |
| Hueco tolerado (`Gate.GAP_MS`) | 120 ms | 120 ms | `NearFieldGate` | No reiniciar la cuenta entre sílabas | Cubre consonantes oclusivas (p, t, k). Se mantiene. |
| Constantes de aprendizaje del fondo (`FALL/RISE/LOUD_RISE/STEADY_RISE`) | 0,2 / 2 / 8 / 1,5 s | igual | `NearFieldGate` | Cómo se adapta el fondo | Ya justificadas en el diagnóstico de arriba (música sostenida). Se mantienen. |
| Cerca / Normal / Lejos (mínimo, margen) | -38/15, -46/12, -54/10 dB | igual | `ListenDistance` | Distancia de escucha | Voz a 2 m llega unos 15 dB más baja que a 30 cm. Se mantienen. |
| Interrumpir hablando (margen, voz, calentamiento, mínimo, hueco) | 12 dB, 300 ms, 400 ms, -42 dB, 60 ms | igual | `BargeInGate` | Cuándo Zafiro calla porque hablas | 300 ms de voz sostenida evita cortar por un golpe; con el eco ya cancelado, 12 dB sobre el fondo es prudente. Medir si se corta solo. |
| Medios sonando (+margen, +voz) | +8 dB, +220 ms | igual | `MediaGuard` | Falsas activaciones con vídeo o música | Diseñado el 22 dic con evidencia del teléfono. Se mantiene. |
| Castigo tras activación falsa (paso, tope, duración, espera) | 4 dB, 3, 60 s, 10 s | igual | `MediaGuard` | Bucle de activaciones | Evidencia del diagnóstico. Se mantiene. |
| Cierre del panel sin voz | 5 s | 5 s | `WakeSpec.SILENCE_CLOSE_MS` | Cuándo vuelve a reposo | Se mantiene. |
| Pre-roll palabra «Zafiro» / dictado | 6 / 4 tramos | igual | `WakeSpec`, `SpeechSession` | No perder la primera sílaba | 600 ms y 400 ms cubren el arranque; más sería audio de otra persona. Se mantiene. |
| Silencio que cierra una orden (reconocedor del sistema) | 1500 / 1200 / 1200 ms (cierre / posible fin / mínimo) | 1200 / 1000 / 900 ms | `ListenTimeouts.COMMAND` | Tiempo muerto tras «abre WhatsApp» | Una orden corta no se continúa tras una pausa de 1,2 s; se ahorran unos 300 ms por orden. Es una pista para el motor de Google, que puede ignorarla. **Medir.** |
| Idem, esperando un sí o un no | 1500 / 1200 / 1200 ms | 900 / 700 / 500 ms | `ListenTimeouts.CONFIRMATION` | Confirmaciones | Respuesta de una palabra. **Medir.** |
| Idem, dictando el texto de un mensaje | 1500 / 1200 / 1200 ms | 1800 / 1500 / 1200 ms | `ListenTimeouts.DICTATION` | «¿Qué le digo a Ana?» | Quien dicta piensa entre frases: nunca se corta antes que antes. **Medir.** |
| Retención de texto llano antes de hablar (`PROSE_HOLD_CHARS`) | siempre 200 caracteres | primera frase completa + 40 caracteres sin `{` ni valla, y 200 como tope | `voice/ProseHold.kt`, `ReplyStream` | Tiempo hasta la primera palabra | La IA debía contestar solo JSON; si trae prosa y luego una acción, esa acción no se ejecuta (se avisa) y el JSON nunca se dice ni se muestra. Con la primera frase y 40 caracteres de comprobación se gana la mayor parte de los 200 caracteres (unos 40-50 tokens) sin cambiar la seguridad. **Medir** con `ZafiroTiming` (primera frase). |
| Primera parte corta de la voz (`LEAD_MIN/LEAD_MAX`) | 30-80 caracteres | igual | `SpeechText` | Arranque de la voz | Se mantiene. |
| Trozo máximo y pausa entre trozos | 220 caracteres, 120 ms | igual | `SpeechText` | Naturalidad | 220 cabe en una respiración; 120 ms es una pausa de coma. Se mantiene. |
| Pieza mínima en la nube / adelanto | 30 caracteres / 2 frases | igual | `SentencePipeline` | Frases pedidas por adelantado | Se mantiene. |
| Espera de la nube antes de caer a la voz del teléfono (`FAST_CLOUD_MS`) | 1,5 s | 1,5 s | `VoiceController` | Primera frase en la nube | Más corto fallaría con redes lentas, más largo se nota como silencio. Se mantiene. |
| Tiempos de espera de voz (`TIMEOUT_MS`, `LOCAL_TIMEOUT_MS`) | 8 s, 12 s | igual | `VoiceSpeaker` | Fallos de la voz | Se mantienen. |
| Velocidad por defecto | 1,0 | 1,0 | `VoiceSelection.DEFAULT_RATE` | Ritmo de la voz | 1,0 es el ritmo natural del motor; acelerar perjudica con ruido. Se mantiene; sigue siendo ajustable (0,5-2,0). |
| Tono por defecto | 1,0 | 1,1 | `VoiceSelection.DEFAULT_PITCH` | Cercanía de la voz del teléfono | Un tono medio algo más alto se percibe más cálido. **Suposición**: depende de la voz instalada; solo cambia el valor inicial (0,7-1,4 sigue ajustable). |
| ElevenLabs `voice_settings` | estabilidad 0,4, similitud 0,75, estilo 0,3, refuerzo activo | igual | `CloudTts` | Expresividad y latencia | `style` > 0 y el refuerzo añaden algo de latencia según la documentación del proveedor; se prefiere la expresividad. **Medir** el primer audio con estilo 0. |
| Tope de lectura en la nube | 800 caracteres | igual | `CloudTts.MAX_CHARS` | Cuota y tiempo | Se mantiene. |

Reglas que no cambian: contenido privado fuera de la nube, voces en la nube apagadas por defecto, confirmaciones y lista permitida.

### Qué medir en el teléfono
1. Tiempo hasta la primera palabra con el registro `ZafiroTiming` (primer token a primera frase): debería bajar con respuestas largas.
2. Las tres duraciones de silencio de `ListenTimeouts` con el reconocedor de Google: si corta una orden normal, subir `COMMAND.completeSilenceMs`.
3. El tono 1,1 con la voz instalada y, si molesta, volver a 1,0 en `AudioTuning.Speech.DEFAULT_PITCH`.
4. Estilo 0 en ElevenLabs si se nota retraso.

## Órdenes de voz
- Corpus de 224 frases (`CommandCorpusTest`): peruanas y de LatAm, con fallos del reconocedor («wasap», «yutub», «clod»), muletillas («a ver», «porfa», «oye»), horas en palabras y órdenes que deben ir a la IA. Antes: 130/224 (58 %). Ahora: 224/224.
- `AppAliases` (nombres que oye el reconocedor → nombre real), `AppMatcher` (búsqueda aproximada solo sobre las apps instaladas: 1 letra de diferencia en nombres de 4-5 letras, 2 en 6 o más, ninguna en menos de 4; si dos se parecen igual no elige y pregunta «¿Cuál abro…?»).
- Cancelar, quitar o apagar una alarma o temporizador ya no crea una alarma nueva; va a la IA.
- «Cállate», «silencio», «basta» y similares se responden con «Vale» sin llamar a la IA. Sin cambios: «siguiente», «anterior», «stop», «para», «repite» a secas siguen sin tocar la música (pueden ser respuestas a una pregunta).
- Linterna, brillo, Wi-Fi, Bluetooth, hora, fecha y batería no tienen orden local: van a la IA (comprobado en el corpus que no se confunden con volumen o música). Siguen pendientes si se quiere orden local.
- Seguridad igual: llamar y enviar piden confirmación, WhatsApp solo abre el chat, lo de afuera es texto.
- Tiempo de `CommandParser.parse`: del orden de decenas de microsegundos (en esta máquina, unos 40 µs antes y unos 55 µs ahora sobre una muestra mixta); irrelevante frente a la voz.
## Interfaz simple: inventario
Rama `interfaz-simple`. Antes del cambio (main a05a0a0). Cada línea: qué es y para qué sirve.

### Pantallas (rutas en `ui/navigation/AppNavHost.kt`, sin cambios)
- `home` Inicio: punto de partida.
- `chat` Chat con la IA; `conversations` lista de chats.
- `radar` Radar: tu día de un vistazo (agenda, clima, pendientes).
- `terminal` Terminal Linux y herramientas de IA.
- `settings` Ajustes (sub-páginas internas, ver abajo).
- `whatsapp` resumir y responder chats; `usage` tokens y límites.
- `connections` Google Drive, Tasks, Canvas y MCP; `extensions` servidores MCP; `mods` paquetes de órdenes.
- `messages` mensajes por voz (Telegram); `pending` pendientes y recordatorios; `memory` recuerdos y Obsidian.
- Fuera del grafo: panel de voz (`VoicePanel`, se abre con `voiceRequest` desde el asistente, el mosaico, el orbe y la tarjeta de «Zafiro») y `VoicePanelActivity`. No se tocaron.
- Barra inferior: Inicio, Chat, Radar, Terminal, Ajustes (sin cambios).

### Inicio antes (8 cosas que tocar)
- Logo y «¿Qué resolvemos hoy?» (texto).
- 4 mosaicos: Radar, WhatsApp, Uso, Terminal.
- 4 ideas: resumir WhatsApp, revisar uso, explicar algo, avisar que llego tarde.

### Ajustes antes (19 filas en la portada + una página de voz con 15 tarjetas)
Portada, tarjeta principal: Conexiones, modelo y uso · Claude Code (clave y personalidad) · Modelo · Otras IA · Asistente predeterminado (página de voz) · Segundo plano · Control de apps · Mensajes por voz · Pendientes · Memoria · Qué puede ver la IA · interruptor Tema oscuro · Actualizaciones.
Portada, «Avanzado»: Apariencia y chat (búsqueda web por defecto y tema) · Extensiones · Mods · Idioma · Copia de seguridad · Almacenamiento.
Página de voz, en una sola columna larga:
- Nota «Todo es opcional…» (texto de privacidad).
- Voz de las respuestas: voz del teléfono, local o en la nube; muestra, velocidad y tono; **Contenido privado en la nube** (apagado); Texto al ritmo de la voz; Medir tiempos; Solo voces sin conexión.
- Estilo de voz: amigable, neutral o breve.
- Reconocimiento de voz: del sistema, del teléfono sin internet o Vosk (descarga).
- Transcripción: texto tal cual y correcciones aprendidas.
- Interrumpir hablando (apagado por defecto).
- Distancia de escucha y calibración.
- Despertar con «Zafiro» (apagado por defecto).
- Permisos: Micrófono, Accesibilidad (con aviso previo), Acceso a notificaciones, Asistente predeterminado.
- Mostrar sobre otras apps + interruptor del orbe + pista de HyperOS.
- Mosaico de Ajustes rápidos y otras formas rápidas.
- Conexión con Claude Code (interruptor y clave ZAFIRO_TOKEN).

## Interfaz simple: diseño
1. **Mostrar poco al principio.** Inicio tiene 5 bloques: Hablar con Zafiro, Escribir un mensaje, Hoy (pendientes de hoy, toca para abrir Pendientes), Ideas rápidas (2) y «Más cosas» plegado (Radar, WhatsApp, Uso, Terminal y las otras 2 ideas). Nada se quitó: todo está a un toque. Modelo puro en `ui/home/HomeLayout.kt`.
2. **Ajustes en 6 categorías** con nombres de tarea: Voz y micrófono · Asistente y «Zafiro» · IA y claves · Privacidad y seguridad · Conexiones y apps · Avanzado. Dentro, primero lo importante (máx. 5) y el resto bajo «Más opciones», plegado. Hay buscador (busca también por nombres técnicos como «vosk» o «tts»). Modelo puro en `ui/settings/SettingsCatalog.kt`, pantalla en `SettingsHome.kt`.
3. **«Para empezar»** arriba de Ajustes: Micrófono, Asistente predeterminado, Mostrar sobre otras apps, y solo si se usan, Voz sin internet (si «Zafiro» o Vosk están activos) y Accesibilidad (si hay apps permitidas). Cada paso: una frase de por qué, un botón y «Listo»/«Falta» escrito (no solo color). Reusa las comprobaciones de siempre; no pide permisos nuevos. Accesibilidad sigue pasando por el aviso previo.
4. **Lenguaje simple.** Sin «Vosk», «TTS», «STT» ni «AEC» en títulos y resúmenes principales (lo comprueba una prueba). Los nombres técnicos quedan dentro de las tarjetas avanzadas.
5. **Seguridad igual de fuerte.** Privacidad y seguridad muestra, como principales: Qué puede ver la IA, Control de apps (lista y nivel de confirmación), Voces en la nube (enlace a la tarjeta de voz; el interruptor de contenido privado sigue donde estaba y apagado), Accesibilidad y Acceso a notificaciones. La conexión con Claude Code pasó a «Más opciones» de Conexiones (más escondida que antes, no menos). Ningún valor por defecto cambió.
6. **Accesibilidad.** Filas de 56–64 dp, botones de 48 dp o más, resúmenes en 2 líneas para letra grande, «Más opciones» con estado «Abierto/Cerrado» para TalkBack, títulos como encabezados.
7. **Compose barato.** Listas cortas, `remember` para la búsqueda y el estado de los pasos, datos de Hoy cargados una vez en IO.

### Después, en números
- Inicio: de 8 elementos que tocar a 5 bloques (6 cosas que tocar con «Más cosas» cerrado).
- Ajustes: de 19 filas + una página con 15 tarjetas a 6 categorías + «Para empezar» (3 a 5 pasos) + buscador.
- Por categoría (principales / en «Más opciones»): Voz y micrófono 3/4 · Asistente y «Zafiro» 4/3 · IA y claves 3/1 · Privacidad y seguridad 5/0 · Conexiones y apps 3/2 · Avanzado 4/1. Total 33 entradas: las 32 de antes y «Voces en la nube».
- Pruebas: `SettingsCatalogTest` (ningún ajuste perdido ni repetido, máx. 6 categorías y 5 principales, sin jerga, búsqueda, lista «Para empezar») y `HomeLayoutTest`.

## Interfaz simple: pendientes para Haiku
Tareas pequeñas. Reglas: sin comentarios en Kotlin nuevo; cada texto nuevo de `tr("…")` va también en `lang/en.json`, `fr.json` y `pt.json` (clave en español, JSON válido, sin repetir claves); correr `bash ./gradlew :app:testDebugUnitTest :app:assembleDebug` y que salga 0. No tocar `voice/`, `data/voice/`, `wake/`, `overlay/`, `ui/voice/` ni `server/` hasta que la otra rama esté en `main`.
- [ ] Actualizar rutas viejas «Ajustes → Otras IA» a «Ajustes → IA y claves → Otras IA» en: `data/opencode/OpenCodeAssistantRepository.kt`, `domain/routing/ChatRouter.kt`, `ui/chat/components/ModelSheet.kt`, `ui/chat/components/ModelPicker.kt` (2), `ui/terminal/AiToolsDialog.kt`, `ui/settings/VoiceOutputCard.kt`. Clave nueva + traducciones; no borrar las claves viejas de los JSON en esta tarea.
- [ ] Igual para «Ajustes → Pendientes» y «Ajustes → Memoria» → «Ajustes → Asistente y «Zafiro» → Pendientes/Memoria» (`reminders/ReminderMessages.kt`, `memory/ChatMemory.kt`), y «Ajustes → Qué puede ver la IA» → «Ajustes → Privacidad y seguridad → Qué puede ver la IA» (`ui/pending/PendingScreen.kt`).
- [ ] Después de unir la rama de voz: lo mismo en `voice/AiActionParser.kt`, `voice/VoiceController.kt` (Otras IA) y `voice/PhoneActions.kt` (Control de apps → Privacidad y seguridad → Control de apps).
- [ ] Revisar en el teléfono con letra 1,3: portada de Ajustes, cada categoría abierta y cerrada, Inicio con «Más cosas» abierto. Anotar textos cortados.
- [ ] TalkBack: comprobar que «Más opciones» y «Más cosas» dicen «Abierto/Cerrado» y que cada paso de «Para empezar» dice «Listo» o «Falta».
- [ ] Mostrar el valor actual en más filas (como ya hacen Modelo y Apariencia): Idioma (idioma activo) y Actualizaciones (versión instalada). Solo lectura, sin lógica nueva.
- [ ] Revisar traducciones nuevas en fr y pt con alguien nativo (las hizo Claude).
- [ ] Opcional, decidir con el dueño: mostrar «Para empezar» también en Inicio mientras falte algún paso (un solo renglón con enlace a Ajustes).
