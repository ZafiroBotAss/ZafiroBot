package com.dremarc.zafiro.voice

import java.text.Normalizer

/** Quita acentos y pasa a minúsculas sin cambiar la longitud, para casar sobre el texto original. */
internal fun fold(text: String): String = buildString(text.length) {
    for (c in text) append(Normalizer.normalize(c.toString(), Normalizer.Form.NFD)[0].lowercaseChar())
}

/**
 * Intérprete local y rápido de frases habituales en español, inglés, portugués y francés.
 * Devuelve null si no reconoce la frase; entonces se pregunta a la IA.
 */
object CommandParser {
    private val WAKE = Regex("""^(?:(?:oye|hey|ok|okay|hola|ei|eh|salut|ola)\s+)?(?:zafiro|z4firo|safiro|zafira)\b[\s,:.]*""")
    private val POLITE_START = Regex(
        """^(?:(?:por favor|please|s'il te plait|s'il vous plait|por gentileza)[\s,]+)?""" +
            """(?:(?:me\s+)?(?:puedes|podrias|podria|puede|podes|quieres|quisieras|me gustaria que|quiero que|necesito que|can you|could you|would you|will you|""" +
            """i want you to|i need you to|i would like you to|peux-tu|peux tu|pourrais-tu|pourrais tu|voudrais-tu|tu peux|voce pode|voce poderia|pode|poderia)[\s,]+""" +
            """(?:(?:por favor|please|s'il te plait|por gentileza)[\s,]+)?)?""",
    )
    private val POLITE_END = Regex("""[\s,]+(?:por favor|please|s'il te plait|s'il vous plait|por gentileza)$""")

    private const val SEP_WORDS =
        "que dice|que diga|que le diga|que le digas|diciendo|diciendole|saying|that says|that|says|dizendo|que diz|disant|qui dit|que"
    private const val SEP = """(?:\s*[:,]\s*|\s+(?:$SEP_WORDS)\s+)"""
    private const val SEND_VERB =
        "manda(?:le|me)?|envia(?:le|me)?|escribe(?:le)?|dile|send|text|write|message|tell|whatsapp|wasap|envoie|ecris|envie|mande|escreva|diz|diga"
    private const val MSG_WORD = "mensaje|mensajito|mensagem|message|whatsapp|wasap|sms|texto|text|msg"
    private const val TO = "a|al|to|para|pour|au|a la"

    private val MESSAGE_BODY = Regex(
        """^(?:$SEND_VERB)\s+(?:(?:un|una|uma|um|a|an|the|le)\s+)?(?:(?:$MSG_WORD)(?:\s+de\s+texto)?\s+){0,2}""" +
            """(?:(?:por|via|de|by|on|par|pelo|no|en|sur)\s+(?:whatsapp|wasap|sms|texto)\s+)?""" +
            """(?:(?:$TO)\s+)?(.+?)$SEP(.+)$""",
    )
    private val MESSAGE_NO_BODY = Regex(
        """^(?:$SEND_VERB)\s+(?:(?:un|una|uma|um|a|an|the|le)\s+)?(?:$MSG_WORD)(?:\s+de\s+texto)?""" +
            """(?:\s+(?:por|via|by|on|par)\s+(?:whatsapp|sms))?\s+(?:$TO)\s+(.+)$""",
    )
    private val NOT_A_CONTACT = Regex(
        """^(?:me|us|nos)\b|\b(?:poema|poem|poeme|cuento|historia|story|histoire|chiste|joke|blague|piada|cancion|song|""" +
            """chanson|codigo|code|resumen|summary|ensayo|essay|receta|recipe)\b""",
    )
    // "escribe una función que…": tras un verbo de redactar, un artículo indefinido pide un texto, no un contacto.
    private val COMPOSE_REQUEST = Regex(
        """^(?:(?:escribe|ecris|escreva)\s+(?:un|una|um|uma|une)|write\s+(?:a|an))\s+(?!(?:$MSG_WORD)\b)""",
    )
    private val SMS_HINT = Regex("""\b(?:sms|texto|textos|text)\b""")

    private val CALL = Regex(
        """^(?:llama(?:r|le|me)?|llamale|marca(?:r)?|telefonea(?:r)?|make a call to|place a call to|haz una llamada a|hacer una llamada a|""" +
            """call|phone|dial|ring|ligar|liga|ligue|telefona|telefone|appelle(?:r)?|telephone)\s+(?:(?:$TO)\s+)?(.+)$""",
    )

