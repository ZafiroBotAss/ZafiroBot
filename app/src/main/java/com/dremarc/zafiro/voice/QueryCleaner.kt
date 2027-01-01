package com.dremarc.zafiro.voice

enum class QueryKind { NONE, MUSIC, VIDEO }

data class CleanedQuery(val query: String, val app: String = "", val kind: QueryKind = QueryKind.NONE)

object QueryCleaner {
    private const val ARTICLES = "el|la|los|las|un|una|unos|unas|algo de|algo|the|a|an|some|le|les|une|des|o|os|um|uma|mi|mis|my"
    private const val MUSIC_NOUNS = "cancion|canciones|musica|tema|temas|cancao|cancoes|rola|rolas|song|songs|music|track|tracks|chanson|chansons|musique|artista|artist|artiste|album|disco"
    private const val VIDEO_NOUNS = "video|videos|clip|clips|videoclip|vid"
    private const val OTHER_NOUNS = "lugar|sitio|place|lieu|lugares"
    private const val PREPS = "de|del|of|by|from|por|sobre|about|da|do|du|para|for"
    private const val ORDER_VERBS =
        "busca(?:me)?|buscar|encuentra(?:me)?|pon(?:me)?|reproduce(?:me)?|toca|play|search(?: for)?|find|look up|joue|mets|cherche|recherche|pesquisa|procura|abre(?:me)?|open|escucha|coloca"
    private const val APPS = "spotify|youtube music|yt music|youtube|deezer|amazon music|apple music"

    private val LEADING_VERB = Regex("""^(?:$ORDER_VERBS)\s+""")
    private val LEADING_NOUNS = Regex(
        """^(?:(?:$ARTICLES)\s+)*(?:(?:$MUSIC_NOUNS|$VIDEO_NOUNS|$OTHER_NOUNS)\s+)+(?:(?:$PREPS)\s+)?""",
    )
    private val LEADING_PREP = Regex("""^(?:(?:$PREPS)\s+)(?=\S)""")
    private val TRAILING_APP = Regex("""\s+(?:en|on|in|con|with|no|sur|using|usando)\s+(?:la\s+app\s+(?:de\s+)?|the\s+)?($APPS)$""")
    private val MUSIC_FIRST = Regex("""\b(?:$MUSIC_NOUNS)\b""")
    private val VIDEO_FIRST = Regex("""\b(?:$VIDEO_NOUNS)\b""")
    private val EDGE = charArrayOf('.', ',', '!', '?', '¿', '¡', '"', '\'', '«', '»', ' ')

    fun clean(raw: String): CleanedQuery {
        var original = raw.trim().trim { it in EDGE }
        var folded = fold(original)
        fun drop(match: MatchResult?): Boolean {
            if (match == null) return false
            val from = match.range.last + 1
            original = original.substring(from)
            folded = folded.substring(from)
            return true
        }
        while (drop(LEADING_VERB.find(folded))) Unit
        var app = ""
        TRAILING_APP.find(folded)?.let {
            app = original.substring(it.groups[1]!!.range).trim()
            original = original.substring(0, it.range.first)
            folded = folded.substring(0, it.range.first)
        }
        var kind = QueryKind.NONE
        val nouns = LEADING_NOUNS.find(folded)
        if (nouns != null) {
            val head = folded.substring(0, nouns.range.last + 1)
            kind = when {
                VIDEO_FIRST.containsMatchIn(head) -> QueryKind.VIDEO
                MUSIC_FIRST.containsMatchIn(head) -> QueryKind.MUSIC
                else -> QueryKind.NONE
            }
            drop(nouns)
        }
        drop(LEADING_PREP.find(folded))
        return CleanedQuery(original.trim().trim { it in EDGE }, app, kind)
    }

    fun isPlausible(query: String, maxWords: Int = 8): Boolean {
        val q = query.trim()
        if (q.isEmpty()) return false
        if (q.split(Regex("""\s+""")).size > maxWords) return false
        return !LEADING_VERB.containsMatchIn(fold(q))
    }
}
