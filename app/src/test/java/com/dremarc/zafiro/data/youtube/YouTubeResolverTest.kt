package com.dremarc.zafiro.data.youtube

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class YouTubeResolverTest {
    private val feedXml = """<?xml version="1.0"?><feed><title>Canal &amp; Co</title>
        <author><name>Canal &amp; Co</name><uri>x</uri></author>
        <entry><yt:videoId>AAAAAAAAAAA</yt:videoId><title>Short &quot;uno&quot;</title>
        <link rel="alternate" href="https://www.youtube.com/shorts/AAAAAAAAAAA"/><author><name>Canal &amp; Co</name></author></entry>
        <entry><yt:videoId>bbbbbbbbbb-</yt:videoId><title>Video largo &#39;dos&#39;</title>
        <link rel="alternate" href="https://www.youtube.com/watch?v=bbbbbbbbbb-"/><author><name>Canal &amp; Co</name></author></entry></feed>"""
    private val channelId = "UC" + "a".repeat(22)

    @Test fun validatesIds() {
        assertTrue(YouTubeParsing.isVideoId("dQw4w9WgXcQ"))
        assertFalse(YouTubeParsing.isVideoId("dQw4w9WgXc"))
        assertFalse(YouTubeParsing.isVideoId("dQw4w9WgXc!"))
        assertFalse(YouTubeParsing.isVideoId("dQw4w9WgXcQ&x=1"))
    }

    @Test fun handleCandidates() {
        assertEquals("mrbeast", YouTubeParsing.handleCandidate("MrBeast"))
        assertEquals("mrbeast", YouTubeParsing.handleCandidate("@MrBeast"))
        assertNull(YouTubeParsing.handleCandidate("Mister Beast"))
        assertEquals("ibai", YouTubeParsing.handleCandidate("Ibái"))
        assertNull(YouTubeParsing.handleCandidate("ab"))
        assertNull(YouTubeParsing.handleCandidate("a/b?c"))
    }

    @Test fun feedParsesAndPrefersNonShort() {
        val feed = YouTubeParsing.feed(feedXml)!!
        assertEquals("Canal & Co", feed.channel)
        assertEquals(2, feed.videos.size)
        assertTrue(feed.videos[0].isShort)
        val latest = YouTubeParsing.latest(feed)
        assertEquals("bbbbbbbbbb-", latest.id)
        assertEquals("Video largo 'dos'", latest.title)
    }

    @Test fun feedRejectsGarbageAndBadIds() {
        assertNull(YouTubeParsing.feed("<html>consent</html>"))
        assertNull(YouTubeParsing.feed("<feed><entry><yt:videoId>x&y</yt:videoId></entry></feed>"))
    }

    @Test fun channelIdFromPage() {
        val html = """<link rel="alternate" type="application/rss+xml" title="RSS" href="https://www.youtube.com/feeds/videos.xml?channel_id=$channelId">"""
        assertEquals(channelId, YouTubeParsing.channelIdFromPage(html))
        assertEquals(channelId, YouTubeParsing.channelIdFromPage("""{"externalId":"$channelId"}"""))
        assertNull(YouTubeParsing.channelIdFromPage("<html></html>"))
    }

    @Test fun searchParsing() {
        assertEquals(channelId, YouTubeParsing.channelIdFromSearch("""{"channelRenderer":{"channelId":"$channelId","title":{}}}"""))
        val html = """{"videoRenderer":{"videoId":"dQw4w9WgXcQ","thumbnail":{},"title":{"runs":[{"text":"Hola \"mundo\" & más"}]},""" +
            """"ownerText":{"runs":[{"text":"Un Canal"}]}}}"""
        val video = YouTubeParsing.firstSearchVideo(html)!!
        assertEquals("dQw4w9WgXcQ", video.id)
        assertEquals("Hola \"mundo\" & más", video.title)
        assertEquals("Un Canal", video.channel)
        assertNull(YouTubeParsing.firstSearchVideo("""{"videoRenderer":{"videoId":"short"}}"""))
    }

    private class Fake(val pages: Map<String, FetchedPage>, val log: MutableList<String> = mutableListOf()) : PageFetcher {
        override fun get(url: String, maxBytes: Int): FetchedPage {
            log += url
            val key = pages.keys.firstOrNull { url.contains(it) } ?: throw IOException("sin red")
            return pages.getValue(key)
        }
    }

    private fun ok(body: String, host: String = "www.youtube.com") = FetchedPage(200, host, body)

    @Test fun latestViaHandleThenFeed() {
        val fake = Fake(
            mapOf(
                "/@mrbeast" to ok("""<link type="application/rss+xml" href="x?channel_id=$channelId">"""),
                "feeds/videos.xml" to ok(feedXml),
            ),
        )
        val result = YouTubeResolver(fake).latest("MrBeast") as VideoLookup.Found
        assertEquals("bbbbbbbbbb-", result.video.id)
        assertEquals("Canal & Co", result.video.channel)
    }

    @Test fun latestFallsBackToSearchWhenHandleMissing() {
        val fake = Fake(
            mapOf(
                "/@" to FetchedPage(404, "www.youtube.com", ""),
                "results?" to ok("""{"channelRenderer":{"channelId":"$channelId"}}"""),
                "feeds/videos.xml" to ok(feedXml),
            ),
        )
        assertTrue(YouTubeResolver(fake).latest("Mister Beast") is VideoLookup.Found)
    }

    @Test fun consentIsReportedAsBlockedAtChannelStep() {
        val fake = Fake(mapOf("/@" to FetchedPage(200, "consent.youtube.com", "<html>")))
        assertEquals(
            VideoLookup.Failed(LookupStep.CHANNEL, LookupProblem.BLOCKED),
            YouTubeResolver(fake).latest("MrBeast"),
        )
    }

    @Test fun networkFailureIsReported() {
        assertEquals(
            VideoLookup.Failed(LookupStep.CHANNEL, LookupProblem.NETWORK),
            YouTubeResolver(Fake(emptyMap())).latest("MrBeast"),
        )
        assertEquals(
            VideoLookup.Failed(LookupStep.SEARCH, LookupProblem.NETWORK),
            YouTubeResolver(Fake(emptyMap())).search("algo"),
        )
    }

    @Test fun searchFindsFirstVideo() {
        val fake = Fake(mapOf("results?" to ok("""{"videoRenderer":{"videoId":"dQw4w9WgXcQ","title":{"runs":[{"text":"T"}]}}}""")))
        val result = YouTubeResolver(fake).search("mrbeast isla") as VideoLookup.Found
        assertEquals("dQw4w9WgXcQ", result.video.id)
        assertTrue(fake.log.single().contains("search_query=mrbeast+isla"))
    }
}