    private val LIST_APPS = Regex(
        """(?:que (?:apps|aplicaciones) tengo|(?:lista|enumera|dime)(?:me)? (?:mis |las |todas las )?(?:apps|aplicaciones)|""" +
            """list (?:all |my |the )?(?:installed )?apps|what apps do i have|show (?:me )?(?:my )?apps|""" +
            """quais (?:apps|aplicativos)|liste(?:r)? (?:mes )?applications|quelles applications)""",
    )
    private val READ_NOTIFICATIONS = Regex(
        """(?:(?:lee|leeme|lea|dime)(?:me)? (?:mis |las )?notificaciones|que notificaciones|read (?:me )?(?:my )?notifications|""" +
            """what(?:'s| are| is)? (?:my )?notifications|leia (?:minhas )?notificacoes|lis (?:mes )?notifications|quelles notifications)""",
    )

    private val ADD_REMINDER = Regex(
        """^(?:recuerdame|recuerda me|recordame|acuerdame|(?:pon(?:me)?|crea(?:me)?|crear|anade|agrega|programa)\s+(?:un\s+)?recordatorio)\b""" +
            """(?:\s+(?:de|para|que)\b)?\s*[:,]?\s*(.+)$""",
    )
    private val ADD_TASK = Regex(
        """^(?:anota(?:me)?|apunta(?:me)?|anade(?:me)?|agrega(?:me)?|guarda|pon(?:me)?|crea(?:me)?)\s+(?:(?:un|una|como|en mis)\s+)?""" +
            """(?:pendientes|pendiente|tarea)\b(?:\s+(?:de|que)\b)?\s*[:,]?\s*(.+)$""",
    )
    private val ADD_TO_LIST = Regex(
        """^(?:anota(?:me)?|apunta(?:me)?|anade(?:me)?|agrega(?:me)?)\s+(.+?)\s+(?:a|en)\s+(?:mis|la lista de)\s+(?:pendientes|tareas)$""",
    )
    private val LIST_REMINDERS = Regex(
        """^(?:que|cuales)\s+(?:tengo|hay|me quedan?|son mis)\s+(?:de\s+)?(?:pendientes?|por hacer|tareas)(?:\s+(?:hoy|para hoy))?$|""" +
            """^(?:lee|leeme|dime|muestra(?:me)?|lista(?:me)?|enumera(?:me)?)\s+(?:mis|los|las)?\s*(?:pendientes|tareas|recordatorios)$|""" +
            """^(?:mis pendientes|tengo (?:algo )?pendiente|que tengo pendiente|tengo pendientes)$|""" +
            """^(?:que|cuales)\s+(?:pendientes|tareas|recordatorios)\s+(?:tengo|hay|me quedan?)(?:\s+(?:hoy|para hoy))?$|""" +
            """^(?:what (?:pending tasks|tasks|reminders|to-?dos) do i have|(?:que|quais) (?:pendencias|tarefas|lembretes) (?:eu )?tenho|""" +
            """quelles (?:sont mes )?taches(?: ai-je)?)(?: today| hoje)?$""",
    )

    private val TIMER_WORD = Regex("""\b(?:temporizador|timer|minuteur|minuterie|cronometro|cuenta atras|contador)\b""")
    private val ALARM_WORD = Regex("""\b(?:alarma|alarm|alarme|reveil|despiert\w*|wake me)\b""")
    private val RELATIVE = Regex("""\b(?:en|in|dentro de|within|dans|daqui a)\s+\d""")
    private val DURATION = Regex("""(\d+)\s*(horas?|hours?|hrs?|heures?|h|minutos?|minutes?|mins?|m|segundos?|seconds?|secs?|secondes?|s)\b""")
    private val CLOCK = Regex("""(\d{1,2})(?:\s*[:h.]\s*(\d{2}))?(?:\s*(am|pm|a\.m\.|p\.m\.))?""")
    private val EVENING = Regex("""\b(?:de la tarde|de la noche|in the evening|in the afternoon|at night|da tarde|da noite|du soir|de l'apres-midi|pm|p\.m\.)(?!\w)""")
    private val MORNING = Regex("""\b(?:de la manana|in the morning|da manana|du matin|am|a\.m\.)(?!\w)""")

