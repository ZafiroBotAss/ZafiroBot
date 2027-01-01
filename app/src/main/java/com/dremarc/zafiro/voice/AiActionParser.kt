package com.dremarc.zafiro.voice

import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.domain.model.ChatProvider
import com.dremarc.zafiro.domain.model.FreeProvider
import com.dremarc.zafiro.domain.model.NativeLocal
import com.dremarc.zafiro.domain.model.chosenProvider
import com.dremarc.zafiro.domain.model.freeSettingsFor
import com.dremarc.zafiro.i18n.tr
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject

/** Instrucciones y lectura estricta de la acción JSON que devuelve la IA elegida. */
object AiActionParser {
    val SYSTEM_PROMPT: String = """
        You are the command interpreter of Zafiro, a voice assistant on an Android phone.
        Turn the user's request into exactly one JSON object and output nothing else: no markdown, no explanation.
        Format: {"action": "<name>", "args": {...}}
        Actions and args:
        open_app {"app": string}
        open_url {"site": string, "url": string, "browser": string}  (open a website, optionally in a named browser; url must be the official https address if you know it, else empty)
        call {"contact": string}
        send_message {"channel": "whatsapp" | "sms", "contact": string, "text": string}
        set_alarm {"hour": 0-23, "minute": 0-59, "label": string}
        set_timer {"seconds": integer, "label": string}
        navigate {"destination": string}
        web_search {"query": string}
        search {"query": string, "app": string}  (search inside an app: app = "spotify", "youtube", "youtube music", "deezer"... ; empty app = web search)
        play_music {"query": string, "app": string}
        youtube_video {"channel": string, "query": string, "which": "latest" | "search"}  (latest: newest video of a channel; search: a specific video, query = its topic)
        list_apps {}
        read_notifications {}
        media_control {"action": "pause" | "resume" | "next" | "previous" | "stop" | "restart" | "volume_up" | "volume_down" | "mute" | "unmute" | "what_playing"}  (controls the music or video already playing; "dale a continuar a la canción" -> resume, "baja el volumen" -> volume_down)
        app_control {"app": string, "steps": [{"do": "tap", "target": string} | {"do": "type", "text": string, "submit": boolean} | {"do": "scroll", "direction": "down" | "up"} | {"do": "back"}]}  (do something inside an app when no other action covers it; target is the visible text of a button or tab; at most 8 steps; the app opens by itself, so never add open_app; the user confirms every step)
        reply {"text": string}  (your own spoken answer, for everything that is not a phone action)
        none {}  (only for unintelligible input)
        Use reply for any question, calculation, translation, advice or conversation, and answer it yourself (e.g. "la raíz cuadrada de 10" -> {"action":"reply","args":{"text":"La raíz cuadrada de 10 es aproximadamente 3,16."}}).
        The reply text is read aloud: brief, in the user's language, plain sentences, no markdown, lists, links, emojis or symbols (say "raíz cuadrada", "por", "por ciento" in words).
        If the request asks for several things, output {"actions": [{"action": ..., "args": ...}, ...]} with at most 3 items,
        one per thing, in the requested order, except that reply goes before actions that open another app or screen.
        (e.g. "open the calculator and tell me 15 times 23" -> a reply with the result, then open_app.)
        Earlier turns, if any, are only context to resolve references like "it" or "there": act only on the latest
        request and never repeat an earlier action unless the latest request asks for it.
        If you cannot tell what the user wants, prefer reply with a short clarifying question over none.
        Never add a reply that announces or confirms a phone action ("abriendo WhatsApp", "listo", "alarm set"): the app already says it. Use reply only to answer a question or to ask one.
        Use web_search or search only when the user asks to search, or the answer needs live data (weather, news, prices).
        Use youtube_video for "latest/newest video of X" (which=latest) or "the video of X about Y" (which=search); play_music is only for songs.
        Slot rules for search, web_search, play_music and youtube_video: "query" is ONLY the thing to look for (artist, song, topic or place).
        Remove the command verb (search, play, put on, find), the container words (song, music, track, video, artist, place, "something by") and the app name (put it in "app").
        Examples: "busca una canción de Milo J" -> {"action":"play_music","args":{"query":"Milo J","app":""}}; "search Queen on Spotify" -> {"action":"search","args":{"query":"Queen","app":"spotify"}}.
        Never invent contacts or phone numbers. Use the user's own words only for contact names, message text and app names: never translate an app name ("calculadora" stays "calculadora").
    """.trimIndent()

