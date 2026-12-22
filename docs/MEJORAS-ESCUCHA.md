# Mejoras de la escucha de Zafiro

Pedido de DREMARC (llamada del 22 dic 2026): que Zafiro esté "dormido" y solo despierte al oír «Zafiro», como un portero; que solo le escuche a él; y que no tome como orden lo que no va dirigido a Zafiro.

Este archivo son **pistas para Claude Code**, archivo por archivo. No cambia código. Revisado contra `main` en la versión 1.31.0 (commit e1498d6).

## Estado (22 dic 2026, noche)
Ya programado en la rama `claude/project-thread-1fpcp1` (pasa a `main` solo con `build.yml` en verde). Falta probarlo en el Redmi.
- **Punto 1 hecho:** tras cada respuesta, el panel y la burbuja se cierran y vuelven a esperar «Zafiro». Interruptor nuevo «Seguir conversando sin decir «Zafiro»», apagado por defecto (`WakeWord.keepConversation`).
- **Punto 2 hecho:** durante una llamada o con el timbre sonando, la escucha se pausa y suelta el micrófono (`CallGuard`, estado `WakeState.InCall`).
- **Punto 3 hecho:** palabras señuelo en `WakeSpec.GRAMMAR`; solo despierta con un resultado final de Vosk que **empieza** con «Zafiro» (`GrammarMatch.leads`) y con seguridad de 0,75 o más (`WakeConfidence`, `AudioTuning.Wake.MIN_CONFIDENCE`). Si la voz termina sin que Vosk cierre la frase, se le pide el final antes de olvidarla.
- **Punto 4 (huella de voz) pendiente.**
- Para ver qué oye el portero: `adb logcat -s ZafiroWake` muestra cada «oído … seguridad=… -> despierta/ignorado».

## Qué se vio en el video (22 dic, 18 s)

Me basé en fotogramas sacados del video, uno por segundo; no pude oír el audio.

- En pantalla estaba la app de Claude con la llamada de voz, y encima la **burbuja flotante de Zafiro** (el "orbe", `overlay/OrbOverlayService.kt`).
- La burbuja pasa por «Pensando… con la que visual», luego «Escuchando… acá en perú es», luego «Pensando… acá en perú es clási…».
- Esas frases son de lo que decía Claude por el altavoz. Nadie dijo «Zafiro» antes de cada una.

**Conclusión:** el agujero más grande no es el portero, es la **conversación de la burbuja**. Una vez abierta, después de cada respuesta vuelve a escuchar sola (`OrbStep.LISTEN_AGAIN`) con el reconocedor del sistema, que acepta cualquier voz: sin «Zafiro», sin filtro de cercanía y sin saber quién habla. Con una llamada en altavoz, se queda dando vueltas con lo que dice la otra persona.

No se puede saber por los fotogramas cómo se abrió la burbuja (por «Zafiro», por la voz de Claude o por el botón de asistente).

## Respuesta corta a "¿gasta recursos el micrófono siempre encendido?"

Para oír una palabra, el micrófono tiene que estar abierto; eso gasta poco. Lo que gasta es lo que corre detrás. Hoy ya hay tres niveles (ver `wake/WakeLogic.kt`): un filtro de volumen casi gratis, Vosk solo cuando hay voz cerca, y la conversación completa solo después de «Zafiro». Lo que más pesa es que Vosk queda cargado en memoria (unos 50 MB) mientras la función está encendida. Para medirlo: `adb shell dumpsys batterystats --reset`, dejarlo 1 hora en reposo, y luego `adb shell dumpsys batterystats com.dremarc.grokbot`.

## Pistas, en orden de importancia

### 1. La burbuja no debe seguir escuchando sola (lo más importante y lo más fácil)

Archivos: `wake/WakeRoute.kt` (`OrbSession.step`), `wake/WakeLogic.kt` (`HandsFree.step`), `overlay/OrbOverlayService.kt` (`step()`), `data/voice/AudioTuning.kt`.

- Pista: añadir un ajuste «Seguir conversando sin decir Zafiro», **apagado por defecto**. Apagado, `OrbSession.step` devuelve `CLOSE` donde hoy devuelve `LISTEN_AGAIN`, y la escucha vuelve al portero (`WakeWord.resume(WakePause.PANEL)`).
- Encendido, que la nueva escucha dure menos: `SILENCE_CLOSE_MS` de 5 000 a unos 3 000 ms, solo para la burbuja.
- Pista extra: si al volver a escuchar el texto no empieza con «Zafiro» **y** hay otra app reproduciendo voz (ver punto 2), descartarlo y cerrar. `WakeMatcher.matches()` ya sirve para revisar el texto.
- Prueba unitaria: en `WakeRouteTest.kt`, un caso con el ajuste apagado que espere `CLOSE` tras `VoiceStatus.Idle` sin error.

### 2. Saber cuándo hay una llamada o un video sonando

Archivo: `wake/WakeWordService.kt` (`isMediaPlaying()`), `wake/MediaGuard.kt`.

- Hoy solo mira `AudioManager.isMusicActive`. Durante una llamada o un chat de voz eso da **falso**, así que Zafiro cree que no suena nada y no sube la exigencia.
- Pista: considerar "suena algo" también cuando `audioManager.mode` es `MODE_IN_CALL` o `MODE_IN_COMMUNICATION`, o cuando `audioManager.activePlaybackConfigurations` trae un uso `USAGE_VOICE_COMMUNICATION`, `USAGE_MEDIA` o `USAGE_ASSISTANT`. Sacarlo a una función pura (por ejemplo `PlaybackKind.from(...)`) para probarla sin Android, como `MediaGuard`.
- Ajuste nuevo y simple: «No escuchar durante llamadas» (encendido por defecto). Si hay llamada, el servicio se pausa igual que hoy con `WakeWord.pause(...)`, y vuelve al colgar.

