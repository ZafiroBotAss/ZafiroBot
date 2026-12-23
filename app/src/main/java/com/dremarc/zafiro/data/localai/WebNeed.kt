package com.dremarc.zafiro.data.localai

import com.dremarc.zafiro.memory.PrivacyFilter
import com.dremarc.zafiro.voice.fold

interface WebEscalation {
    fun wanted(userText: String): Boolean
    fun online(): Boolean
}

object WebNeed {
    private val personal = Regex("""\b(?:mi|mis|me|yo|tengo|tenemos|nuestr\w*|recuerda|recuerdame|my|i)\b""")
    private val hard = Regex(
        """\b(?:busca\w*|internet|noticias?|precio|cuanto (?:cuesta|vale)|cotizacion|dolar|clima|pronostico|""" +
            """quien(?:es)? (?:es|fue|son|fueron|gano|invento|descubrio|escribio)|que paso|cuando (?:fue|es|sale|salio|nacio|murio|empezo|termino)|""" +
            """donde (?:queda|esta|nacio)|resultado del?|ultim[oa]s?|actual(?:es|mente)?|este ano|202[5-9]|""" +
            """explica\w*|como (?:se hace|se prepara|funciona|puedo|hago|tomo|preparo|instalo|configuro)|por que|compara\w*|diferencia entre|historia de|""" +
            """recomienda\w*|receta|search|news|price|who (?:is|was|won)|explain|how (?:do|does|to)|why)\b""",
    )

    fun matches(text: String): Boolean {
        if (PrivacyFilter.containsSecret(text)) return false
        val folded = fold(text)
        return hard.containsMatchIn(folded) && !personal.containsMatchIn(folded)
    }
}
