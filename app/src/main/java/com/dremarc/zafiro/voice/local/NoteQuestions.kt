package com.dremarc.zafiro.voice.local

import java.text.Normalizer
import java.util.Locale

/** Órdenes sobre las notas de la bóveda que se cumplen en el teléfono, sin IA. */
sealed interface NoteQuestion {
    data object ListRecent : NoteQuestion
    data class Open(val name: String) : NoteQuestion
    data class Search(val query: String) : NoteQuestion
    data class Related(val name: String) : NoteQuestion
    data class Create(val title: String, val body: String) : NoteQuestion
    data class Append(val name: String, val text: String) : NoteQuestion
}

/**
 * Frases enteras sobre notas. Exige la palabra «nota(s)» en cada patrón: «abre Notas» (la app),
 * «recuérdame…» (recordatorios) y «recuerda que…» (memoria) no entran aquí.
 */
object NoteQuestions {
    private const val MAX_CHARS = 1500
    private const val MAX_NAME = 80

    private val PREFIX = Regex(
        """^(?:(?:zafiro|oye|oiga|hey|hola|por favor|porfa|ok|vale|a ver|puedes|podrias|quiero que|necesito que)[ ,]+)+""",
    )
    private const val END = """(?: por favor| porfa| gracias)?"""

    private val LIST = Regex(
        """^(?:(?:lista(?:me)?|dame|muestra(?:me)?|ensename|dime|cuales son|cuales) (?:mis|las|todas mis) (?:ultimas |recientes )?notas(?: recientes)?|""" +
            """que notas tengo(?: guardadas)?|mis (?:ultimas|recientes) notas|ultimas notas)$END$""",
    )
    private val OPEN = Regex(
        """^(?:abre|abrir|lee|leeme|leer|muestrame|muestra|ensename|dime) (?:la |mi )?nota (?:de |sobre |llamada |titulada )?(.+?)$END$""",
    )
    private val SEARCH_A = Regex("""^(?:busca|buscame|buscar|encuentra) en mis notas (?:sobre |acerca de |de )?(.+?)$END$""")
    private val SEARCH_B = Regex("""^(?:busca|buscame|buscar|encuentra) (.+?) en mis notas$END$""")
    private val RELATED = Regex(
        """^que notas (?:se )?(?:relacionan|estan relacionadas|conectan|enlazan) con (?:la nota |mi nota )?(.+?)$END$""",
    )
    private val CREATE = Regex(
        """^(?:crea|crear|creame|haz|hazme|escribe|guarda|anota) (?:en )?una nota (?:llamada |titulada |de |sobre )?(.+?)""" +
            """(?: que diga| que dice| diciendo|[ ]*:)[ ]*:?[ ]*(.+)$""",
    )
    private val APPEND = Regex(
        """^(?:agrega|agregale|agregar|anade|anadele|anadir|apunta|escribe) (?:a|en) (?:la|mi) nota (?:de |llamada |titulada )?(.+?)""" +
            """(?: que diga| que dice|[ ]*:)[ ]*:?[ ]*(.+)$""",
    )

    fun parse(text: String): NoteQuestion? {
        var original = text.trim().trim { it in ".,!?¿¡ \n\t" }
        if (original.isEmpty() || original.length > MAX_CHARS) return null
        var folded = fold(original)
        PREFIX.find(folded)?.let {
            val n = it.range.last + 1
            original = original.substring(n); folded = folded.substring(n)
        }
        folded = folded.trimEnd(); original = original.substring(0, folded.length)
        if (folded.isEmpty() || !folded.contains("nota")) return null
        val s = folded
        fun group(m: MatchResult, i: Int): String =
            original.substring(m.groups[i]!!.range).trim().trim { it in ".,!?¿¡\"'«» :" }

        if (LIST.matches(s)) return NoteQuestion.ListRecent
        CREATE.matchEntire(s)?.let { m ->
            val title = group(m, 1); val body = group(m, 2)
            return if (validTitle(title) && body.isNotEmpty()) NoteQuestion.Create(title, body) else null
        }
        APPEND.matchEntire(s)?.let { m ->
            val name = group(m, 1); val body = group(m, 2)
            return if (validTitle(name) && body.isNotEmpty()) NoteQuestion.Append(name, body) else null
        }
        RELATED.matchEntire(s)?.let { m -> return name(group(m, 1))?.let { NoteQuestion.Related(it) } }
        (SEARCH_A.matchEntire(s) ?: SEARCH_B.matchEntire(s))?.let { m ->
            return name(group(m, 1))?.let { NoteQuestion.Search(it) }
        }
        OPEN.matchEntire(s)?.let { m -> return name(group(m, 1))?.let { NoteQuestion.Open(it) } }
        return null
    }

    private fun validTitle(t: String) = t.isNotEmpty() && t.length <= MAX_NAME
    private fun name(t: String): String? = t.takeIf { validTitle(it) }

    /** Minúsculas y sin acentos, carácter a carácter: conserva la longitud para cortar el texto original. */
    internal fun fold(text: String): String {
        val out = StringBuilder(text.length)
        for (c in text) {
            val base = Normalizer.normalize(c.toString(), Normalizer.Form.NFD).first()
            val low = base.lowercase(Locale.ROOT).first()
            out.append(if (c == 'ñ' || c == 'Ñ') 'n' else low)
        }
        return out.toString()
    }
}
