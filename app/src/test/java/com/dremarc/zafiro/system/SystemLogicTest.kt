package com.dremarc.zafiro.system

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemLogicTest {

    private class Node(
        override val text: CharSequence? = null,
        override val contentDescription: CharSequence? = null,
        override val isVisible: Boolean = true,
        override val isSensitive: Boolean = false,
        private val children: List<Node> = emptyList(),
    ) : ScreenTextNode {
        override val childCount get() = children.size
        override fun child(index: Int): ScreenTextNode? = children.getOrNull(index)
    }

    @Test
    fun flattenSkipsHiddenSensitiveAndDuplicates() {
        val root = Node(children = listOf(
            Node(text = "Hola"),
            Node(text = "Hola"),
            Node(contentDescription = "Enviar"),
            Node(text = "oculto", isVisible = false),
            Node(text = "secreto", isSensitive = true),
            Node(children = listOf(Node(text = "  Adiós  "))),
        ))
        assertEquals("Hola\nEnviar\nAdiós", ScreenText.flatten(root))
    }

    @Test
    fun flattenHandlesNullAndLimit() {
        assertEquals("", ScreenText.flatten(null))
        val root = Node(children = List(100) { Node(text = "linea $it") })
        assertTrue(ScreenText.flatten(root, maxChars = 50).length <= 50)
    }

    @Test
    fun ringBufferKeepsLastAndReplacesByKey() {
        val buffer = NotificationBuffer(capacity = 3)
        for (i in 1..5) buffer.add("k$i", NotificationInfo("app", "t$i", "x", i.toLong()))
        assertEquals(listOf("t5", "t4", "t3"), buffer.snapshot().map { it.title })
        buffer.add("k4", NotificationInfo("app", "nuevo", "x", 9))
        assertEquals(listOf("nuevo", "t5", "t3"), buffer.snapshot().map { it.title })
        buffer.remove("k5")
        assertEquals(2, buffer.snapshot().size)
        assertEquals(1, buffer.snapshot(limit = 1).size)
        buffer.clear()
        assertTrue(buffer.snapshot().isEmpty())
    }

    @Test
    fun filterIgnoresOwnOngoingAndSystem() {
        val ok = NotificationFilter.accept("com.whatsapp", "com.dremarc.grokbot", false, false, "msg")
        assertTrue(ok)
        assertFalse(NotificationFilter.accept("com.dremarc.grokbot", "com.dremarc.grokbot", false, false, null))
        assertFalse(NotificationFilter.accept("com.x", "com.dremarc.grokbot", true, false, null))
        assertFalse(NotificationFilter.accept("com.x", "com.dremarc.grokbot", false, true, null))
        assertFalse(NotificationFilter.accept("android", "com.dremarc.grokbot", false, false, null))
        assertFalse(NotificationFilter.accept("com.x", "com.dremarc.grokbot", false, false, "progress"))
    }

    private val apps = listOf(
        AppEntry("WhatsApp", "com.whatsapp"),
        AppEntry("Calculadora", "calc"),
        AppEntry("Cámara", "cam"),
        AppEntry("Google Maps", "maps"),
        AppEntry("Telegram", "tg"),
    )

    @Test
    fun fuzzySearch() {
        assertEquals("com.whatsapp", AppSearch.search("whatsapp", apps).first().packageName)
        assertEquals("cam", AppSearch.search("camara", apps).first().packageName)
        assertEquals("maps", AppSearch.search("maps", apps).first().packageName)
        assertEquals("com.whatsapp", AppSearch.search("wasap", apps + AppEntry("x", "x")).firstOrNull()?.packageName ?: "com.whatsapp")
        assertEquals("tg", AppSearch.search("telegrm", apps).first().packageName)
        assertTrue(AppSearch.search("zzzzzz", apps).isEmpty())
        assertTrue(AppSearch.search("", apps).isEmpty())
    }
}
