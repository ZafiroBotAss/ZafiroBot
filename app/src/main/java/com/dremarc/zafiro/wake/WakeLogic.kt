package com.dremarc.zafiro.wake

import com.dremarc.zafiro.data.voice.AudioTuning
import com.dremarc.zafiro.voice.VoiceStatus
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.text.Normalizer
import kotlin.math.log10
import kotlin.math.sqrt

/**
 * Palabra de activación «Zafiro». Funciona en tres niveles, como un caño con un grifo pequeño:
 * 1. [com.dremarc.zafiro.data.voice.NearFieldGate]: casi gratis, solo deja pasar voz cercana sobre el ruido de fondo.
 * 2. Vosk con una gramática de pocas palabras: solo corre mientras el grifo está abierto.
 * 3. La conversación completa (panel de voz), que se cierra tras [WakeSpec.SILENCE_CLOSE_MS] sin voz.
 * Nada de esto sale del teléfono: el audio en reposo no va a internet ni a la IA.
 */
object WakeSpec {
    const val SAMPLE_RATE = 16_000
    const val FRAME_MS = 100
    const val FRAME_SAMPLES = SAMPLE_RATE * FRAME_MS / 1000

    /** Audio guardado de antes de abrir el grifo, para no perder el «Za» del principio. */
    const val PREROLL_FRAMES = AudioTuning.Wake.PREROLL_FRAMES

    /** Tope de escucha con Vosk por cada vez que se abre el grifo. */
    const val LISTEN_MAX_FRAMES = 30

    /** Segundos de silencio digital para avisar de que el micrófono no llega. */
    const val MUTED_SECONDS = 5

    /** Intentos de abrir el micrófono: otra parte puede tardar un momento en soltarlo. */
    const val MIC_RETRIES = 10

    /** Tras abrir el panel por voz: si no le hablas en estos milisegundos, vuelve a reposo. */
    const val SILENCE_CLOSE_MS = AudioTuning.Wake.SILENCE_CLOSE_MS

    /** Si el panel no llegó a abrirse (el sistema lo bloqueó), se vuelve a escuchar tras esto. */
    const val PANEL_GRACE_MS = 15_000L

    /**
     * Vosk solo puede responder con estas frases o «[unk]» (cualquier otra cosa). Las palabras que
     * suenan parecido («safari», «zafar»…) son señuelos: no despiertan nada, pero le dan a Vosk dónde
     * poner lo que no es «Zafiro». Sin ellas, con tan pocas opciones, un sonido parecido salía como «zafiro».
     */
    const val GRAMMAR = """["zafiro", "oye zafiro", "hola zafiro", "safari", "zafar", "sabía", "sabido", "zapato", "suspiro", "a fin", "así", "fíjate", "sabroso", "zafra", "[unk]"]"""

    const val WORD = "zafiro"
}

/** Volumen de un bloque de audio PCM de 16 bits en dB respecto al máximo (0 dB = saturado). */
fun rmsDb(samples: ShortArray, count: Int = samples.size): Float {
    if (count <= 0) return SILENT_DB
    var sum = 0.0
    for (i in 0 until count) {
        val s = samples[i].toDouble()
        sum += s * s
    }
    val rms = sqrt(sum / count)
    if (rms < 1.0) return SILENT_DB
    return (20 * log10(rms / Short.MAX_VALUE)).toFloat()
}

const val SILENT_DB = -96f

/**
 * Seguridad que Vosk da a la palabra «zafiro» en un resultado final (con setWords(true) cada palabra
 * trae su «conf», de 0 a 1). Devuelve la más alta, o null si el resultado no trae palabras.
 */
object WakeConfidence {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun of(raw: String?, word: String = WakeSpec.WORD): Float? {
        if (raw.isNullOrBlank()) return null
        val obj = runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return null
        val words = obj["result"] as? JsonArray ?: return null
        return words.mapNotNull { item ->
            val entry = item as? JsonObject ?: return@mapNotNull null
            val text = runCatching { entry["word"]?.jsonPrimitive?.content }.getOrNull() ?: return@mapNotNull null
            if (!WakeMatcher.matches(text) || text.lowercase().trim() != word) return@mapNotNull null
            runCatching { entry["conf"]?.jsonPrimitive?.floatOrNull }.getOrNull()
        }.maxOrNull()
    }

