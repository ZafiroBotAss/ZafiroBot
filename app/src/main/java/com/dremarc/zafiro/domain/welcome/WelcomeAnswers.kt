package com.dremarc.zafiro.domain.welcome

import java.text.Normalizer

enum class AnswerAction { OPEN_RADAR, OPEN_VOICE, SHOW_GUIDE, NONE }

/** [label] y [FixedAnswer.text] son claves en español: el llamador aplica tr(). */
data class AnswerButton(val label: String, val action: AnswerAction)

data class FixedAnswer(val text: String, val button: AnswerButton?)

/**
 * Respuestas fijas de la app (chat y voz, con o sin IA), revisadas ANTES de elegir IA.
 * Solo casan con la frase completa normalizada: «ayúdame con mi tarea» va a la IA.
 * Con SHOW_GUIDE el llamador debe llamar a WelcomeProgress.restart().
 */
object WelcomeAnswers {
    private val capability = setOf("que puedes hacer", "para que sirves", "quien eres")
    private val help = setOf(
        "no se que hacer", "ayuda", "ayudame", "como te uso", "como funcionas", "como funciona",
        "por donde empiezo", "y despues",
    )
    private val guide = setOf("muestrame la guia", "los primeros pasos")

    private val fillerStart = Regex("^(?:(?:oye|hola|zafiro|hey|ok)\\s+)+")
    private val fillerEnd = Regex("(?:\\s+(?:zafiro|por favor|porfa))+$")

    /** Minúsculas, sin acentos ni signos, sin saludos al principio ni «por favor» al final. */
    fun normalize(text: String): String {
        val folded = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).filter { it.category != CharCategory.NON_SPACING_MARK }
        val words = folded.map { if (it.isLetterOrDigit()) it else ' ' }.joinToString("").trim().replace(Regex("\\s+"), " ")
        return words.replace(fillerStart, "").replace(fillerEnd, "").trim()
    }

    fun answer(text: String, state: WelcomeState): FixedAnswer? {
        val key = normalize(text)
        val next = WelcomeTexts.nextStep(state.next)
        return when (key) {
            in capability -> FixedAnswer(WelcomeTexts.ANSWER_CAPABILITY, next?.let(::button))
            in help -> if (next == null) FixedAnswer(WelcomeTexts.ALL_DONE, null) else FixedAnswer(next.text, button(next))
            in guide -> FixedAnswer(WelcomeTexts.ANSWER_GUIDE_BACK, AnswerButton(WelcomeTexts.BUTTON_SHOW_GUIDE, AnswerAction.SHOW_GUIDE))
            else -> null
        }
    }

    private fun button(next: NextStep): AnswerButton? {
        val label = next.buttonLabel ?: return null
        val action = when (next.action) {
            WelcomeAction.OPEN_RADAR -> AnswerAction.OPEN_RADAR
            WelcomeAction.OPEN_VOICE -> AnswerAction.OPEN_VOICE
            WelcomeAction.NONE -> return null
        }
        return AnswerButton(label, action)
    }
}