    private val NAVIGATE = Regex(
        """^(?:navega(?:r)?(?: hasta| a| hacia)?|llevame(?: a| hasta)?|ir a|vamos a|como llego a|como ir a|ruta a|ruta hacia|""" +
            """dame indicaciones (?:a|para llegar a)|indicaciones para llegar a|navigate to|navigate|take me to|directions to|""" +
            """how do i get to|get directions to|drive to|navigue(?: vers| jusqu'a| a)?|emmene[- ]moi (?:a|au|vers)|""" +
            """itineraire (?:vers|pour|a)|leve[- ]me (?:para|a)|me leve (?:para|a)|navegar para|rota para|como chegar (?:a|em|ao))\s*(.+)$""",
    )

    private val OPEN = Regex(
        """^(?:abre(?:me)?|abrir|open|launch|start|run|lanza(?:r)?|inicia(?:r)?|ejecuta(?:r)?|ouvre|ouvrir|lance(?:r)?|demarre|abra|abras|abres|inicie|inicies|executa|execute)\s+""" +
            """(?:(?:la|el|mi|my|the|a|o|le|l'|aplicacion|app|aplicativo|application|de|del)\s+)*(.+)$""",
    )

    private const val WEB_VERBS =
        """abre(?:me)?|abrir|open|launch|ouvre|ouvrir|abra|lanza(?:r)?|entra(?:r)?(?: a| en)?|ve a|visita(?:r)?|visit|go to|goto|accede a|acceder a|""" +
            """va sur|vai para|acesse|visite|navega(?:r)?(?: a| hacia)?|navigate to|ir a"""
    private const val ARTICLES = "el|la|los|las|mi|my|the|a|o|le|l'|um|un|una"
    private const val IN_WORDS = "en|in|on|dans|no|na|sur|con|with|using|usando|dentro de"
    private val BROWSER_NAMES = BrowserMatch.NAMES.joinToString("|") { Regex.escape(it) }
    private val WEB_PREFIX = Regex("""^(?:$WEB_VERBS)\s+""")
    private val WEB_FILLER = Regex(
        """^(?:(?:$ARTICLES|pagina|pagina web|web|sitio|sitio web|site|website|page|de|del|of|da|do|du|app|aplicacion)\s+)+""",
    )
    private val BROWSER_NAMED = Regex(
        """\s+(?:$IN_WORDS)\s+(?:(?:$ARTICLES)\s+)*(?:(?:navegador|browser|navigateur|navegador web|web browser)\s+(?:de|of|do|du|web)?\s*)?($BROWSER_NAMES)(?:\s+(?:browser|navigateur|navegador))?$""",
    )
    private val BROWSER_GENERIC = Regex(
        """\s+(?:$IN_WORDS)\s+(?:(?:$ARTICLES)\s+)*(?:navegador|browser|navigateur)(?: web)?$""",
    )

    private val VIDEO_WORD = Regex("""\b(?:videos?|clips?)\b""")
    private val LATEST_VIDEO = Regex(
        """^(?:abre(?:me)?|abrir|pon(?:me)?|reproduce(?:me)?|muestra(?:me)?|ensename|play|open|show(?: me)?|watch|joue|ouvre|mets|passe|abra|toque|coloca)\s+""" +
            """(?:(?:el|la|un|una|the|le|l'|o|a)\s+)?(?:(?:ultimo|ultima|mas reciente|mas nuevo|nuevo|latest|newest|last|most recent|dernier|derniere|recente|ultimo)\s+)""" +
            """(?:video|clip)(?:\s+(?:mas reciente|recente|recent))?\s+(?:de|del|of|from|by|da|do|sur)\s+(?:(?:el|la|the|le|o|canal|channel|chaine)\s+)*(.+)$""",
    )
    private val LATEST_VIDEO_TAIL = Regex(
        """^(?:abre(?:me)?|abrir|pon(?:me)?|reproduce(?:me)?|muestra(?:me)?|play|open|show(?: me)?|watch|joue|ouvre|mets|abra|toque)\s+""" +
            """(?:(?:el|la|un|una|the|le|o|a)\s+)?(?:video|clip)\s+(?:mas reciente|mas nuevo|nuevo|latest|newest|most recent|recent|recente|dernier)\s+""" +
            """(?:de|del|of|from|by|da|do|sur)\s+(?:(?:el|la|the|le|o|canal|channel|chaine)\s+)*(.+)$""",
    )
    private val PLAY_BARE = Regex("""^(?:pon|ponme|play|toca|joue|mets|reproduce|poe)\s+(?:algo de |some |de la )?(?:musica|music|musique)$""")
    private val PLAY = Regex(
        """^(?:pon(?:me)?|reproduce(?:me)?|play|toca|toque|joue|mets|met|poe|coloca|escucha)\s+""" +
            """(?:(?:algo de|musica de|musica|la cancion|cancion|la musica|some|the song|song|music by|music|de la musique de|la chanson|de la musique|musique|a|de|del|by|un poco de)\s+)*(.+)$""",
    )

