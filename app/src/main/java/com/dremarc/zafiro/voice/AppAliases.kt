package com.dremarc.zafiro.voice

object AppAliases {
    private val VARIANTS: Map<String, List<String>> = mapOf(
        "WhatsApp" to listOf(
            "whatsapp", "whatsap", "wasap", "wasapp", "wassap", "guasap", "guatsap", "uatsap", "watsap", "wats", "wats app",
            "whats app", "wasa", "wasup",
        ),
        "YouTube" to listOf("youtube", "yutub", "yutube", "you tube", "yu tub", "iutub", "yotube", "youtub", "utube", "u tube"),
        "Claude" to listOf("claude", "clod", "claud", "clode", "cloud", "cloude", "claude ai"),
        "Spotify" to listOf("spotify", "espotifai", "spotifay", "espotify", "spotifi", "spotifai", "es potify"),
        "Chrome" to listOf("chrome", "crom", "google chrome", "crome", "chrom"),
        "Maps" to listOf("maps", "mapas", "mapa", "google maps", "google mapas", "gugul maps"),
        "Gmail" to listOf("gmail", "jimail", "yimeil", "gimail", "g mail", "gemail"),
        "Instagram" to listOf("instagram", "insta", "instagran", "instragram"),
        "Facebook" to listOf("facebook", "feisbuk", "fesbuk", "feisbook", "face book"),
        "TikTok" to listOf("tiktok", "tik tok", "tic toc", "tictoc", "tik toc"),
        "Telegram" to listOf("telegram", "telegran"),
        "Netflix" to listOf("netflix", "netflis", "net flix"),
    )

    private val BY_VARIANT: Map<String, String> =
        VARIANTS.flatMap { (canonical, variants) -> variants.map { it to canonical } }.toMap()

    fun canonical(name: String): String? = BY_VARIANT[fold(name).trim().replace(Regex("\\s+"), " ")]

    fun isKnown(name: String): Boolean = canonical(name) != null
}
