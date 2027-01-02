package com.dremarc.zafiro.voice

object AppAliases {
    private val VARIANTS: Map<String, List<String>> = mapOf(
        "WhatsApp" to listOf(
            "whatsapp", "whatsap", "wasap", "wasapp", "wassap", "guasap", "guatsap", "uatsap", "watsap", "wats", "wats app",
            "whats app", "wasa", "wasup", "guasapp", "huasap", "whatsapp app",
        ),
        "YouTube" to listOf("youtube", "yutub", "yutube", "you tube", "yu tub", "iutub", "yotube", "youtub", "utube", "u tube"),
        "Claude" to listOf("claude", "clod", "claud", "clode", "cloud", "cloude", "claude ai", "klod", "claudi", "clau", "claude ia"),
        "ChatGPT" to listOf("chatgpt", "chat gpt", "chat yipiti", "chat jepete", "chat gepete", "chat ge pe te", "chat yepeti", "chat gpt app"),
        "Echo Music" to listOf("echo music", "eco music", "echo musica", "eco musica", "echo", "eco miusic"),
        "Spotify" to listOf("spotify", "espotifai", "spotifay", "espotify", "spotifi", "spotifai", "es potify"),
        "Chrome" to listOf("chrome", "crom", "google chrome", "crome", "chrom"),
        "Maps" to listOf("maps", "mapas", "mapa", "google maps", "google mapas", "gugul maps"),
        "Gmail" to listOf("gmail", "jimail", "yimeil", "gimail", "g mail", "gemail"),
        "Instagram" to listOf("instagram", "insta", "instagran", "instragram"),
        "Facebook" to listOf("facebook", "feisbuk", "fesbuk", "feisbook", "face book"),
        "TikTok" to listOf("tiktok", "tik tok", "tic toc", "tictoc", "tik toc", "tiktoc", "tic tok", "ticktock"),
        "Telegram" to listOf("telegram", "telegran"),
        "Netflix" to listOf("netflix", "netflis", "net flix"),
    )

    /**
     * Malas lecturas que también son palabras o nombres de apps reales («club», «clo»): llevan a la app conocida
     * solo si está instalada y nunca tapan una app con ese nombre; si las dos existen, se pregunta.
     */
    private val WEAK: Map<String, String> = mapOf("club" to "Claude", "clo" to "Claude", "clu" to "Claude", "clob" to "Claude")

    private val BY_VARIANT: Map<String, String> =
        VARIANTS.flatMap { (canonical, variants) -> variants.map { it to canonical } }.toMap()

    private fun key(name: String): String = fold(name).trim().replace(Regex("\\s+"), " ")

    /** App conocida a la que lleva una lectura segura; las dudosas («club») no entran aquí. */
    fun canonical(name: String): String? = BY_VARIANT[key(name)]

    /** Como [canonical] pero aceptando también las lecturas dudosas. */
    fun likely(name: String): String? = canonical(name) ?: WEAK[key(name)]

    /** Lectura dudosa: puede ser la app conocida o una app real con ese nombre. */
    fun isWeak(name: String): Boolean = key(name) in WEAK

    fun isKnown(name: String): Boolean = canonical(name) != null
}
