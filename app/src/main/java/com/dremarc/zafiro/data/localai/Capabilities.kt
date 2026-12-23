package com.dremarc.zafiro.data.localai

import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.voice.fold

object Capabilities {
    private const val MAX_CHARS = 70
    private val question = Regex(
        """^\W*(?:(?:hola|oye|zafiro|z4firo|dime|y)\W+)*(?:que (?:cosas )?(?:mas )?(?:puedes|sabes) hacer|que puedes|""" +
            """(?:en|con) que (?:me )?(?:puedes )?ayuda(?:s|r|rme)?|como (?:me )?puedes ayudar(?:me)?|para que sirves|""" +
            """cuales son tus funciones|que funciones tienes|quien eres|que eres|what can you do|who are you)""" +
            """(?:\W+(?:tu|hoy|por mi|zafiro|z4firo|en mi telefono))*\W*$""",
    )

    private val order = Regex(
        """^\W*(?:(?:hola|oye|zafiro|z4firo|y)\W+)*(?:tu )?(?:me )?(?:puedes|sabes) (?:mandar|enviar|poner|abrir|llamar)\b.*""",
    )

    fun matches(text: String): Boolean = reply(text) != null

    fun reply(text: String): String? {
        if (text.length > MAX_CHARS) return null
        val folded = fold(text)
        if (question.matches(folded)) return answer()
        if (text.trimEnd().endsWith("?") && order.matches(folded)) {
            return tr("Sí. Pídemelo como orden, por ejemplo: «abre WhatsApp» o «manda un mensaje a mi mamá diciéndole que ya llego». Las alarmas, por voz.")
        }
        return null
    }

    private fun answer(): String = tr(
        "Soy Zafiro. Puedo responder preguntas, recordar lo que me digas y avisarte de eventos y pendientes. Por voz abro apps, llamo, pongo alarmas y música. Si lo activas, veo tu calendario y busco en internet.",
    )
}