    private val SEARCH = Regex(
        """^(?:busca(?:me)?|buscar|search|googlea|google|pesquisa(?:r)?|procura(?:r)?|cherche|recherche|look up)\s+""" +
            """(?:(?:en|on|no|sur|in)\s+(?:google|internet|la web|the web|web|el internet|bing)\s+)?""" +
            """(?:(?:sobre|acerca de|about|for|por|pour|de)\s+)?(.+)$""",
    )

    private val YES = setOf(
        "si", "yes", "yeah", "yep", "ok", "okay", "vale", "dale", "claro", "confirmo", "confirma", "confirmado",
        "adelante", "hazlo", "sim", "oui", "go", "afirmativo", "correcto", "envialo", "mandalo", "sure",
    )
    private val NO = setOf(
        "no", "nope", "cancela", "cancelar", "cancel", "para", "detente", "stop", "nao", "non", "anula", "olvidalo",
        "negativo", "never", "nunca", "annule", "pare",
    )

    /** true = sí, false = no, null = no se entiende. Un "no" gana a cualquier "sí"; frases largas no cuentan. */
    fun affirmation(utterance: String): Boolean? {
        val words = fold(utterance).split(Regex("""[^a-z0-9']+""")).filter { it.isNotEmpty() }
        if (words.isEmpty() || words.size > 4) return null
        if (words.any { it in NO }) return false
        if (words.any { it in YES }) return true
        return null
    }

    fun parse(text: String): VoiceCommand? {
        var original = text.trim().trim { it in ".,!?¿¡ " }
        var folded = fold(original)
        fun cut(match: MatchResult) {
            val from = match.range.last + 1
            original = original.substring(from)
            folded = folded.substring(from)
        }
        WAKE.find(folded)?.let(::cut)
        POLITE_START.find(folded)?.let(::cut)
        POLITE_END.find(folded)?.let { original = original.substring(0, it.range.first); folded = folded.substring(0, it.range.first) }
        if (folded.isBlank()) return null

        fun MatchResult.group(i: Int): String = original.substring(groups[i]!!.range).trim().trim { it in ".,!?¿¡\"'«» " }

        if (LIST_APPS.containsMatchIn(folded)) return VoiceCommand.ListApps
        if (READ_NOTIFICATIONS.containsMatchIn(folded)) return VoiceCommand.ReadNotifications

        if (LIST_REMINDERS.containsMatchIn(folded)) return VoiceCommand.ListReminders
        (ADD_REMINDER.find(folded) ?: ADD_TASK.find(folded) ?: ADD_TO_LIST.find(folded))?.let { m ->
            val body = m.group(1)
            if (body.isNotEmpty()) return VoiceCommand.AddReminder(body)
        }

        if (TIMER_WORD.containsMatchIn(folded)) return timer(folded)
        if (ALARM_WORD.containsMatchIn(folded)) {
            return if (RELATIVE.containsMatchIn(folded) && durationSeconds(folded) > 0) timer(folded) else alarm(folded)
        }

        MESSAGE_BODY.find(folded)?.takeUnless { COMPOSE_REQUEST.containsMatchIn(folded) }?.let { m ->
            val contact = m.group(1)
            val body = m.group(2)
            // "escribe un poema que…" o "tell me a fact that…" piden algo a la IA, no envían un mensaje.
            if (contact.isNotEmpty() && body.isNotEmpty() && !NOT_A_CONTACT.containsMatchIn(contact)) {
                return VoiceCommand.SendMessage(channelOf(folded, m.groups[1]!!.range.first), contact, body)
            }
        }
        MESSAGE_NO_BODY.find(folded)?.let { m ->
            return VoiceCommand.SendMessage(channelOf(folded, m.groups[1]!!.range.first), m.group(1), "")
        }

        openUrl(folded, original)?.let { return it }

        CALL.find(folded)?.let { return VoiceCommand.Call(it.group(1)) }
        NAVIGATE.find(folded)?.let { return VoiceCommand.Navigate(it.group(1)) }
        (LATEST_VIDEO.find(folded) ?: LATEST_VIDEO_TAIL.find(folded))?.let { m ->
            val channel = m.group(1)
            if (channel.isNotEmpty()) return VoiceCommand.PlayVideo(channel)
        }
        if (VIDEO_WORD.containsMatchIn(folded) && (OPEN.containsMatchIn(folded) || PLAY.containsMatchIn(folded))) return null
        OPEN.find(folded)?.let { return VoiceCommand.OpenApp(it.group(1)) }

        if (PLAY_BARE.matches(folded)) return VoiceCommand.PlayMusic("")
        PLAY.find(folded)?.let { m ->
            val cleaned = QueryCleaner.clean(m.group(1))
            if (cleaned.query.isEmpty()) return VoiceCommand.PlayMusic("", cleaned.app)
            return VoiceCommand.PlayMusic(cleaned.query, cleaned.app)
        }
        SEARCH.find(folded)?.let { return searchCommand(it.group(1)) }
        return null
    }

