package com.dremarc.zafiro.voice

import java.net.URI

object WebLinks {
    const val MAX_URL_LENGTH = 2048

    private val LABEL = """[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?"""
    private val DOMAIN = Regex("""^(?:$LABEL\.)+(?:[a-z]{2,24}|xn--[a-z0-9-]{2,59})$""")
    private val BARE = Regex("""^(?:https?://)?(?:$LABEL\.)+(?:[a-z]{2,24}|xn--[a-z0-9-]{2,59})(?::\d{1,5})?(?:[/?#]\S*)?$""")
    private val BLOCKED_SCHEMES = Regex(
        """^(?:javascript|intent|file|data|content|vbscript|about|blob|market|android-app|mailto|tel|sms|geo|ftp|view-source):""",
    )
    private val FILE_EXTENSIONS = setOf(
        "txt", "pdf", "jpg", "jpeg", "png", "gif", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "mp3", "mp4", "apk", "zip",
        "rar", "kt", "java", "py", "md", "json", "xml", "csv", "log", "sh", "exe", "webp", "wav", "mkv", "avi",
    )

    private val SITES: Map<String, String> = mapOf(
        "claude" to "https://claude.ai",
        "claude ai" to "https://claude.ai",
        "chatgpt" to "https://chatgpt.com",
        "chat gpt" to "https://chatgpt.com",
        "gemini" to "https://gemini.google.com",
        "copilot" to "https://copilot.microsoft.com",
        "perplexity" to "https://www.perplexity.ai",
        "youtube" to "https://www.youtube.com",
        "gmail" to "https://mail.google.com",
        "correo" to "https://mail.google.com",
        "github" to "https://github.com",
        "gitlab" to "https://gitlab.com",
        "google" to "https://www.google.com",
        "maps" to "https://maps.google.com",
        "google maps" to "https://maps.google.com",
        "wikipedia" to "https://www.wikipedia.org",
        "whatsapp web" to "https://web.whatsapp.com",
        "whatsapp" to "https://web.whatsapp.com",
        "netflix" to "https://www.netflix.com",
        "spotify" to "https://open.spotify.com",
        "twitter" to "https://x.com",
        "x" to "https://x.com",
        "instagram" to "https://www.instagram.com",
        "facebook" to "https://www.facebook.com",
        "reddit" to "https://www.reddit.com",
        "linkedin" to "https://www.linkedin.com",
        "canva" to "https://www.canva.com",
        "notion" to "https://www.notion.so",
        "drive" to "https://drive.google.com",
        "google drive" to "https://drive.google.com",
        "calendar" to "https://calendar.google.com",
        "calendario" to "https://calendar.google.com",
        "docs" to "https://docs.google.com",
        "amazon" to "https://www.amazon.com",
        "mercadolibre" to "https://www.mercadolibre.com",
        "mercado libre" to "https://www.mercadolibre.com",
        "tiktok" to "https://www.tiktok.com",
        "twitch" to "https://www.twitch.tv",
        "telegram" to "https://web.telegram.org",
        "discord" to "https://discord.com",
        "stackoverflow" to "https://stackoverflow.com",
        "stack overflow" to "https://stackoverflow.com",
        "outlook" to "https://outlook.live.com",
        "translate" to "https://translate.google.com",
        "traductor" to "https://translate.google.com",
    )

    private val FILLER = Regex(
        """^(?:(?:la|el|los|las|mi|my|the|a|o|le|l'|pagina|pagina web|web|sitio|sitio web|site|website|page|de|del|of|da|do|du|app|aplicacion)\s+)+""",
    )

    fun knownSite(name: String): String? {
        val key = fold(name).trim().replace(Regex("""\s+"""), " ").replace(FILLER, "").trim()
        return SITES[key]
    }

    fun looksLikeDomain(text: String): Boolean {
        val t = fold(text).trim()
        if (!BARE.matches(t)) return false
        val host = t.removePrefix("https://").removePrefix("http://").substringBefore('/').substringBefore('?').substringBefore('#').substringBefore(':')
        return host.substringAfterLast('.') !in FILE_EXTENSIONS
    }

    fun validate(raw: String?): String? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty() || text.length > MAX_URL_LENGTH) return null
        if (text.any { it.isWhitespace() || it.isISOControl() }) return null
        val lower = text.lowercase()
        val candidate = when {
            "://" in lower -> text
            BLOCKED_SCHEMES.containsMatchIn(lower) -> return null
            else -> "https://$text"
        }
        val uri = runCatching { URI(candidate) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme != "http" && scheme != "https") return null
        if (uri.userInfo != null) return null
        if (uri.port != -1 && uri.port !in 1..65535) return null
        val host = uri.host?.lowercase() ?: return null
        if (host.length > 253 || !DOMAIN.matches(host)) return null
        if (host.substringAfterLast('.') in FILE_EXTENSIONS) return null
        return uri.toASCIIString()
    }

    fun resolve(site: String): String? {
        val text = site.trim().trim { it in ".,!?¿¡\"'«» " }
        if (text.isEmpty()) return null
        if (looksLikeDomain(text)) return validate(text)
        return knownSite(text)?.let(::validate)
    }

    fun displayName(url: String): String =
        runCatching { URI(url).host }.getOrNull()?.removePrefix("www.").orEmpty().ifEmpty { url }
}

data class BrowserApp(val label: String, val packageName: String)

object BrowserMatch {
    private val FAMILIES: List<Pair<List<String>, List<String>>> = listOf(
        listOf("brave") to listOf("com.brave.browser", "com.brave.browser_beta", "com.brave.browser_nightly"),
        listOf("chrome", "google chrome") to listOf("com.android.chrome", "com.chrome.beta", "com.chrome.dev", "com.chrome.canary"),
        listOf("firefox", "mozilla") to listOf("org.mozilla.firefox", "org.mozilla.firefox_beta", "org.mozilla.fenix", "org.mozilla.focus"),
        listOf("edge", "microsoft edge") to listOf("com.microsoft.emmx"),
        listOf("opera") to listOf("com.opera.browser", "com.opera.mini.native", "com.opera.gx"),
        listOf("samsung", "samsung internet") to listOf("com.sec.android.app.sbrowser"),
        listOf("duckduckgo", "duck duck go") to listOf("com.duckduckgo.mobile.android"),
        listOf("vivaldi") to listOf("com.vivaldi.browser"),
    )

    val NAMES: List<String> = FAMILIES.flatMap { it.first }.sortedByDescending { it.length }

    fun pick(wanted: String, installed: List<BrowserApp>): BrowserApp? {
        val name = fold(wanted).trim()
        if (name.isEmpty()) return null
        val packages = FAMILIES.firstOrNull { name in it.first }?.second.orEmpty()
        packages.firstNotNullOfOrNull { pkg -> installed.firstOrNull { it.packageName == pkg } }?.let { return it }
        installed.firstOrNull { fold(it.label).trim() == name }?.let { return it }
        if (packages.isNotEmpty()) return null
        return bestApp(name, installed.map { it.label to it.packageName })?.let { (label, pkg) -> BrowserApp(label, pkg) }
    }
}
