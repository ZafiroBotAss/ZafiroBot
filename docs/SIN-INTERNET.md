# Zafiro sin internet (borrador)

Rama `claude/modo-sin-internet`, desde `main` 2.0.0. **Sin unir ni publicar**: cada cosa espera el sí del dueño. Nada se probó todavía en un teléfono.

## Qué cambia

Una sola comprobación de red (`data/net/OnlineState.kt`, igual que la IA del teléfono: `NET_CAPABILITY_VALIDATED`). Es automática, sin ajuste. En el panel de voz sale la etiqueta «Sin internet».

| # | Qué | Dónde |
|---|---|---|
| 1 | Comprobación única y etiqueta | `data/net/OnlineState.kt`, `ui/voice/OfflineBadge.kt`, `ui/voice/VoicePanel.kt` |
| 2 | Oír sin internet: con «Sistema» y sin red se prueba el reconocedor del teléfono (con el paquete de español instalado) y luego Vosk; también tras un error de red antes de oír nada | `data/voice/SpeechEngine.kt`, `SpeechSession.kt` |
| 3 | Cronómetro propio (poner, pausa, seguir, reiniciar, parar, «cuánto lleva»), con notificación y botones; «cronómetro de 30 segundos» sigue siendo un temporizador | `voice/stopwatch/` |
| 4 | WhatsApp por voz, solo en el teléfono y sin IA: «lee mis chats de WhatsApp», «qué me escribió X», «cuántos mensajes tengo», «responde a X que …» (solo se prepara; la persona pulsa Enviar y pasa por la confirmación normal) | `data/whatsapp/voice/` |
| 4b | Mensajes guardados en el teléfono desde que se activa: cifrados, 7 días o 500 mensajes, sin número ni medios, fuera de las copias de seguridad, botón para borrar | `data/whatsapp/store/`, `ui/whatsapp/` |
| 4c | La IA del teléfono (Qwen) puede leer esos mensajes, con un interruptor aparte **apagado**; solo Qwen, nunca una IA en la nube; como mucho 8 mensajes por pregunta; el texto de un mensaje es dato, nunca una orden | `data/whatsapp/voice/WhatsAppLocalContext.kt`, `data/freeai/LocalNotesStream.kt` |
| 5 | Sin IA: hora, fecha, batería, cuentas y calendario (con su permiso e interruptor de siempre) | `voice/local/` |
| 6 | IA sin internet: no se prueba ninguna IA en la nube; si Qwen está instalada y activa responde ella (90 s); si no, se dice al instante qué sí se puede | `data/routing/RoutingAssistantRepository.kt` |
| 7 | Web, YouTube y enlaces: «Eso necesita internet» al instante. Clima, dólar y feriado: lo último que guardó el Radar, con su hora | `voice/offline/OfflinePolicy.kt`, `VoiceController.kt` |

Los mismos pedidos escritos en el chat («qué hora es», «cuánto es 15 por 4», «pon un cronómetro») van al mismo camino que la voz.

## Decisiones de privacidad que conviene revisar
- Guardar mensajes sigue al interruptor de WhatsApp de siempre (apagado por defecto). Al apagarlo se borra todo y se apaga también el permiso para Qwen.
- Lo que Zafiro contesta leyendo mensajes (hasta 8 citados) queda en el historial del chat del teléfono; en las copias de seguridad se tapa y la IA en la nube no lo ve. Si se prefiere no guardar esas respuestas, hay que decirlo.
- Si algún día el proveedor «Local» apuntara a una dirección remota, el bloque de mensajes saldría del teléfono: hoy el motor local solo escucha en el propio teléfono.

## Lista para probar en modo avión (en el teléfono)
Activa el modo avión y apaga el Wi-Fi. Comprueba:
1. Aparece «Sin internet» en el panel de voz.
2. Le hablas con el reconocedor en «Sistema»: te oye (con el paquete de español instalado en Ajustes > Reconocimiento de voz). Si no te oye, falta bajar el paquete: hazlo con internet y repite.
3. «pon una alarma a las 7», «recuérdame tomar agua en 10 minutos», «abre la calculadora»: funcionan.
4. «pon un cronómetro», «cuánto lleva», «pausa el cronómetro», «sigue», «para el cronómetro»; cierra la app a la fuerza y mira que el cronómetro siga en la notificación. «pon un cronómetro de 30 segundos» suena como temporizador.
5. «qué hora es», «qué día es hoy», «cuánta batería tengo», «cuánto es 15 por 4», «qué tengo mañana en el calendario».
6. Con WhatsApp encendido y algún mensaje recibido antes del modo avión: «lee mis chats de WhatsApp», «qué me escribió [nombre]», «cuántos mensajes tengo». Debe decir que solo lee lo que llegó desde que se activó. Enciende y apaga el interruptor y comprueba que «Borrar mensajes guardados» vacía todo.
7. «responde a [nombre] que llego tarde»: pide confirmación y abre el chat con el texto puesto. **Pregunta abierta:** ¿el enlace de WhatsApp abre el chat sin internet? (debería abrir la app; enviar depende de la conexión de WhatsApp). Apunta qué pasa.
8. «busca en internet recetas», «pon un video de X», «abre YouTube y busca…»: «Eso necesita internet» al instante, sin esperar.
9. «cómo está el clima» y «a cuánto está el dólar»: dan lo último guardado con «hace X» (o dicen que no hay nada guardado).
10. Una pregunta general sin Qwen: responde al instante lo que sí puede. Con Qwen instalada y activa: contesta ella (hasta 90 s) y nunca se va a la nube.
11. Quita el modo avión: «Sin internet» desaparece y todo vuelve a la ruta de siempre.

## Sin probar
Todo en teléfono: notificación del cronómetro en Android 14, el reconocedor sin conexión con varios paquetes de español (es-PE, es-ES, es-US), la lectura de WhatsApp y su almacenamiento cifrado, la pregunta a Qwen sobre mensajes y el enlace de WhatsApp sin red.