    private fun searchCommand(rawQuery: String): VoiceCommand? {
        val cleaned = QueryCleaner.clean(rawQuery)
        if (cleaned.query.isEmpty()) return null
        val app = fold(cleaned.app)
        return when {
            cleaned.kind == QueryKind.VIDEO || app == "youtube" -> VoiceCommand.PlayVideo("", cleaned.query, false)
            cleaned.kind == QueryKind.MUSIC || app.isNotEmpty() -> VoiceCommand.PlayMusic(cleaned.query, cleaned.app)
            else -> VoiceCommand.WebSearch(cleaned.query)
        }
    }

    private fun openUrl(folded: String, original: String): VoiceCommand? {
        val prefix = WEB_PREFIX.find(folded) ?: return null
        val start = prefix.range.last + 1
        val rest = folded.substring(start)
        val named = BROWSER_NAMED.find(rest)
        val generic = if (named == null) BROWSER_GENERIC.find(rest) else null
        val tail = named ?: generic
        val headEnd = tail?.range?.first ?: rest.length
        val skip = WEB_FILLER.find(rest.substring(0, headEnd))?.range?.last?.plus(1) ?: 0
        val site = original.substring(start + skip, start + headEnd).trim().trim { it in ".,!?¿¡\"'«» " }
        if (site.isEmpty() || VIDEO_WORD.containsMatchIn(fold(site))) return null
        if (tail == null) {
            return if (WebLinks.looksLikeDomain(site)) VoiceCommand.OpenUrl(site) else null
        }
        val browser = named?.groupValues?.get(1)
        return VoiceCommand.OpenUrl(site, browser)
    }

    private fun channelOf(folded: String, contactStart: Int): MessageChannel =
        if (SMS_HINT.containsMatchIn(folded.substring(0, contactStart))) MessageChannel.SMS else MessageChannel.WHATSAPP

    private fun durationSeconds(folded: String): Int {
        var total = 0
        if (Regex("""\b(?:media hora|half an hour|meia hora|demi-heure|une demi heure)\b""").containsMatchIn(folded)) total += 1800
        for (m in DURATION.findAll(folded)) {
            val n = m.groupValues[1].toIntOrNull() ?: continue
            total += when {
                m.groupValues[2].startsWith("h") -> n * 3600
                m.groupValues[2].startsWith("s") -> n
                else -> n * 60
            }
        }
        return total
    }

    private fun timer(folded: String): VoiceCommand? =
        durationSeconds(folded).takeIf { it > 0 }?.let { VoiceCommand.SetTimer(it) }

    private fun alarm(folded: String): VoiceCommand? {
        val m = CLOCK.find(folded) ?: return null
        var hour = m.groupValues[1].toIntOrNull() ?: return null
        var minute = m.groupValues[2].toIntOrNull() ?: 0
        val rest = folded.substring(m.range.last + 1)
        when {
            Regex("""\b(?:y media|and a half|e meia|et demie)\b""").containsMatchIn(rest) -> minute = 30
            Regex("""\b(?:y cuarto|e um quarto|et quart)\b""").containsMatchIn(rest) -> minute = 15
        }
        val period = m.groupValues[3].ifEmpty { rest }
        if (EVENING.containsMatchIn(period) && hour < 12) hour += 12
        else if (MORNING.containsMatchIn(period) && hour == 12) hour = 0
        if (hour !in 0..23 || minute !in 0..59) return null
        return VoiceCommand.SetAlarm(hour, minute)
    }
}