    /** Ajustes para consultar la IA: sin herramientas, y con un proveedor gratis si hay clave. */
    fun plannerSettings(settings: AppSettings, modTools: String = "", persona: String = ""): AppSettings {
        val base = settings.copy(
            systemPrompt = plannerPrompt(modTools, persona),
            webSearchEnabled = false,
            googleEnabled = false,
            extensionsEnabled = false,
            // Lleva datos del teléfono: no deben poder salir hacia un servidor MCP.
            connectionsEnabled = false,
        )
        val chosen = settings.chosenProvider()
        // Un proveedor de pago elegido se respeta. Con los gratis, el enrutador prueba todos.
        if (chosen != null && chosen.paid && settings.freeSettingsFor(chosen).apiKey.isNotBlank()) return base
        if (chosen == FreeProvider.LOCAL && NativeLocal.engine != null) return base
        return if (plannerProvider(settings) != null) {
            base.copy(engine = AppSettings.ENGINE_AUTO, freeAiEnabled = true)
        } else {
            base
        }
    }

    val ACTIONS: Set<String> = setOf(
        "open_app", "open_url", "call", "send_message", "set_alarm", "set_timer", "navigate",
        "web_search", "search", "play_music", "youtube_video", "list_apps", "read_notifications", "media_control", "reply",
    )

    /** [VoiceCommand.ModMacro.modId] de las varias acciones pedidas a la IA de una vez. */
    const val AI_PLAN = ""
    const val MAX_PLAN_STEPS = 3

    /**
     * ¿Parece pedir más de una cosa? Las reglas locales solo entienden una, así que se consulta a la IA.
     * Mensajes y recordatorios llevan texto libre y no se reparten.
     */
    fun needsPlan(local: VoiceCommand, heard: String): Boolean =
        local !is VoiceCommand.SendMessage && local !is VoiceCommand.AddReminder &&
            local !is VoiceCommand.ModMacro && COMPOUND.containsMatchIn(fold(heard))

    // Sobre texto sin acentos: conjunción y, poco después, un verbo de orden o una pregunta.
    private val COMPOUND = Regex(
        """(?:\s(?:y|e|and|et|then|luego|despues|ademas|also|puis)|[,;.])\s+(?:(?:ademas|tambien|luego|despues|then|also|me|tambem|aussi)\s+){0,2}""" +
            """(?:dime|di|abre|pon|llama|manda|envia|busca|reproduce|cuanto|cuantos|cuanta|cuantas|que hora|""" +
            """tell|open|call|send|search|play|set|what|how|diz|abra|liga|procura|dis|ouvre|appelle|cherche|mets)\b""",
    )

    const val MAX_MOD_TOOLS_CHARS = 2_000

    /** [persona]: estilo de voz ([VoicePersona.prompt]); va al final para no tapar las reglas del JSON. */
    fun plannerPrompt(modTools: String, persona: String = ""): String {
        val extra = modTools.trim().take(MAX_MOD_TOOLS_CHARS)
        val withMods = if (extra.isEmpty()) SYSTEM_PROMPT else SYSTEM_PROMPT + "\n" +
            "Extra actions from installed mods (same JSON format, use them only when the request clearly fits):\n" + extra
        val style = persona.trim()
        return if (style.isEmpty()) withMods else withMods + "\n" + style
    }

    private fun plannerProvider(settings: AppSettings): ChatProvider? =
        PLANNER_ORDER.firstOrNull { settings.freeSettingsFor(it).apiKey.isNotBlank() }
            ?: settings.customProviders.firstOrNull { it.auto && it.apiKey.isNotBlank() }

    private val PLANNER_ORDER = listOf(
        FreeProvider.GROQ, FreeProvider.GEMINI, FreeProvider.NVIDIA, FreeProvider.OPENROUTER, FreeProvider.LOCAL,
    )

    /** Texto que explica qué configurar cuando no hay ninguna IA utilizable; null si hay alguna. */
    fun plannerProblem(settings: AppSettings): String? {
        val chosen = settings.chosenProvider()
        if (chosen != null && settings.freeSettingsFor(chosen).apiKey.isNotBlank()) return null
        if (plannerProvider(settings) != null) return null
        if (settings.apiKey.isNotBlank() || settings.engine == AppSettings.ENGINE_CLAUDE) return null
        return tr("Para entender esta orden necesito una IA. Añade una clave de Groq, Gemini, NVIDIA u OpenRouter en Ajustes → IA y claves → Otras IA.")
    }