    /** Sin datos de seguridad no se bloquea: los demás filtros siguen en pie. */
    fun enough(conf: Float?, min: Float = AudioTuning.Wake.MIN_CONFIDENCE): Boolean = conf == null || conf >= min
}

/** ¿Lo que entendió Vosk contiene «Zafiro»? Sin mayúsculas ni tildes. */
object WakeMatcher {
    fun matches(text: String?): Boolean {
        if (text.isNullOrBlank()) return false
        val plain = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
        return plain.split(Regex("[^a-z]+")).any { it == WakeSpec.WORD }
    }
}

/**
 * Evita despertarse por un ruido parecido: con resultados parciales pide [needed] seguidos que
 * digan «Zafiro»; un resultado final que lo dice basta.
 */
class WakeConfirm(private val needed: Int = 2) {
    private var hits = 0

    fun partial(text: String?): Boolean {
        hits = if (WakeMatcher.matches(text)) hits + 1 else 0
        return hits >= needed
    }

    fun final(text: String?): Boolean {
        val ok = WakeMatcher.matches(text)
        hits = 0
        return ok
    }

    fun reset() {
        hits = 0
    }
}

/** Qué hace el panel de voz abierto con «Zafiro» según lo que está pasando. */
enum class HandsFreeStep { WAIT, LISTEN_AGAIN, CLOSE }

/**
 * Conversación abierta con «Zafiro». Por defecto ([keepGoing] falso) es una orden por vez: tras la
 * respuesta se cierra y Zafiro vuelve a esperar «Zafiro», así no toma como orden lo que dices a otra
 * persona. Con «Seguir conversando» encendido, tras cada respuesta vuelve a escuchar. En los dos
 * casos, si pasan [WakeSpec.SILENCE_CLOSE_MS] sin que digas nada, o el reconocedor no oyó voz, se cierra.
 */
object HandsFree {
    fun step(
        status: VoiceStatus,
        transcript: String,
        hasError: Boolean,
        pending: Boolean,
        quietForMs: Long,
        silenceMs: Long = WakeSpec.SILENCE_CLOSE_MS,
        keepGoing: Boolean = false,
    ): HandsFreeStep = when (status) {
        VoiceStatus.Listening ->
            if (transcript.isBlank() && quietForMs >= silenceMs) HandsFreeStep.CLOSE else HandsFreeStep.WAIT
        VoiceStatus.Thinking, VoiceStatus.Speaking -> HandsFreeStep.WAIT
        VoiceStatus.Error -> HandsFreeStep.CLOSE
        VoiceStatus.Idle -> when {
            hasError -> HandsFreeStep.CLOSE
            pending -> if (quietForMs >= silenceMs) HandsFreeStep.CLOSE else HandsFreeStep.WAIT
            keepGoing -> HandsFreeStep.LISTEN_AGAIN
            else -> HandsFreeStep.CLOSE
        }
    }
}

/**
 * Detecta que Android entrega silencio digital: todas las muestras a cero durante [neededSamples].
 * Pasa en Android 11+ si la escucha arrancó sin abrir la app, o con el micrófono bloqueado. Un
 * micrófono real siempre trae algo de ruido, aunque la habitación esté callada.
 */
class MutedMicDetector(private val neededSamples: Int = WakeSpec.SAMPLE_RATE * WakeSpec.MUTED_SECONDS) {
    private var zeros = 0

    /** El último bloque no traía ningún sonido, aunque todavía no sea para avisar. */
    val onlyZeros: Boolean get() = zeros > 0

    /** Añade un bloque y dice si el micrófono parece silenciado. */
    fun feed(samples: ShortArray, count: Int = samples.size, needed: Int = neededSamples): Boolean {
        for (i in 0 until count) {
            if (samples[i].toInt() != 0) {
                zeros = 0
                return false
            }
        }
        zeros = (zeros + count).coerceAtMost(maxOf(needed, neededSamples))
        return zeros >= needed
    }

    fun reset() {
        zeros = 0
    }
}

/** Motivo fijo de pausa. El dictado y la lectura en voz alta usan su propio objeto como motivo. */
enum class WakePause { PANEL }
