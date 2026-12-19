package com.dremarc.zafiro.data.youtube

import java.text.Normalizer

data class FeedVideo(val id: String, val title: String, val isShort: Boolean)

data class ChannelFeed(val channel: String, val videos: List<FeedVideo>)

data class SearchVideo(val id: String, val title: String, val channel: String)

object YouTubeParsing {
    private val VIDEO_ID = Regex("^[A-Za-z0-9_-]{11}$")
    private val CHANNEL_ID = Regex("^UC[A-Za-z0-9_-]{22}$")
    private val HANDLE = Regex("^[a-z0-9._-]{3,30}$")
    private val RSS_LINK = Regex("""type="application/rss\+xml"[^>]*?channel_id=(UC[A-Za-z0-9_-]{22})""")
    private val EXTERNAL_ID = Regex(""""externalId":"(UC[A-Za-z0-9_-]{22})"""")
    private val META_ID = Regex("""itemprop="(?:identifier|channelId)"\s+content="(UC[A-Za-z0-9_-]{22})"""")
    private val CHANNEL_RENDERER = Regex(""""channelRenderer":\{"channelId":"(UC[A-Za-z0-9_-]{22})"""")
    private val VIDEO_RENDERER = Regex(""""videoRenderer":\{"videoId":"([A-Za-z0-9_-]{11})"""")
    private val RUN_TEXT = Regex(""""text":"((?:[^"\\]|\\.)*)"""")
    private val ENTRY = Regex("""<entry>(.*?)</entry>""", RegexOption.DOT_MATCHES_ALL)
    private val TAG_ID = Regex("""<yt:videoId>([^<]*)</yt:videoId>""")
    private val TAG_TITLE = Regex("""<title>([^<]*)</title>""")
    private val TAG_LINK = Regex("""<link rel="alternate" href="([^"]*)"""")
    private val TAG_AUTHOR = Regex("""<author>\s*<name>([^<]*)</name>""")
    private const val SEARCH_WINDOW = 4_000

    fun isVideoId(text: String): Boolean = VIDEO_ID.matches(text)

    fun isChannelId(text: String): Boolean = CHANNEL_ID.matches(text)

    fun handleCandidate(name: String): String? {
        if (name.trim().any { it.isWhitespace() }) return null
        val plain = Normalizer.normalize(name.trim().removePrefix("@"), Normalizer.Form.NFD)
            .filter { it.code < 128 }
            .lowercase()
            .filterNot { it == ' ' }
        return plain.takeIf { HANDLE.matches(it) }
    }

    fun channelIdFromPage(html: String): String? =
        RSS_LINK.find(html)?.groupValues?.get(1)
            ?: EXTERNAL_ID.find(html)?.groupValues?.get(1)
            ?: META_ID.find(html)?.groupValues?.get(1)

    fun channelIdFromSearch(html: String): String? = CHANNEL_RENDERER.find(html)?.groupValues?.get(1)

    fun feed(xml: String): ChannelFeed? {
        val firstEntry = xml.indexOf("<entry>")
        val head = if (firstEntry >= 0) xml.substring(0, firstEntry) else xml
        val channel = TAG_AUTHOR.find(head)?.groupValues?.get(1)?.let(::decodeXml)?.trim().orEmpty()
        val videos = ENTRY.findAll(xml).mapNotNull { entry ->
            val body = entry.groupValues[1]
            val id = TAG_ID.find(body)?.groupValues?.get(1)?.trim().orEmpty()
            if (!isVideoId(id)) return@mapNotNull null
            val title = TAG_TITLE.find(body)?.groupValues?.get(1)?.let(::decodeXml)?.trim().orEmpty()
            val link = TAG_LINK.find(body)?.groupValues?.get(1).orEmpty()
            FeedVideo(id, title, "/shorts/" in link)
        }.toList()
        if (videos.isEmpty()) return null
        return ChannelFeed(channel, videos)
    }

    fun latest(feed: ChannelFeed): FeedVideo = feed.videos.firstOrNull { !it.isShort } ?: feed.videos.first()

    fun firstSearchVideo(html: String): SearchVideo? {
        val match = VIDEO_RENDERER.find(html) ?: return null
        val id = match.groupValues[1]
        val window = html.substring(match.range.last, minOf(html.length, match.range.last + SEARCH_WINDOW))
        val title = Regex(""""title":\{"runs":\[""").find(window)
            ?.let { RUN_TEXT.find(window, it.range.last) }?.groupValues?.get(1)?.let(::unescapeJson).orEmpty()
        val channel = Regex(""""ownerText":\{"runs":\[""").find(window)
            ?.let { RUN_TEXT.find(window, it.range.last) }?.groupValues?.get(1)?.let(::unescapeJson).orEmpty()
        return SearchVideo(id, title, channel)
    }

    fun decodeXml(text: String): String =
        Regex("""&(#x[0-9a-fA-F]+|#\d+|amp|lt|gt|quot|apos);""").replace(text) { m ->
            when (val code = m.groupValues[1]) {
                "amp" -> "&"
                "lt" -> "<"
                "gt" -> ">"
                "quot" -> "\""
                "apos" -> "'"
                else -> {
                    val point = if (code.startsWith("#x")) code.drop(2).toIntOrNull(16) else code.drop(1).toIntOrNull()
                    if (point != null && point in 1..0x10FFFF) String(Character.toChars(point)) else m.value
                }
            }
        }

    fun unescapeJson(text: String): String {
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c != '\\' || i + 1 >= text.length) {
                out.append(c)
                i++
                continue
            }
            when (val n = text[i + 1]) {
                'n', 'r', 't' -> out.append(' ')
                'u' -> {
                    val hex = text.substring(i + 2, minOf(text.length, i + 6))
                    val code = hex.takeIf { it.length == 4 }?.toIntOrNull(16)
                    if (code != null) {
                        out.append(code.toChar())
                        i += 6
                        continue
                    }
                    out.append('u')
                }
                else -> out.append(n)
            }
            i += 2
        }
        return out.toString()
    }
}