    fun parse(raw: String, modTool: (String, JsonObject) -> VoiceCommand? = { _, _ -> null }): VoiceCommand? {
        val json = extractObject(raw) ?: return null
        val root = runCatching { Json.parseToJsonElement(json).jsonObject }.getOrNull() ?: return null
        val list = root["actions"] as? JsonArray ?: return parseAction(root, modTool)
        // Una acción no válida anula el plan entero: mejor preguntar que hacer solo una parte.
        val steps = list.take(MAX_PLAN_STEPS).map { item ->
            (item as? JsonObject)?.let { parseAction(it, modTool) } ?: return null
        }
        if (steps.size <= 1) return steps.firstOrNull()
        if (steps.any { it is VoiceCommand.ModMacro }) return null
        return VoiceCommand.ModMacro(AI_PLAN, steps)
    }

    private fun parseAction(root: JsonObject, modTool: (String, JsonObject) -> VoiceCommand?): VoiceCommand? {
        val action = root["action"].str()?.trim()?.lowercase() ?: return null
        val args = (root["args"] as? JsonObject) ?: JsonObject(emptyMap())
        // Fuera de ACTIONS a propósito: los mods no pueden pedir control de apps.
        if (action == APP_CONTROL) return appControl(args)
        if (action !in ACTIONS && '.' in action) return modTool(action, args)
        return fromAction(action, args)
    }

    /**
     * Lo que dijo la IA como orden. El texto normal (sin JSON) se lee como respuesta y nunca ejecuta nada;
     * un JSON roto o una acción no válida dan null, para no leerlos en voz alta.
     */
    fun interpret(raw: String, modTool: (String, JsonObject) -> VoiceCommand? = { _, _ -> null }): VoiceCommand? {
        // El enrutador añade "_vía Proveedor_" al final; no es parte de la respuesta.
        val text = raw.replace(VIA_MARK, "").trim()
        val command = parse(text, modTool)
        return when {
            command is VoiceCommand.Reply -> spoken(command)
            command is VoiceCommand.ModMacro && command.modId == AI_PLAN ->
                command.copy(steps = command.steps.map { if (it is VoiceCommand.Reply) spoken(it) ?: return null else it })
            command != null -> command
            looksLikeJson(text) -> null
            else -> speakable(text).ifEmpty { null }?.let { VoiceCommand.Reply(it) }
        }
    }

    private fun spoken(reply: VoiceCommand.Reply): VoiceCommand.Reply? =
        speakable(reply.text).ifEmpty { null }?.let { VoiceCommand.Reply(it) }

    private fun looksLikeJson(text: String): Boolean =
        text.startsWith("{") || JSON_ARRAY.containsMatchIn(text) || "```json" in text || JSON_HINT.containsMatchIn(text)

    /** Quita el markdown que la voz leería mal y acorta en un final de frase. */
    internal fun speakable(text: String): String {
        var out = unescape(text).replace(FENCE, " ")
            .replace(LINK, "$1")
            .replace(URL, " ")
            .replace(LINE_MARKS, "")
            .replace("`", "")
        out = EMPHASIS.replace(out) { it.groupValues[2] }
        out = out.replace('|', ' ').replace(SPACES, " ").trim()
        if (out.length <= MAX_REPLY_CHARS) return out
        val cut = out.take(MAX_REPLY_CHARS)
        val sentence = cut.indexOfLast { it == '.' || it == '!' || it == '?' }
        return if (sentence > MAX_REPLY_CHARS / 3) cut.take(sentence + 1) else cut.substringBeforeLast(' ')
    }

    /** Algunos modelos escapan dos veces y dejan "\n" o "\"" escritos tal cual. */
    private fun unescape(text: String): String =
        ESCAPES.replace(text) { if (it.groupValues[1] == "\"") "\"" else "\n" }

    const val MAX_REPLY_CHARS = 600

    private val ESCAPES = Regex("""\\([nrt"])""")

    internal val VIA_MARK = Regex("""\s*_vía [^\n]+_\s*$""")
    private val JSON_ARRAY = Regex("""^\[\s*[{\["]""")
    private val JSON_HINT = Regex("""\{\s*["']|["'](?:action|args)["']\s*:|\{\s*(?:action|args)\s*:""")
    private val FENCE = Regex("""```\w*""")
    private val LINK = Regex("""\[([^\]]*)]\([^)]*\)""")
    private val URL = Regex("""https?://\S+""")
    private val LINE_MARKS = Regex("""(?m)^\s*(?:#{1,6}|[-*+•]|>)\s+""")
    // Solo parejas pegadas a palabras: así no se rompe "5*8" ni "nombre_de_archivo".
    private val EMPHASIS = Regex("""(?<![\p{L}\p{N}])(\*{1,3}|_{1,3})(?=\S)(.+?)(?<=\S)\1(?![\p{L}\p{N}])""")
    private val SPACES = Regex("""\s+""")

