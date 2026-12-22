package com.dremarc.zafiro.data.voice

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64

/** Quién pone la voz. [SYSTEM] es el motor del teléfono; [LOCAL], el complemento sin conexión. */
enum class TtsEngine { SYSTEM, GEMINI, ELEVENLABS, LOCAL;

    val cloud: Boolean get() = this == GEMINI || this == ELEVENLABS
}

/** Proveedor de voz en la nube: solo arma la petición y lee la respuesta, sin Android. */
interface CloudTtsProvider {
    /** Identificadores de voz ofrecidos; el primero es el predeterminado. */
    val voices: List<String>

    fun request(text: String, voice: String, language: String, key: String): Request

    /** Audio en WAV a partir de la respuesta, o null si no trae audio utilizable. */
    fun audio(body: ByteArray): ByteArray?
}

object CloudTts {
    /** Un texto más largo se lee con la voz del teléfono: tardaría demasiado y gastaría cuota. */
    const val MAX_CHARS = 800

    fun provider(engine: TtsEngine): CloudTtsProvider? = when (engine) {
        TtsEngine.SYSTEM, TtsEngine.LOCAL -> null
        TtsEngine.GEMINI -> GeminiTts
        TtsEngine.ELEVENLABS -> ElevenLabsTts
    }

    /** Única puerta hacia la nube: ante cualquier duda, la voz del teléfono. */
    fun route(
        engine: TtsEngine,
        private: Boolean,
        allowPrivate: Boolean,
        hasKey: Boolean,
        online: Boolean,
        length: Int,
    ): TtsEngine = when {
        private && !allowPrivate -> TtsEngine.SYSTEM
        !hasKey || !online || length !in 1..MAX_CHARS -> TtsEngine.SYSTEM
        else -> engine
    }
}

private val JSON_TYPE = "application/json".toMediaType()

/** https://ai.google.dev/gemini-api/docs/speech-generation (generateContent). */
object GeminiTts : CloudTtsProvider {
    const val MODEL = "gemini-3.8-flash-lite-tts"
    private const val URL = "https://generativelanguage.googleapis.com/v1beta/models/$MODEL:generateContent"
    private const val DEFAULT_SAMPLE_RATE = 24_000
    const val STYLE = "Dilo con calidez, con ritmo natural y pausas breves"

    fun styled(text: String): String = "$STYLE: $text"

    override val voices = listOf("Sulafat", "Achird", "Vindemiatrix", "Achernar", "Aoede", "Puck", "Charon", "Kore")

    override fun request(text: String, voice: String, language: String, key: String): Request {
        val body = buildJsonObject {
            putJsonArray("contents") {
                addJsonObject {
                    put("role", "user")
                    putJsonArray("parts") { addJsonObject { put("text", styled(text)) } }
                }
            }
            putJsonObject("generationConfig") {
                putJsonArray("responseModalities") { add("AUDIO") }
                putJsonObject("speechConfig") { putJsonObject("voiceConfig") { put("voice", voice) } }
            }
        }
        return Request.Builder()
            .url(URL)
            .header("x-goog-api-key", key)
            .post(body.toString().toRequestBody(JSON_TYPE))
            .build()
    }

    override fun audio(body: ByteArray): ByteArray? = runCatching {
        val parts = Json.parseToJsonElement(body.decodeToString()).jsonObject["candidates"]!!.jsonArray[0]
            .jsonObject["content"]!!.jsonObject["parts"] as JsonArray
        val inline = parts.firstNotNullOf { (it as JsonObject)["inlineData"] as? JsonObject }
        val mime = inline["mimeType"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase()
        val data = Base64.getDecoder().decode(inline["data"]!!.jsonPrimitive.content)
        when {
            data.isEmpty() -> null
            Wav.isWav(data) -> data
            // PCM sin cabecera (audio/L16;rate=24000). Otros formatos no se saben reproducir.
            mime.startsWith("audio/l16") || mime.startsWith("audio/pcm") ->
                Wav.fromPcm(data, Regex("rate=(\\d+)").find(mime)?.groupValues?.get(1)?.toInt() ?: DEFAULT_SAMPLE_RATE)
            else -> null
        }
    }.getOrNull()
}

/** https://elevenlabs.io/docs/api-reference/text-to-speech/convert, con las voces «premade». */
object ElevenLabsTts : CloudTtsProvider {
    const val MODEL = "eleven_v4_turbo"
    private const val SAMPLE_RATE = 24_000
    const val STABILITY = AudioTuning.Eleven.STABILITY
    const val SIMILARITY_BOOST = AudioTuning.Eleven.SIMILARITY_BOOST
    const val STYLE = AudioTuning.Eleven.STYLE
    const val SPEAKER_BOOST = AudioTuning.Eleven.SPEAKER_BOOST

    /** id a nombre, tal como los publica GET https://api.elevenlabs.io/v1/voices. */
    val names = linkedMapOf(
        "EXAVITQu4vr4xnSDxMaL" to "Sarah",
        "XrExE9yKIg1WjnnlVkGX" to "Matilda",
        "Xb7hH8MSUJpSbSDYk0k2" to "Alice",
        "JBFqnCBsd6RMkjVDRZzb" to "George",
        "nPczCjzI2devNBz1zQrb" to "Brian",
    )

    override val voices = names.keys.toList()

    override fun request(text: String, voice: String, language: String, key: String): Request {
        val url = "https://api.elevenlabs.io/v1/text-to-speech".toHttpUrl().newBuilder()
            .addPathSegment(voice)
            .addQueryParameter("output_format", "pcm_$SAMPLE_RATE")
            .build()
        val body = buildJsonObject {
            put("text", text)
            put("model_id", MODEL)
            put("language_code", language.substringBefore('-').lowercase())
            putJsonObject("voice_settings") {
                put("stability", STABILITY)
                put("similarity_boost", SIMILARITY_BOOST)
                put("style", STYLE)
                put("use_speaker_boost", SPEAKER_BOOST)
            }
        }
        return Request.Builder()
            .url(url)
            .header("xi-api-key", key)
            .post(body.toString().toRequestBody(JSON_TYPE))
            .build()
    }

    override fun audio(body: ByteArray): ByteArray? =
        if (body.size < 2) null else Wav.fromPcm(body, SAMPLE_RATE)
}

/** PCM de 16 bits, mono y little-endian, que es lo que devuelven los dos proveedores. */
object Wav {
    private const val HEADER = 44

    fun isWav(data: ByteArray): Boolean =
        data.size > HEADER && data.decodeToString(0, 4) == "RIFF" && data.decodeToString(8, 12) == "WAVE"

    fun fromPcm(pcm: ByteArray, sampleRate: Int): ByteArray =
        ByteBuffer.allocate(HEADER + pcm.size).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray())
            putInt(HEADER - 8 + pcm.size)
            put("WAVEfmt ".toByteArray())
            putInt(16)
            putShort(1)
            putShort(1)
            putInt(sampleRate)
            putInt(sampleRate * 2)
            putShort(2)
            putShort(16)
            put("data".toByteArray())
            putInt(pcm.size)
            put(pcm)
        }.array()
}
