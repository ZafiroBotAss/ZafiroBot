package com.dremarc.zafiro.data.youtube

import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class ResolvedVideo(val id: String, val title: String, val channel: String)

enum class LookupStep { CHANNEL, FEED, SEARCH }

enum class LookupProblem { NETWORK, BLOCKED, NOT_FOUND }

sealed interface VideoLookup {
    data class Found(val video: ResolvedVideo) : VideoLookup
    data class Failed(val step: LookupStep, val problem: LookupProblem) : VideoLookup
}

data class FetchedPage(val code: Int, val host: String, val body: String)

fun interface PageFetcher {
    @Throws(IOException::class)
    fun get(url: String, maxBytes: Int): FetchedPage
}

class OkHttpPageFetcher(client: OkHttpClient? = null) : PageFetcher {
    private val http = (client ?: OkHttpClient()).newBuilder()
        .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .writeTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .callTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .cookieJar(okhttp3.CookieJar.NO_COOKIES)
        .build()

    override fun get(url: String, maxBytes: Int): FetchedPage {
        val request = Request.Builder().url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept-Language", "en-US,en;q=0.8")
            .build()
        http.newCall(request).execute().use { response ->
            val body = response.body ?: return FetchedPage(response.code, response.request.url.host, "")
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            body.byteStream().use { stream ->
                while (out.size() < maxBytes) {
                    val n = stream.read(buffer, 0, minOf(buffer.size, maxBytes - out.size()))
                    if (n < 0) break
                    out.write(buffer, 0, n)
                }
            }
            return FetchedPage(response.code, response.request.url.host, out.toString(Charsets.UTF_8.name()))
        }
    }

    private companion object {
        const val TIMEOUT_SECONDS = 8L
        const val USER_AGENT =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36"
    }
}

class YouTubeResolver(private val fetcher: PageFetcher = OkHttpPageFetcher()) {

    fun latest(channel: String): VideoLookup {
        val channelId = when (val found = channelId(channel)) {
            is Step.Ok -> found.value
            is Step.Fail -> return VideoLookup.Failed(LookupStep.CHANNEL, found.problem)
        }
        val page = try {
            fetcher.get("https://www.youtube.com/feeds/videos.xml?channel_id=$channelId", FEED_MAX_BYTES)
        } catch (_: IOException) {
            return VideoLookup.Failed(LookupStep.FEED, LookupProblem.NETWORK)
        }
        if (isBlocked(page)) return VideoLookup.Failed(LookupStep.FEED, LookupProblem.BLOCKED)
        if (page.code != 200) return VideoLookup.Failed(LookupStep.FEED, LookupProblem.NOT_FOUND)
        val feed = YouTubeParsing.feed(page.body) ?: return VideoLookup.Failed(LookupStep.FEED, LookupProblem.NOT_FOUND)
        val video = YouTubeParsing.latest(feed)
        return VideoLookup.Found(ResolvedVideo(video.id, video.title, feed.channel.ifBlank { channel }))
    }

    fun search(query: String): VideoLookup {
        val page = try {
            fetcher.get(
                "https://www.youtube.com/results?search_query=${enc(query)}&sp=EgIQAQ%253D%253D",
                SEARCH_MAX_BYTES,
            )
        } catch (_: IOException) {
            return VideoLookup.Failed(LookupStep.SEARCH, LookupProblem.NETWORK)
        }
        if (isBlocked(page)) return VideoLookup.Failed(LookupStep.SEARCH, LookupProblem.BLOCKED)
        if (page.code != 200) return VideoLookup.Failed(LookupStep.SEARCH, LookupProblem.NOT_FOUND)
        val video = YouTubeParsing.firstSearchVideo(page.body)
            ?: return VideoLookup.Failed(LookupStep.SEARCH, LookupProblem.NOT_FOUND)
        return VideoLookup.Found(ResolvedVideo(video.id, video.title, video.channel))
    }

    private sealed interface Step {
        data class Ok(val value: String) : Step
        data class Fail(val problem: LookupProblem) : Step
    }

    private fun channelId(name: String): Step {
        var problem = LookupProblem.NOT_FOUND
        val handle = YouTubeParsing.handleCandidate(name)
        if (handle != null) {
            try {
                val page = fetcher.get("https://www.youtube.com/@$handle", PAGE_MAX_BYTES)
                if (isBlocked(page)) return Step.Fail(LookupProblem.BLOCKED)
                if (page.code == 200) YouTubeParsing.channelIdFromPage(page.body)?.let { return Step.Ok(it) }
            } catch (_: IOException) {
                problem = LookupProblem.NETWORK
            }
        }
        try {
            val page = fetcher.get(
                "https://www.youtube.com/results?search_query=${enc(name)}&sp=EgIQAg%253D%253D",
                SEARCH_MAX_BYTES,
            )
            if (isBlocked(page)) return Step.Fail(LookupProblem.BLOCKED)
            if (page.code == 200) YouTubeParsing.channelIdFromSearch(page.body)?.let { return Step.Ok(it) }
            problem = LookupProblem.NOT_FOUND
        } catch (_: IOException) {
            problem = LookupProblem.NETWORK
        }
        return Step.Fail(problem)
    }

    private fun isBlocked(page: FetchedPage): Boolean =
        page.host.startsWith("consent.") || page.code == 429 || page.code == 403

    private fun enc(text: String): String = URLEncoder.encode(text, "UTF-8")

    private companion object {
        const val PAGE_MAX_BYTES = 1_500_000
        const val SEARCH_MAX_BYTES = 3_000_000
        const val FEED_MAX_BYTES = 300_000
    }
}
