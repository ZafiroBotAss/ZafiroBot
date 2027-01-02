package com.dremarc.zafiro.voice.stopwatch

import java.text.Normalizer

enum class StopwatchCommand { START, PAUSE, RESUME, RESET, STOP, STATUS }

/**
 * Frases del cronómetro, ancladas a la frase entera. «cronómetro de 5 minutos» NO casa (es un
 * temporizador y lo sigue llevando el parser de temporizadores).
 */
object StopwatchPhrases {
    private val NOUN = "(?:el |un |mi )?cronometro"
    private val rules: List<Pair<Regex, StopwatchCommand>> = listOf(
        Regex("^(?:pon|ponme|poner|inicia|iniciar|empieza|empezar|arranca|arrancar|comienza|activa|lanza) $NOUN(?: en marcha)?$") to StopwatchCommand.START,
        Regex("^(?:pausa|pausar|pon en pausa|pon pausa a) $NOUN$") to StopwatchCommand.PAUSE,
        Regex("^(?:sigue|seguir|reanuda|reanudar|continua|continuar|retoma|retomar) (?:con )?$NOUN$") to StopwatchCommand.RESUME,
        Regex("^(?:reinicia|reiniciar|resetea|resetear|reinicializa|borra|pon a cero|pon en cero|vuelve a cero) $NOUN$") to StopwatchCommand.RESET,
        Regex("^(?:para|parar|deten|detener|termina|terminar|finaliza|finalizar|apaga|apagar|quita) $NOUN$") to StopwatchCommand.STOP,
        Regex("^(?:dime )?cuanto (?:tiempo )?(?:lleva|marca)(?: ya)?$") to StopwatchCommand.STATUS,
        Regex("^(?:dime )?(?:cuanto|que) (?:tiempo )?(?:lleva|marca|va) (?:el |mi )?cronometro(?: ya)?$") to StopwatchCommand.STATUS,
    )

    fun parse(text: String): StopwatchCommand? {
        val s = normalize(text)
        if (s.isEmpty()) return null
        return rules.firstOrNull { it.first.matches(s) }?.second
    }

    private fun normalize(text: String): String {
        var s = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        for (p in listOf("zafiro ", "oye ", "por favor ", "porfa ")) while (s.startsWith(p)) s = s.removePrefix(p).trim()
        for (q in listOf(" por favor", " porfa", " zafiro")) while (s.endsWith(q)) s = s.removeSuffix(q).trim()
        return s
    }
}