### 3. Que el portero sea más exigente con la palabra

Archivos: `wake/WakeLogic.kt` (`WakeSpec.GRAMMAR`, `WakeConfirm`), `wake/MediaGuard.kt` (`accept`), `wake/WakeWordService.kt` (`listenLoop`).

- **Palabras señuelo.** La gramática solo deja a Vosk elegir entre «zafiro», «oye zafiro», «hola zafiro» o «[unk]». Con tan pocas opciones, sonidos parecidos terminan como «zafiro». Pista: añadir palabras que suenen parecido y no despierten nada: «safari», «zafar», «sabía», «a fin», «así», «zapato», «suspiro», «fíjate». Así Vosk tiene dónde poner lo que no es «Zafiro».
- **Seguridad de Vosk.** Llamar `recognizer.setWords(true)`: el resultado final trae `conf` por palabra. Pista: aceptar solo si la palabra «zafiro» tiene `conf` de 0,85 o más (probar 0,8 a 0,9 en el Redmi). Ponerlo en `AudioTuning.Wake` como `MIN_CONFIDENCE`.
- **Siempre frase exacta.** En `MediaGuard.accept`, hoy `if (!media) return true` deja pasar un resultado parcial cualquiera que contenga «zafiro». Pista: pedir siempre `exactGrammar && isFinal`, y `onset` solo cuando suena algo. Cuesta medio segundo más, a cambio de muchas menos falsas.
- **Sensibilidad en Ajustes.** Un selector Baja / Normal / Alta que mueva a la vez `MIN_CONFIDENCE`, `WakeConfirm(needed)` y el margen extra del filtro. Mejor un selector que cinco números.

### 4. Que solo despierte con su voz (huella de voz en el teléfono)

Todo sin internet y gratis. Archivos nuevos sugeridos: `wake/OwnerVoice.kt` (lógica pura) y una tarjeta en Ajustes > Asistente de voz.

- **Opción A, la más directa: Vosk con modelo de hablante.** La app ya usa Vosk 0.3.75. Vosk tiene un modelo aparte de unos 13 MB (`vosk-model-spk-0.4`, Apache 2.0) que devuelve un vector («spk») con cada resultado final. Pista: comprobar en las clases Java de Vosk que existan `SpeakerModel` y `Recognizer.setSpeakerModel(...)`; si existen, bajar el modelo como ya se baja el de español (`data/voice/VoskModel.kt`, con su huella fijada).
- **Opción B, más precisa pero más pesada: sherpa-onnx** (Apache 2.0) con un modelo de "speaker embedding" pequeño. Mejor para después, si la A falla mucho.
- **Cómo guardar la huella:** pantalla «Grabar mi voz»: decir «Zafiro» 5 veces. Guardar solo el **promedio de los vectores** (unos números), nunca el audio, en el almacenamiento privado de la app. Botón para borrarla.
- **Cómo usarla:** cuando el portero oye «Zafiro», comparar el vector de ese momento con la huella (similitud de coseno) y despertar solo si pasa un umbral. Empezar en 0,6 y ajustar en el Redmi. Poner la cuenta en `OwnerVoice.kt` con pruebas, como `WakeLogicTest.kt`.
- **Aviso honesto:** esto filtra voces de TV, del altavoz y de otras personas, pero **no es una cerradura**. Una grabación de su voz podría pasar. Las acciones delicadas siguen pidiendo la huella del dedo.
- **Interruptor** «Solo mi voz», apagado hasta que haya huella grabada.

### 5. Eco: su propia voz y otros audios

Archivos: `wake/MediaGuard.kt` (`MicSourcePlan`), `data/voice/MicEffects.kt`, `data/voice/BargeInGate.kt`.

- La voz de Zafiro ya está cubierta: mientras habla, el portero suelta el micrófono (`voiceBusy()`), y el botón Callar usa el cancelador de eco.
- El cancelador de eco de Android quita sobre todo el sonido que sale del propio teléfono en modo comunicación. El audio de **otra app** (la llamada con Claude) a veces no lo quita. Pista: revisar en el Redmi la línea del log `micrófono …, eco disponible=… activo=…` con `adb logcat | grep -i "eco disponible"`. Si sale `activo=false`, depender de los puntos 2 y 4.
- No recomiendo capturar el audio de otras apps para restarlo: pide permiso de grabar pantalla cada vez y Android no deja capturar llamadas.
- Con audífonos el problema del altavoz desaparece, y eso puede ir en la guía de usuario.

## Orden sugerido para Claude Code

1. Punto 1 (burbuja). 2. Punto 2 (llamadas). 3. Punto 3 (señuelos, confianza, frase exacta). 4. Punto 4 (huella de voz). Cada uno con sus pruebas en verde en `build.yml` y probado en el Redmi antes de pasar al siguiente.

## Pruebas para hacer hoy en el Redmi

1. **¿Está encendido el portero?** Ajustes > Asistente de voz > Despertar con «Zafiro». Si estaba apagado, enciéndelo y repite el video: la burbuja no debería abrirse sola.
2. **Contar falsas y aciertos.** Con Distancia de escucha en «Cerca» y después de tocar «Calibrar», deja el teléfono en la mesa 2 minutos con un video de YouTube sonando, sin decir «Zafiro». Anota cuántas veces se abre la burbuja. Luego di «Zafiro» 5 veces a medio metro y anota cuántas acierta. Ese par de números ("3 falsas, 4 de 5") sirve para saber si cada cambio mejora.
