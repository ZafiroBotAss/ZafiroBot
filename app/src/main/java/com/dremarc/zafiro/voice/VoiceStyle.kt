package com.dremarc.zafiro.voice

import android.content.Context
import com.dremarc.zafiro.i18n.tr

/** Cómo suena lo que Zafiro dice: solo cambia la redacción, nunca las acciones ni la seguridad. */
enum class VoiceStyle { FRIENDLY, NEUTRAL, BRIEF }

/** Personalidad de la voz: instrucción para la IA y retoque de las respuestas locales. */
object VoicePersona {
    const val MAX_NAME = 40

    /** Instrucción corta que se añade al prompt del intérprete de voz. */
    fun prompt(style: VoiceStyle, userName: String? = null): String {
        val base = when (style) {
            VoiceStyle.FRIENDLY -> FRIENDLY
            VoiceStyle.NEUTRAL -> NEUTRAL
            VoiceStyle.BRIEF -> BRIEF
        }
        val name = safeName(userName)
        val who = when {
            name == null -> "You do not know the user's name: never guess it or call them by any name."
            style == VoiceStyle.FRIENDLY -> "The user's name is $name. Use it rarely, at most once in a reply, only when it feels natural."
            else -> "The user's name is $name. Do not use it unless they ask."
        }
        return "$base\n$who\n$KEEP"
    }

    /**
     * Retoca un resultado local antes de decirlo. [executed]: una acción del teléfono que sí se hizo
     * (no una respuesta de la IA ni un «cancelado»). [question]: la orden solo consulta algo (qué suena,
     * apps, notificaciones, pendientes), así que no lleva «¡Listo!».
     */
    fun shape(style: VoiceStyle, message: String, ok: Boolean, executed: Boolean, question: Boolean = false): String {
        val text = message.trim()
        if (text.isEmpty() || style == VoiceStyle.NEUTRAL) return text
        if (style == VoiceStyle.BRIEF) return if (ok && executed) firstSentence(text) else text
        return when {
            text.endsWith("?") || startsWithReaction(text) -> text
            !ok -> tr("Uy,") + " " + lowerFirst(text)
            executed && !question -> tr("¡Listo!") + " " + text
            else -> text
        }
    }

    /** Nombre dicho por el propio usuario («me llamo Ana») en sus recuerdos; null si no hay uno claro. */
    fun userName(memories: List<String>): String? {
        val found = memories.asSequence().mapNotNull { NAME.find(it)?.groupValues?.get(1) }
            .map { it.trim() }.filter { it.lowercase() !in NOT_NAMES }.firstOrNull() ?: return null
        return safeName(found.lowercase().replaceFirstChar(Char::uppercase))
    }

    /** Solo letras y espacios: lo que viene de la memoria nunca puede colar instrucciones. */
    internal fun safeName(name: String?): String? {
        val clean = name?.trim()?.replace(SPACES, " ") ?: return null
        return clean.takeIf { it.isNotEmpty() && it.length <= MAX_NAME && SAFE_NAME.matches(it) }
    }

    /** Órdenes que solo consultan: su respuesta es la información, no un «hecho». */
    fun isQuestion(command: VoiceCommand?): Boolean = when (command) {
        VoiceCommand.ListApps, VoiceCommand.ReadNotifications, VoiceCommand.ListReminders -> true
        is VoiceCommand.MediaControl -> command.action == MediaAction.WHAT_PLAYING
        else -> false
    }

    /**
     * Lo que se dice en voz alta de un resultado ya retocado: con los estilos cercano y breve y una orden
     * bien hecha, solo «Listo» y su detalle; si no, el texto completo. Pantalla, historial y memoria no cambian.
     */
    fun spoken(style: VoiceStyle, result: ActionResult?, ok: Boolean, shaped: String): String =
        if (ok && style != VoiceStyle.NEUTRAL) result?.brief() ?: shaped else shaped

    internal fun firstSentence(text: String): String {
        val end = SENTENCE_END.find(text) ?: return text
        return text.substring(0, end.range.first + 1)
    }

    private fun startsWithReaction(text: String): Boolean {
        val first = text.first()
        if (first == '¡' || first == '¿') return true
        val reactions = listOf(tr("Listo"), tr("Uy"), tr("Vale"))
        return reactions.any { text.startsWith(it, ignoreCase = true) }
    }

    private fun lowerFirst(text: String): String {
        if (text.length < 2 || text[1].isUpperCase() || text.startsWith("I ")) return text
        return text.replaceFirstChar(Char::lowercase)
    }

    private val SPACES = Regex("\\s+")
    private val SENTENCE_END = Regex("""[.!?](?=\s+\S)""")
    private val SAFE_NAME = Regex("""[\p{L}][\p{L}' -]*""")
    private val NAME = Regex(
        """(?i)\b(?:me llamo|mi nombre es|ll[aá]mame|my name is|call me|je m'appelle|meu nome [eé]|me chamo)\s+(\p{L}{2,})""",
    )
    private val NOT_NAMES = setOf("a", "el", "la", "como", "así", "asi", "un", "una")

    private val FRIENDLY = """
        Personality for the reply text: warm, friendly and natural, like a kind helper from Peru speaking neutral Latin American Spanish (use the user's language if it is not Spanish).
        Short, simple sentences with a bit of feeling. React to the situation in a light way ("¡Listo!", "Uy, eso no lo encontré", "¡Qué bueno!") and match the user's mood without overacting.
        Never flatter or praise the user, never be sarcastic, never invent facts: if you do not know, say so plainly.
        Spoken replies stay brief: one sentence, two at most, unless the user asks for an explanation.
    """.trimIndent()

    private val NEUTRAL = """
        Personality for the reply text: neutral and polite, plain sentences, no exclamations or jokes. Never invent facts. Keep spoken replies brief.
    """.trimIndent()

    private val BRIEF = """
        Personality for the reply text: as short as possible, one short sentence when you can, no greetings or filler. Never invent facts.
    """.trimIndent()

    private const val KEEP = "The personality only changes the wording inside reply text: the JSON format, the actions and every confirmation stay exactly the same."
}

/** Guarda el estilo elegido. Es un ajuste del teléfono, no viaja en copias. */
class VoiceStyleStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var style: VoiceStyle
        get() = prefs.getString(KEY, null)?.let { name -> VoiceStyle.entries.firstOrNull { it.name == name } } ?: VoiceStyle.FRIENDLY
        set(value) {
            prefs.edit().putString(KEY, value.name).apply()
        }

    private companion object {
        const val PREFS = "zafiro_voice_style"
        const val KEY = "style"
    }
}
