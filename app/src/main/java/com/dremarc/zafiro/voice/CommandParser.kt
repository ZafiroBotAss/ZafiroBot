package com.dremarc.zafiro.voice

import com.dremarc.zafiro.data.voice.SpanishNumbers
import com.dremarc.zafiro.data.whatsapp.voice.WhatsAppVoicePhrases
import com.dremarc.zafiro.voice.local.LocalQuestions
import com.dremarc.zafiro.voice.stopwatch.StopwatchPhrases
import com.dremarc.zafiro.i18n.tr
import java.text.Normalizer

/** Quita acentos y pasa a minúsculas sin cambiar la longitud, para casar sobre el texto original. */
internal fun fold(text: String): String = buildString(text.length) {
    for (c in text) {
        // Chars below U+00C0 have an identity NFD, so the Normalizer call can be skipped (same output).
        append(if (c < '\u00C0') c.lowercaseChar() else Normalizer.normalize(c.toString(), Normalizer.Form.NFD)[0].lowercaseChar())
    }
}

/**
 * Intérprete local y rápido de frases habituales en español, inglés, portugués y francés.
 * Devuelve null si no reconoce la frase; entonces se pregunta a la IA.
 */
object CommandParser {
    private const val WAKE_NAMES = "zafiro|z4firo|safiro|zafira|safira|sapiro|zapiro|zafiros|cafiro|zafilo|zafero"
    private val WAKE = Regex("""^(?:(?:oye|hey|ok|okay|hola|ei|eh|salut|ola)\s+)?(?:$WAKE_NAMES)\b[\s,:.]*""")
    private val FILLER_START = Regex(
        """^(?:a ver|oye|oiga|oigame|ya|pues|bueno|entonces|mira|ok|okay|eh|o sea|hey|disculpa|perdon|porfa|porfis|porfavor|por fa)[\s,]+""",
    )
    private val INTENT_START = Regex("""^(?:necesito|quiero|quisiera|deseo|tengo que|me gustaria)\s+(?=[a-z]+r\b)""")
    private val QUIET = Regex(
        """^(?:callate|calla|callar|callese|silencio|basta|no hables|deja de hablar|para de hablar|shh+|chiton)(?:\s+(?:por favor|porfa|ya|ahora|zafiro))*$""",
    )
    private val EXTRA_END = Regex("""[\s,]+(?:ahorita|ahora|nomas|no mas|rapido|rapidito|de una|ya)$""")
    private val CANCEL_VERB = Regex(
        """\b(?:cancela\w*|quita\w*|elimina\w*|borra\w*|apaga\w*|desactiva\w*|anula\w*|cancel|delete|remove|turn off|supprime\w*|annule\w*)\b""",
    )
    private val SYSTEM_TARGET = Regex(
        """^(?:(?:el|la|mi|los|las)\s+)?(?:celular|telefono|movil|wifi|wi fi|bluetooth|linterna|brillo|volumen|modo|datos|internet|pantalla)\b""",
    )
    private val NAV_ARTICLE = Regex("""^(?:al|a)\s+""", RegexOption.IGNORE_CASE)
    private val OPEN_SOFT = Regex("""^(?:ve|vete|anda|andate)\s+(?:(?:a|al|a la)\s+)(.+)$""")
    private val NIGHT = Regex("""\b(?:de la noche|at night|da noite|du soir)(?!\w)""")
    private val NON_WORD_SPLIT = Regex("""[^a-z0-9']+""")
    private val HALF_HOUR = Regex("""\b(?:media hora|half an hour|meia hora|demi-heure|une demi heure)\b""")
    private val AND_HALF = Regex("""\b(?:y media|and a half|e meia|et demie)\b""")
    private val AND_QUARTER = Regex("""\b(?:y cuarto|e um quarto|et quart)\b""")
    private val HOUR_AND_HALF = Regex("""\bhora y media\b""")
    private val ONE_UNIT = Regex("""\b(?:una|un)\s+(hora|minuto|segundo)\b""")
    private val POLITE_START = Regex(
        """^(?:(?:por favor|please|s'il te plait|s'il vous plait|por gentileza)[\s,]+)?""" +
            """(?:(?:me\s+)?(?:puedes|podrias|podria|puede|podes|quieres|quisieras|me gustaria que|quiero que|necesito que|can you|could you|would you|will you|""" +
            """i want you to|i need you to|i would like you to|peux-tu|peux tu|pourrais-tu|pourrais tu|voudrais-tu|tu peux|voce pode|voce poderia|pode|poderia)[\s,]+""" +
            """(?:(?:por favor|please|s'il te plait|por gentileza)[\s,]+)?)?""",
    )
    private val POLITE_END = Regex(
        """(?:[\s,]+(?:por favor|please|s'il te plait|s'il vous plait|por gentileza|porfa|porfis|porfavor|gracias|(?:oye\s+)?(?:$WAKE_NAMES)))+$""",
    )

