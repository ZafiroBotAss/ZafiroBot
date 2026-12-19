package com.dremarc.zafiro.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebLinksTest {
    @Test fun validateAddsHttps() = assertEquals("https://claude.ai", WebLinks.validate("claude.ai"))
    @Test fun validateKeepsHttp() = assertEquals("http://example.com/a?b=1", WebLinks.validate("http://example.com/a?b=1"))
    @Test fun validateAllowsPort() = assertEquals("https://example.com:8080/x", WebLinks.validate("https://example.com:8080/x"))

    @Test fun validateRejectsDangerousSchemes() {
        listOf(
            "javascript:alert(1)", "JavaScript:alert(1)", "intent://x#Intent;scheme=http;end", "file:///sdcard/a.txt",
            "data:text/html,hi", "content://contacts/people", "ftp://example.com", "mailto:a@b.com", "tel:123",
        ).forEach { assertNull(it, WebLinks.validate(it)) }
    }

    @Test fun validateRejectsBadHosts() {
        listOf(
            "localhost", "http://localhost/x", "192.168.0.1", "http://10.0.0.1", "https://exa mple.com", "https://-a.com",
            "https://a..com", "https://user@evil.com", "https://google.com@evil.com", "https://example.c", "", "   ", "https://",
        ).forEach { assertNull(it, WebLinks.validate(it)) }
    }

    @Test fun validateRejectsLongUrls() = assertNull(WebLinks.validate("https://example.com/" + "a".repeat(2100)))
    @Test fun validateRejectsFileLikeNames() = assertNull(WebLinks.validate("notas.txt"))
    @Test fun validateRejectsNull() = assertNull(WebLinks.validate(null))

    @Test fun looksLikeDomain() {
        assertTrue(WebLinks.looksLikeDomain("github.com"))
        assertTrue(WebLinks.looksLikeDomain("www.youtube.com/watch?v=1"))
        assertTrue(WebLinks.looksLikeDomain("https://claude.ai"))
        assertFalse(WebLinks.looksLikeDomain("claude"))
        assertFalse(WebLinks.looksLikeDomain("notas.txt"))
        assertFalse(WebLinks.looksLikeDomain("hola mundo.com"))
    }

    @Test fun knownSites() {
        assertEquals("https://claude.ai", WebLinks.knownSite("Claude"))
        assertEquals("https://claude.ai", WebLinks.knownSite("la página de Claude"))
        assertEquals("https://web.whatsapp.com", WebLinks.knownSite("WhatsApp Web"))
        assertEquals("https://x.com", WebLinks.knownSite("twitter"))
        assertEquals("https://mail.google.com", WebLinks.knownSite("Gmail"))
        assertNull(WebLinks.knownSite("zzzdesconocido"))
    }

    @Test fun everyKnownSiteIsValid() {
        val names = listOf(
            "claude", "chatgpt", "gemini", "youtube", "gmail", "github", "google", "maps", "wikipedia", "whatsapp web", "netflix",
            "spotify", "twitter", "x", "instagram", "facebook", "reddit", "linkedin", "canva", "notion", "drive", "calendar", "amazon",
        )
        names.forEach { assertTrue(it, WebLinks.knownSite(it)?.let(WebLinks::validate) != null) }
    }

    @Test fun resolve() {
        assertEquals("https://github.com", WebLinks.resolve("github.com"))
        assertEquals("https://claude.ai", WebLinks.resolve("Claude"))
        assertNull(WebLinks.resolve("mi tienda favorita"))
        assertNull(WebLinks.resolve(""))
    }

    @Test fun displayName() = assertEquals("youtube.com", WebLinks.displayName("https://www.youtube.com/watch"))

    private val installed = listOf(
        BrowserApp("Brave", "com.brave.browser"),
        BrowserApp("Chrome", "com.android.chrome"),
        BrowserApp("Firefox", "org.mozilla.firefox"),
    )

    @Test fun browserByAliasPackage() = assertEquals("com.brave.browser", BrowserMatch.pick("Brave", installed)?.packageName)
    @Test fun browserByLabelCaseInsensitive() = assertEquals("com.android.chrome", BrowserMatch.pick("chrome", installed)?.packageName)
    @Test fun browserMissing() = assertNull(BrowserMatch.pick("opera", installed))
    @Test fun browserBlank() = assertNull(BrowserMatch.pick(" ", installed))
    @Test fun browserNameEdgeMapsToEmmx() =
        assertEquals("com.microsoft.emmx", BrowserMatch.pick("Edge", installed + BrowserApp("Edge", "com.microsoft.emmx"))?.packageName)
    @Test fun browserFuzzyLabelForUnknownFamily() =
        assertEquals("org.x.kiwi", BrowserMatch.pick("kiwi", installed + BrowserApp("Kiwi Browser", "org.x.kiwi"))?.packageName)
}
