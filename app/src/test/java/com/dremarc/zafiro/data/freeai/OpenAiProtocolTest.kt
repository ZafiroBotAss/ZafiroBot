package com.dremarc.zafiro.data.freeai

import org.junit.Assert.assertFalse
import com.dremarc.zafiro.domain.model.Attachment
import com.dremarc.zafiro.domain.model.ChatMessage
import com.dremarc.zafiro.domain.model.Role
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenAiProtocolTest {

    @Test
    fun sseJoinsDataLinesUntilBlankLine() {
        val sse = SseEventParser()
        assertNull(sse.feed("event: message"))
        assertNull(sse.feed("data: uno"))
        assertNull(sse.feed("data:dos"))
        assertEquals("uno\ndos", sse.feed(""))
        assertNull(sse.feed(""))
    }

    @Test
    fun sseIgnoresCommentsAndFlushesAtEnd() {
        val sse = SseEventParser()
        assertNull(sse.feed(": keep-alive"))
        assertNull(sse.feed("data: [DONE]"))
        assertEquals("[DONE]", sse.finish())
        assertNull(sse.finish())
    }

    @Test
    fun textChunkIsExtracted() {
        val chunk = """{"choices":[{"index":0,"delta":{"content":"Hola"}}]}"""
        assertEquals(OpenAiChunk.Text("Hola"), OpenAiChunkParser.parse(chunk))
    }

    @Test
    fun roleOnlyChunkIsEmptyAndFinishChunkKeepsReason() {
        assertEquals(
            OpenAiChunk.Empty,
            OpenAiChunkParser.parse("""{"choices":[{"delta":{"role":"assistant"}}]}"""),
        )
        assertEquals(
            OpenAiChunk.Finish("stop"),
            OpenAiChunkParser.parse("""{"choices":[{"delta":{"content":null},"finish_reason":"stop"}]}"""),
        )
    }

    @Test
    fun doneMarkerEndsStream() {
        assertEquals(OpenAiChunk.Done, OpenAiChunkParser.parse("[DONE]"))
    }

    @Test
    fun errorObjectBecomesError() {
        val chunk = """{"error":{"message":"Rate limit reached","type":"rate_limit"}}"""
        assertEquals(OpenAiChunk.Error("Rate limit reached"), OpenAiChunkParser.parse(chunk))
    }

    @Test
    fun garbageIsIgnored() {
        assertEquals(OpenAiChunk.Empty, OpenAiChunkParser.parse("no es json"))
    }

    @Test
    fun requestPutsSystemPromptHistoryAndTextFilesLast() {
        val history = listOf(
            ChatMessage(1L, "c", Role.USER, "hola", 0L),
            ChatMessage(2L, "c", Role.ASSISTANT, "¿qué tal?", 0L),
        )
        val body = OpenAiRequestBuilder.build(
            model = "modelo-x",
            systemPrompt = "Sé breve",
            history = history,
            userText = "resume",
            attachments = listOf(Attachment.Text("n.txt", "contenido")),
        )
        assertEquals("modelo-x", body["model"]!!.jsonPrimitive.content)
        assertTrue(body["stream"]!!.jsonPrimitive.boolean)
        val messages = body["messages"]!!.jsonArray
        assertEquals(4, messages.size)
        assertEquals("system", messages[0].jsonObject["role"]!!.jsonPrimitive.content)
        assertEquals("assistant", messages[2].jsonObject["role"]!!.jsonPrimitive.content)
        val last = messages[3].jsonObject["content"]!!.jsonPrimitive.content
        assertTrue(last.startsWith("Contenido del archivo \"n.txt\""))
        assertTrue(last.endsWith("resume"))
    }

    @Test
    fun thinkingOnlyWhenAskedAndReasoningIsNotShown() {
        val plain = OpenAiRequestBuilder.build("m", "", emptyList(), "hola", emptyList())
        assertFalse("chat_template_kwargs" in plain)
        val thinking = OpenAiRequestBuilder.build("m", "", emptyList(), "hola", emptyList(), thinking = true)
        assertEquals("""{"enable_thinking":true}""", thinking["chat_template_kwargs"].toString())
        val reasoning = """{"choices":[{"delta":{"reasoning_content":"pienso"}}]}"""
        assertEquals(OpenAiChunk.Empty, OpenAiChunkParser.parse(reasoning))
    }
}