    private const val SEP_WORDS =
        "que dice|que diga|que le diga|que le digas|diciendo que|diciendole que|diciendo|diciendole|saying|that says|that|says|dizendo|que diz|disant|qui dit|que"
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
        """^(?:llama(?:r|le|me)?|llamale|marca(?:r)?|telefonea(?:r)?|make a call to|place a call to|haz una llamada a|hazle una llamada a|hacer una llamada a|""" +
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
        """^(?:anota(?:me)?|apunta(?:me)?|anade(?:me)?|agrega(?:me)?|guarda|pon(?:me)?|crea(?:me)?)\s+(?:(?:un|una|como|en|a)\s+)?(?:(?:mis|la lista de)\s+)?""" +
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
        """^(?:navega(?:r)?(?: hasta| a| hacia)?|llevame(?: a| hasta)?|ir a|vamos a|como llego (?:al?|hasta)|como ir (?:al?|hasta)|ruta a|ruta hacia|""" +
            """dame indicaciones (?:a|para llegar a)|indicaciones para llegar a|navigate to|navigate|take me to|directions to|""" +
            """how do i get to|get directions to|drive to|navigue(?: vers| jusqu'a| a)?|emmene[- ]moi (?:a|au|vers)|""" +
            """itineraire (?:vers|pour|a)|leve[- ]me (?:para|a)|me leve (?:para|a)|navegar para|rota para|como chegar (?:a|em|ao))\s*(.+)$""",
    )

    private val OPEN = Regex(
        """^(?:abre(?:me)?|abrir|open|launch|start|run|lanza(?:r)?|inicia(?:r)?|ejecuta(?:r)?|entra(?:r)?\s+(?:a|en)|ouvre|ouvrir|lance(?:r)?|demarre|abra|abras|abres|inicie|inicies|executa|execute)\s+""" +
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
    // Controles de lo que ya suena. Frase entera: "pon música de Queen" no entra aquí.
    private val MEDIA_PREFIX = """(?:(?:dale|oye|ya|ahora|pues|entonces|vamos)\s+(?:a\s+)?)*"""
    private val MEDIA_WORDS = """(?:a|al|de|en|the|la|el|le|lo|o|do|da|un|una|este|esta|ese|esa|this|that|cette|ce|essa|esse|actual|actuelle|atual|mas|poco|poquito|muy|bastante|mucho)"""
    private val MEDIA_NOUN =
        """(?:cancion|canciones|musica|video|song|music|track|tema|chanson|musique|faixa|som|sonido|audio|sound|son|volumen|volume|it)"""
    private val MEDIA_TAIL = """(?:\s+(?:un\s+)?(?:poco|poquito|mas|bastante|mucho))?(?:\s+(?:ahora|ya|now|maintenant|agora|aqui|here))?"""

    /** Control solo, o con objeto opcional ("pausa la canción"). */
    private fun media(core: String) = Regex("""$MEDIA_PREFIX(?:$core)(?:\s+(?:$MEDIA_WORDS\s+)*$MEDIA_NOUN)?$MEDIA_TAIL""")

    /** Verbo que solo es control con objeto: "sube el volumen", pero no "sube" a secas. */
    private fun mediaNoun(core: String) = Regex("""$MEDIA_PREFIX(?:$core)\s+(?:$MEDIA_WORDS\s+)*$MEDIA_NOUN$MEDIA_TAIL""")

    // Palabras que también responden a una pregunta ("sigue", "repite", "stop"): solo con objeto.
    private val MEDIA_RULES: List<Pair<MediaAction, Regex>> = listOf(
        MediaAction.PAUSE to media(
            "pausa(?:r|la|lo|me)?|pause|pausar|(?:pon|ponle|poner)\\s+(?:la\\s+)?paus[ae]|put (?:it )?on pause|(?:pon|pone|poner|mets?|met)(?:me|la|lo|le)? en paus[ae]|mets? (?:la |le )?en pause",
        ),
        MediaAction.STOP to media("parala|paralo|deten(?:la|lo)|para de (?:sonar|tocar|reproducir)|pare de (?:sonar|tocar)"),
        MediaAction.STOP to mediaNoun("para|pare|deten(?:er|te|me)?|parar|stop|arrete"),
        MediaAction.RESUME to media(
            "continua(?:la|lo)|reanuda(?:r|la|lo)?|reanudar|resume|retoma(?:la|lo)|keep playing|" +
                "quita(?:r|le|lo)?(?: la| el)? pausa|dale play|unpause|reprends|reprendre",
        ),
        MediaAction.RESUME to mediaNoun("continua(?:r)?|continue|retoma(?:r)?|sigue|seguir|keep going"),
        MediaAction.NEXT to media(
            "pasa(?:me)? (?:a )?(?:la )?siguiente|pasa (?:a )?(?:la )?otra|" +
                "(?:pon|pone|poner)(?:me|la|lo)? (?:la )?siguiente|cambia(?:r)? de (?:cancion|musica|tema)|" +
                "(?:pon(?:me)? )?otra (?:cancion|musica|tema|rola)|pon(?:me)? otra|(?:chanson |piste |musique )suivante",
        ),
        MediaAction.NEXT to mediaNoun(
            "(?:la )?siguiente|pasa(?:me)? (?:a )?(?:la )?siguiente|salta(?:r|la|lo)?|skip|next|proxima|" +
                "pass?a(?:r)?(?: para)?(?: a)? proxima|pula|pule|(?:la )?suivante|passe(?: a)? (?:la )?suivante",
        ),
        MediaAction.PREVIOUS to media(
            "retrocede|(?:vuelve|regresa)(?: a)?(?: la)? anterior|(?:cancion |musica |tema )anterior|(?:regresa(?:r)?|vuelve)(?: a)?(?: la)? (?:cancion|musica|tema) anterior|" +
                "pon(?:me)? (?:la )?anterior|(?:pon(?:me)? )?la de antes|volta(?: para)?(?: a)? (?:musica|cancao) anterior|(?:chanson |musique )precedente?",
        ),
        MediaAction.PREVIOUS to mediaNoun(
            "(?:la )?anterior|regresa(?:r)?|vuelve(?: a)?(?: la)? anterior|previous|go back|(?:la |le )?precedente?|" +
                "reviens(?: a)?(?: la)? precedente?|volta(?: para)?(?: a)?(?: anterior)?",
        ),
        MediaAction.RESTART to media("play it again|replay|rejoue(?:r)?|pon(?:la|lo) (?:de nuevo|otra vez)|repit(?:ela|elo)"),
        MediaAction.RESTART to mediaNoun(
            "repite|repetir|repeat|restart|start over|empieza(?: de nuevo| otra vez| desde el inicio)?|" +
                "empezar de nuevo|desde el (?:inicio|principio)|del principio|desde el comienzo|from the beginning|recomeca(?:r)?|" +
                "volta ao inicio|desde o inicio|do inicio|depuis le debut|recommence(?:r)?|repete",
        ),
        MediaAction.VOLUME_UP to media(
            "subele|subelo|subela|mas volumen|mas fuerte|mas alto|plus fort|plus haut|plus de volume|mais alto|mais forte|" +
                "mais volume|louder|more volume|turn it up|volume up|no se (?:escucha|oye)|(?:esta )?muy bajo|" +
                "(?:sube|subele|subir)(?: (?:el|al|la))?(?: (?:volumen|musica))? (?:un )?toque(?:cito)?",
        ),
        MediaAction.VOLUME_UP to mediaNoun("sube|subir|aumenta(?:r)?|aumente|sobe|monte|augmente|turn up|increase|raise"),
        MediaAction.VOLUME_DOWN to media(
            "bajale|bajalo|bajala|menos volumen|mas bajo|menos fuerte|moins fort|moins de volume|plus bas|mais baixo|" +
                "menos volume|turn it down|volume down|quieter|softer|(?:esta )?muy (?:fuerte|alto)|" +
                "(?:baja|bajale|bajar)(?: (?:el|al|la))?(?: (?:volumen|musica))? (?:un )?toque(?:cito)?",
        ),
        MediaAction.VOLUME_DOWN to mediaNoun(
            "baja|bajar|abaixa(?:r)?|abaixe|diminui(?:r)?|diminua|diminue|baisse|turn down|lower|reduce|reduis",
        ),
        MediaAction.MUTE to media(
            "silencia(?:r|la|lo)?|silencie|mutea(?:r|la|lo)?|mute|muta(?:r|la|lo)?|sin sonido|sem som|" +
                "sourdine|en sourdine|mets? en sourdine|mets? en muet|coupe le (?:son|volume)|pon(?:me|lo|la)? (?:en |el )?silencio|" +
                "pon(?:lo|la)? en mudo|poe no mudo|pon(?:lo|la)? no mudo|quita(?:le|lo)? el sonido",
        ),
        MediaAction.MUTE to mediaNoun("silencio|silence|silenciado|mudo"),
        MediaAction.UNMUTE to media(
            "quita(?:le|lo|r)?(?: el| la)? (?:silencio|mute|mudo)|desilencia(?:r)?|desmutea(?:r)?|desmuta(?:r)?|desmute|unmute|" +
                "pon(?:me)?(?: el)? sonido|activa(?:r)?(?: el| la)? (?:sonido|audio|mute|silencio)|turn (?:the )?sound on|" +
                "turn on (?:the )?sound|sound on|remets? le son|reactive le son|active le son|enleve le (?:mute|silence|son)|" +
                "tira(?: o| do)? (?:mudo|silencio)|ativa o som|volta o som|desativa(?:r)? (?:o )?mudo",
        ),
        MediaAction.WHAT_PLAYING to media(
            "que suena|que (?:cancion|musica|tema) (?:es|suena)(?: (?:esta|este))?|que es esta (?:cancion|musica)|" +
                "cual es esta (?:cancion|musica)|como se llama (?:esta|este) (?:cancion|musica)|que estoy escuchando|" +
                "que estas escuchando|que esta sonando|quien canta(?: (?:esto|esta|eso|isso|essa))?|" +
                "what(?:'s| is) (?:playing|this(?: song| track| music)?)|what song is (?:this|playing)|which song is this|" +
                "who (?:sings|is singing) (?:this|that)|what am i listening to|que musica e (?:essa|esta|isso)|" +
                "qual (?:e )?(?:a |essa )?(?:musica|cancao)|o que esta tocando|quelle (?:est )?(?:la |cette )?(?:chanson|musique)(?: est[ -]ce)?|" +
                "c'est quoi (?:cette |ce )?(?:chanson|musique)|qui chante(?: (?:ca|ceci|cette chanson))?|qu'est[ -]ce qui (?:joue|passe)",
        ),
    )

    private val PLAY_BARE = Regex("""^(?:pon|ponme|play|toca|joue|mets|reproduce|poe)\s+(?:algo de |some |de la )?(?:musica|music|musique)$""")
    private val PLAY = Regex(
        """^(?:pon(?:me)?|reproduce(?:me)?|play|toca|toque|joue|mets|met|poe|coloca|escucha(?:r)?)\s+""" +
            """(?:(?:algo de|musica de|musica|la cancion|cancion|la musica|some|the song|song|music by|music|de la musique de|la chanson|de la musique|musique|a|de|del|by|un poco de)\s+)*(.+)$""",
    )

    private val SEARCH = Regex(
        """^(?:busca(?:me)?|buscar|search|googlea|google|pesquisa(?:r)?|procura(?:r)?|cherche|recherche|look up)\s+""" +
            """(?:(?:en|on|no|sur|in)\s+(?:google|internet|la web|the web|web|el internet|bing)\s+)?""" +
            """(?:(?:sobre|acerca de|about|for|por|pour|de)\s+)?(.+)$""",
    )

    // Formas verbales extra para pedir una canción: "pongas", "póngame", "oír", "me buscas"... Exigen un sustantivo
    // musical (o de video) justo después, así "ponte a estudiar" o "pon el volumen al 50" no entran.
    private const val MUSIC_PLAY_VERB =
        "pon(?:er(?:me)?|ga(?:s|n|mos|me)?|te|me|le)?|reproduc(?:ir|e(?:me)?)|reproduzca(?:s|me)?|toc(?:ar(?:me)?|a(?:me)?)|toques?|" +
            "dale play a|oir(?:me)?|oigas?|escuch(?:ar|a|es)(?:me)?|ver(?:me)?|veas?|mira(?:r)?|mires?"
    private const val MUSIC_SEARCH_VERB =
        "me buscas|me busques|busca(?:me)?|buscar(?:me)?|buscas|busques?|encuentra(?:me)?|encuentras|encuentres?|encontrar(?:me)?"
    private const val MUSIC_OPEN_VERB = "abre(?:me)?|abrir(?:me)?"
    private const val MUSIC_NOUN_WORDS = "cancion|canciones|rola|rolas|musica|tema|temas|video|videos|clip|clips"
    private val MUSIC_REQUEST = Regex(
        """^(?:($MUSIC_PLAY_VERB)|($MUSIC_SEARCH_VERB)|($MUSIC_OPEN_VERB))\s+(?:(?:me|te|a|al)\s+)?""" +
            """(?:(?:el|la|los|las|un|una|unos|unas|algun|alguna|otro|otra|ese|esa|este|esta|mi|mis|tu|un poco de|algo de)\s+)*""" +
            """(?:(?:ultima|ultimo|nueva|nuevo|nuevas|nuevos|mejor|buena|buen|favorita|favorito)\s+)*""" +
            """(($MUSIC_NOUN_WORDS)\b.*)$""",
    )
    private val TOPIC_WORD = Regex("""\b(?:sobre|acerca|about)\b""")
    // "una canción de X" sin verbo (también lo que queda tras quitar el relleno "mira").
    private val BARE_SONG = Regex("""^(?:(?:(?:una|la)\s+)?(?:cancion|musica)|un\s+tema)\s+(?:de|del)\s+(.+)$""")
    private val OPEN_APP_AND = Regex(
        """^(?:abre(?:me)?|abrir|open|abra|lanza(?:r)?|inicia(?:r)?)\s+(?:(?:la|el)\s+)?(?:(?:app|aplicacion)\s+(?:de\s+)?)?""" +
            """(spotify|youtube music|yt music|youtube|deezer|amazon music|apple music)\s+y\s+(?:(?:luego|despues|ahi)\s+)?""" +
            """(?:(pon(?:me)?|reproduce(?:me)?|toca|play)|(busca(?:me)?|search|encuentra(?:me)?))\s+(.+)$""",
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
        val words = fold(utterance).split(NON_WORD_SPLIT).filter { it.isNotEmpty() }
        if (words.isEmpty() || words.size > 4) return null
        if (words.any { it in NO }) return false
        if (words.any { it in YES }) return true
        return null
    }

    fun parse(text: String): VoiceCommand? {
        var original = numbers(text.trim()).trim { it in ".,!?¿¡ " }
        var folded = fold(original)
        fun cut(match: MatchResult) {
            val from = match.range.last + 1
            original = original.substring(from)
            folded = folded.substring(from)
        }
        fun cutEnd(match: MatchResult) {
            original = original.substring(0, match.range.first)
            folded = folded.substring(0, match.range.first)
        }
        do {
            val before = folded.length
            WAKE.matchAt(folded, 0)?.let(::cut)
            FILLER_START.matchAt(folded, 0)?.let(::cut)
            POLITE_START.matchAt(folded, 0)?.let(::cut)
            INTENT_START.matchAt(folded, 0)?.let(::cut)
        } while (folded.length < before && folded.isNotBlank())
        POLITE_END.find(folded)?.let(::cutEnd)
        folded = folded.trimEnd(); original = original.substring(0, folded.length)
        if (folded.isBlank()) return null
        if (QUIET.matches(folded)) return VoiceCommand.Reply(tr("Vale"))

        // Órdenes que se cumplen en el teléfono, sin IA y sin internet.
        StopwatchPhrases.parse(text)?.let { return VoiceCommand.Stopwatch(it) }
        WhatsAppVoicePhrases.parse(text)?.let { return VoiceCommand.WhatsAppVoice(it) }
        LocalQuestions.parse(text)?.let { return VoiceCommand.LocalAsk(it) }

        fun MatchResult.group(i: Int): String = original.substring(groups[i]!!.range).trim().trim { it in ".,!?¿¡\"'«» " }

        if (LIST_APPS.containsMatchIn(folded)) return VoiceCommand.ListApps
        if (READ_NOTIFICATIONS.containsMatchIn(folded)) return VoiceCommand.ReadNotifications

        if (LIST_REMINDERS.containsMatchIn(folded)) return VoiceCommand.ListReminders
        (ADD_REMINDER.find(folded) ?: ADD_TASK.find(folded) ?: ADD_TO_LIST.find(folded))?.let { m ->
            val body = m.group(1)
            if (body.isNotEmpty()) return VoiceCommand.AddReminder(body)
        }

        if ((TIMER_WORD.containsMatchIn(folded) || ALARM_WORD.containsMatchIn(folded)) && CANCEL_VERB.containsMatchIn(folded)) return null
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

        EXTRA_END.find(folded)?.let(::cutEnd)

        openUrl(folded, original)?.let { return it }

        CALL.find(folded)?.let { return VoiceCommand.Call(it.group(1)) }
        NAVIGATE.find(folded)?.let { return VoiceCommand.Navigate(it.group(1).replace(NAV_ARTICLE, "")) }
        MEDIA_RULES.firstOrNull { it.second.matches(folded) }?.let { return VoiceCommand.MediaControl(it.first) }
        (LATEST_VIDEO.find(folded) ?: LATEST_VIDEO_TAIL.find(folded))?.let { m ->
            val channel = m.group(1)
            if (channel.isNotEmpty()) return VoiceCommand.PlayVideo(channel)
        }
        OPEN_APP_AND.find(folded)?.let { m ->
            val verb = if (m.groups[2] != null) "pon" else "busca"
            val sub = parse("$verb ${m.group(4)} en ${folded.substring(m.groups[1]!!.range)}")
            if (sub is VoiceCommand.PlayMusic || sub is VoiceCommand.PlayVideo) return sub
        }
        MUSIC_REQUEST.find(folded)?.let { m -> musicRequest(m, original)?.let { return it } }
        BARE_SONG.find(folded)?.let { m ->
            val cleaned = QueryCleaner.clean(m.group(1))
            if (cleaned.query.isNotEmpty() && QueryCleaner.isPlausible(cleaned.query)) return VoiceCommand.PlayMusic(cleaned.query, cleaned.app)
        }
        if (VIDEO_WORD.containsMatchIn(folded) && (OPEN.containsMatchIn(folded) || PLAY.containsMatchIn(folded))) return null
        OPEN.find(folded)?.let { return VoiceCommand.OpenApp(appName(it.group(1))) }
        OPEN_SOFT.find(folded)?.let { m ->
            val name = m.group(1)
            if (AppAliases.isKnown(name)) return VoiceCommand.OpenApp(appName(name))
        }

        if (PLAY_BARE.matches(folded)) return VoiceCommand.PlayMusic("")
        PLAY.find(folded)?.let { m ->
            if (SYSTEM_TARGET.containsMatchIn(fold(m.group(1)))) return null
            val cleaned = QueryCleaner.clean(m.group(1))
            if (cleaned.query.isEmpty()) return VoiceCommand.PlayMusic("", cleaned.app)
            return VoiceCommand.PlayMusic(cleaned.query, cleaned.app)
        }
        SEARCH.find(folded)?.let { return searchCommand(it.group(1)) }
        return null
    }

    private fun musicRequest(m: MatchResult, original: String): VoiceCommand? {
        val isSearch = m.groups[2] != null
        val isOpen = m.groups[3] != null
        val noun = m.groups[5]!!.value
        val isVideo = noun.startsWith("video") || noun.startsWith("clip")
        val tail = original.substring(m.groups[4]!!.range.first)
        // Los videos solo se piden con "pon…" o "busca…"; "ver un video" y "abre un video" siguen su camino de siempre.
        if (isVideo && (isOpen || (!isSearch && !m.groups[1]!!.value.startsWith("pon")))) return null
        if (isVideo && !isSearch && TOPIC_WORD.containsMatchIn(fold(tail))) return null
        val cleaned = QueryCleaner.clean(tail)
        val query = if (fold(cleaned.query) == noun) "" else cleaned.query
        if (isVideo) return if (query.isEmpty()) null else VoiceCommand.PlayVideo("", query, false)
        if (query.isEmpty()) {
            if (isOpen) return null
            return if (isSearch) VoiceCommand.Reply(tr("¿Cuál?")) else VoiceCommand.PlayMusic("", cleaned.app)
        }
        if (isSearch && fold(cleaned.app) == "youtube") return VoiceCommand.PlayVideo("", query, false)
        return VoiceCommand.PlayMusic(query, cleaned.app)
    }

    private fun numbers(text: String): String = if (SpanishNumbers.mentionsNumber(text)) SpanishNumbers.normalize(text) else text

    private fun appName(raw: String): String = AppAliases.canonical(raw) ?: raw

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
        if (HALF_HOUR.containsMatchIn(folded)) total += 1800
        if (HOUR_AND_HALF.containsMatchIn(folded)) total += 1800
        for (m in ONE_UNIT.findAll(folded)) {
            total += when (m.groupValues[1]) {
                "hora" -> 3600
                "minuto" -> 60
                else -> 1
            }
        }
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
            AND_HALF.containsMatchIn(rest) -> minute = 30
            AND_QUARTER.containsMatchIn(rest) -> minute = 15
        }
        val period = m.groupValues[3].ifEmpty { rest }
        if (EVENING.containsMatchIn(period) && hour < 12) hour += 12
        else if (MORNING.containsMatchIn(period) && hour == 12) hour = 0
        else if (NIGHT.containsMatchIn(period) && hour == 12) hour = 0
        if (hour !in 0..23 || minute !in 0..59) return null
        return VoiceCommand.SetAlarm(hour, minute)
    }
}

object ChatCommands {
    private const val MAX_APP_WORDS = 4

    fun matches(text: String): Boolean {
        if (text.contains('\n')) return false
        val command = CommandParser.parse(text)
        // Cronómetro, hora, fecha, batería, cuentas y WhatsApp se responden en el teléfono, también con «?».
        if (command is VoiceCommand.Stopwatch || command is VoiceCommand.LocalAsk || command is VoiceCommand.WhatsAppVoice) return true
        if (text.contains('?')) return false
        return when (command) {
            is VoiceCommand.OpenApp -> command.name.split(' ').size <= MAX_APP_WORDS
            is VoiceCommand.SendMessage, is VoiceCommand.Call -> true
            else -> false
        }
    }
}
