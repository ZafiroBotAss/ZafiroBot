package com.dremarc.zafiro.data.voice

import com.dremarc.zafiro.voice.AiActionParser
import com.dremarc.zafiro.voice.MessageChannel
import com.dremarc.zafiro.voice.VoiceCommand
import com.dremarc.zafiro.voice.speaksPrivateText
import okhttp3.Request
import okio.Buffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class CloudTtsTest {

    private fun Request.text(): String = Buffer().also { body!!.writeTo(it) }.readUtf8()

    private fun gemini(mime: String, data: ByteArray): ByteArray =
        """{"candidates":[{"content":{"parts":[{"inlineData":{"mimeType":"$mime","data":"${Base64.getEncoder().encodeToString(data)}"}}]}}]}"""
            .toByteArray()

    private fun route(
        private: Boolean = false,
        allowPrivate: Boolean = false,
        hasKey: Boolean = true,
        online: Boolean = true,
        length: Int = 10,
        engine: TtsEngine = TtsEngine.GEMINI,
    ) = CloudTts.route(engine, private, allowPrivate, hasKey, online, length)

    @Test
    fun privateTextNeedsItsOwnSwitch() {
        assertEquals(TtsEngine.SYSTEM, route(private = true))
        assertEquals(TtsEngine.GEMINI, route(private = true, allowPrivate = true))
        assertEquals(TtsEngine.ELEVENLABS, route(engine = TtsEngine.ELEVENLABS))
        assertEquals(TtsEngine.SYSTEM, route(engine = TtsEngine.SYSTEM, allowPrivate = true))
    }

    @Test
    fun fallsBackWithoutKeyNetworkOrWithLongText() {
        assertEquals(TtsEngine.SYSTEM, route(hasKey = false))
        assertEquals(TtsEngine.SYSTEM, route(online = false))
        assertEquals(TtsEngine.SYSTEM, route(length = 0))
        assertEquals(TtsEngine.SYSTEM, route(length = CloudTts.MAX_CHARS + 1))
        assertEquals(TtsEngine.GEMINI, route(length = CloudTts.MAX_CHARS))
    }

    @Test
    fun messagesAndNotificationsArePrivate() {
        val message = VoiceCommand.SendMessage(MessageChannel.SMS, "Ana", "hola")
        assertTrue(message.speaksPrivateText())
        assertTrue(VoiceCommand.Call("Ana").speaksPrivateText())
        assertTrue(VoiceCommand.ReadNotifications.speaksPrivateText())
        assertTrue(VoiceCommand.ListReminders.speaksPrivateText())
        assertFalse(VoiceCommand.Reply("París").speaksPrivateText())
        val timer = VoiceCommand.SetTimer(60)
        assertFalse(VoiceCommand.ModMacro(AiActionParser.AI_PLAN, listOf(timer)).speaksPrivateText())
        assertTrue(VoiceCommand.ModMacro(AiActionParser.AI_PLAN, listOf(timer, message)).speaksPrivateText())
        assertTrue(VoiceCommand.ModMacro("otro", listOf(timer)).speaksPrivateText())
    }

    @Test
    fun buildsGeminiRequestWithKeyOnlyInHeader() {
        val request = GeminiTts.request("Di \"hola\"", "Kore", "es", "secreta")
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash-lite-tts:generateContent",
            request.url.toString(),
        )
        assertEquals("secreta", request.header("x-goog-api-key"))
        assertEquals(
            """{"contents":[{"role":"user","parts":[{"text":"${GeminiTts.STYLE}: Di \"hola\""}]}],"generationConfig":{"responseModalities":["AUDIO"],"speechConfig":{"voiceConfig":{"voice":"Kore"}}}}""",
            request.text(),
        )
    }

    @Test
    fun buildsElevenLabsRequest() {
        val request = ElevenLabsTts.request("hola", "abc", "pt-BR", "secreta")
        assertEquals("https://api.elevenlabs.io/v1/text-to-speech/abc?output_format=pcm_24000", request.url.toString())
        assertEquals("secreta", request.header("xi-api-key"))
        assertEquals("""{"text":"hola","model_id":"eleven_v4_turbo","language_code":"pt","voice_settings":{"stability":0.4,"similarity_boost":0.75,"style":0.3,"use_speaker_boost":true}}""", request.text())
    }

    @Test
    fun wrapsRawPcmInWavAndKeepsWav() {
        val pcm = ByteArray(100) { it.toByte() }
        val wav = GeminiTts.audio(gemini("audio/L16;codec=pcm;rate=16000", pcm))!!
        assertTrue(Wav.isWav(wav))
        assertEquals(144, wav.size)
        assertEquals(16_000, java.nio.ByteBuffer.wrap(wav).order(java.nio.ByteOrder.LITTLE_ENDIAN).getInt(24))
        assertArrayEquals(pcm, wav.copyOfRange(44, wav.size))
        assertArrayEquals(wav, GeminiTts.audio(gemini("audio/wav", wav)))
        assertArrayEquals(Wav.fromPcm(pcm, 24_000), ElevenLabsTts.audio(pcm))
    }

    @Test
    fun rejectsUnusableResponses() {
        assertNull(GeminiTts.audio("""{"error":{"code":429}}""".toByteArray()))
        assertNull(GeminiTts.audio("no es json".toByteArray()))
        assertNull(GeminiTts.audio(gemini("audio/ogg", ByteArray(8))))
        assertNull(GeminiTts.audio(gemini("audio/L16", ByteArray(0))))
        assertNull(ElevenLabsTts.audio(ByteArray(0)))
    }

    @Test
    fun geminiPrependsStyleOnlyInRequest() {
        val body = GeminiTts.request("Hola amigo", "Sulafat", "es-PE", "k").text()
        assertTrue(body.contains(GeminiTts.styled("Hola amigo")))
        assertTrue(GeminiTts.styled("Hola amigo").startsWith(GeminiTts.STYLE))
        assertTrue(GeminiTts.styled("Hola amigo").endsWith("Hola amigo"))
    }

    @Test
    fun elevenLabsSendsVoiceSettings() {
        val body = ElevenLabsTts.request("Hola", ElevenLabsTts.voices.first(), "es-PE", "k").text()
        assertTrue(body.contains("\"stability\":0.4"))
        assertTrue(body.contains("\"similarity_boost\":0.75"))
        assertTrue(body.contains("\"style\":0.3"))
        assertTrue(body.contains("\"use_speaker_boost\":true"))
    }
}
