package com.dremarc.zafiro.ui

import androidx.compose.ui.graphics.Color
import com.dremarc.zafiro.domain.routing.ResponseMarks
import com.dremarc.zafiro.ui.chat.components.inlineMarkdown
import org.junit.Assert.assertEquals
import org.junit.Test

class MarkdownTest {
    private fun plain(text: String) = inlineMarkdown(text, Color.Gray).text

    @Test
    fun hidesUnderscoreItalicsButKeepsIdentifiers() {
        assertEquals("\n\nvía Groq", plain(ResponseMarks.via("Groq")))
        assertEquals("usa snake_case_aqui y __init__", plain("usa snake_case_aqui y __init__"))
        assertEquals("a _ b _ c", plain("a _ b _ c"))
        assertEquals("(nota)", plain("(_nota_)"))
    }
}