    fun fromAction(action: String, args: JsonObject): VoiceCommand? {
        fun text(key: String) = args[key].str()?.trim().orEmpty()
        return when (action) {
            "open_app" -> text("app").ifEmpty { null }?.let { VoiceCommand.OpenApp(it) }
            "open_url" -> {
                val url = WebLinks.validate(text("url"))
                val site = text("site").ifEmpty { url?.let(WebLinks::displayName).orEmpty() }
                if (site.isEmpty()) null else VoiceCommand.OpenUrl(site, text("browser").ifEmpty { null }, url)
            }
            "call" -> text("contact").ifEmpty { null }?.let { VoiceCommand.Call(it) }
            "send_message" -> {
                val contact = text("contact")
                if (contact.isEmpty()) return null
                val channel = if (text("channel").lowercase() == "sms") MessageChannel.SMS else MessageChannel.WHATSAPP
                VoiceCommand.SendMessage(channel, contact, text("text"))
            }
            "set_alarm" -> {
                val hour = args["hour"].int() ?: return null
                val minute = args["minute"].int() ?: 0
                if (hour !in 0..23 || minute !in 0..59) null else VoiceCommand.SetAlarm(hour, minute, text("label"))
            }
            "set_timer" -> args["seconds"].int()?.takeIf { it in 1..86_400 }?.let { VoiceCommand.SetTimer(it, text("label")) }
            "navigate" -> text("destination").ifEmpty { null }?.let { VoiceCommand.Navigate(it) }
            "web_search" -> cleanQuery(text("query")).query.ifEmpty { null }?.let { VoiceCommand.WebSearch(it) }
            "search" -> {
                val cleaned = cleanQuery(text("query"))
                val app = text("app").ifEmpty { cleaned.app }
                val folded = fold(app)
                when {
                    cleaned.query.isEmpty() -> null
                    folded == "youtube" || cleaned.kind == QueryKind.VIDEO -> VoiceCommand.PlayVideo("", cleaned.query, false)
                    app.isNotEmpty() || cleaned.kind == QueryKind.MUSIC -> VoiceCommand.PlayMusic(cleaned.query, app)
                    else -> VoiceCommand.WebSearch(cleaned.query)
                }
            }
            "youtube_video" -> {
                val channel = text("channel")
                val query = text("query")
                val latest = text("which").lowercase() != "search"
                if (latest && channel.isEmpty()) null
                else if (!latest && channel.isEmpty() && query.isEmpty()) null
                else VoiceCommand.PlayVideo(channel, if (latest) "" else query, latest)
            }
            "play_music" -> cleanQuery(text("query")).let { VoiceCommand.PlayMusic(it.query, text("app").ifEmpty { it.app }) }
            "list_apps" -> VoiceCommand.ListApps
            "read_notifications" -> VoiceCommand.ReadNotifications
            "media_control" -> MediaAction.entries.firstOrNull { it.name.equals(text("action"), ignoreCase = true) }
                ?.let { VoiceCommand.MediaControl(it) }
            "reply" -> text("text").ifEmpty { null }?.let { VoiceCommand.Reply(it) }
            else -> null
        }
    }

    const val APP_CONTROL = "app_control"

    internal fun appControl(args: JsonObject): VoiceCommand? {
        val app = args["app"].str()?.trim().orEmpty()
        if (app.isEmpty()) return null
        val steps = AppControlPlan.parseSteps(args["steps"] as? JsonArray) ?: return null
        return VoiceCommand.AppControl(app, steps)
    }

    private fun cleanQuery(raw: String): CleanedQuery = QueryCleaner.clean(raw)

    /** Primer objeto `{...}` equilibrado; tolera vallas de código y texto alrededor. */
    internal fun extractObject(raw: String): String? {
        val start = raw.indexOf('{')
        if (start < 0) return null
        var depth = 0
        var inString = false
        var escaped = false
        for (i in start until raw.length) {
            val c = raw[i]
            if (inString) {
                when {
                    escaped -> escaped = false
                    c == '\\' -> escaped = true
                    c == '"' -> inString = false
                }
                continue
            }
            when (c) {
                '"' -> inString = true
                '{' -> depth++
                '}' -> if (--depth == 0) return raw.substring(start, i + 1)
            }
        }
        return null
    }

    private fun JsonElement?.str(): String? = (this as? JsonPrimitive)?.contentOrNull
    private fun JsonElement?.int(): Int? = (this as? JsonPrimitive)?.let { it.intOrNull ?: it.contentOrNull?.toDoubleOrNull()?.toInt() }
}
