package com.dremarc.zafiro.wake

import com.dremarc.zafiro.data.voice.AudioTuning
import com.dremarc.zafiro.voice.VoiceStatus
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

    /** Vosk solo puede responder con estas frases o «[unk]» (cualquier otra cosa). */
    const val GRAMMAR = """["zafiro", "oye zafiro", "hola zafiro", "[unk]"]"""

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
 * Conversación manos libres: tras cada respuesta vuelve a escuchar; si pasan
 * [WakeSpec.SILENCE_CLOSE_MS] sin que digas nada, o el reconocedor no oyó voz, se cierra.
 */
object HandsFree {
    fun step(
        status: VoiceStatus,
        transcript: String,
        hasError: Boolean,
        pending: Boolean,
        quietForMs: Long,
        silenceMs: Long = WakeSpec.SILENCE_CLOSE_MS,
    ): HandsFreeStep = when (status) {
        VoiceStatus.Listening ->
            if (transcript.isBlank() && quietForMs >= silenceMs) HandsFreeStep.CLOSE else HandsFreeStep.WAIT
        VoiceStatus.Thinking, VoiceStatus.Speaking -> HandsFreeStep.WAIT
        VoiceStatus.Error -> HandsFreeStep.CLOSE
        VoiceStatus.Idle -> when {
            hasError -> HandsFreeStep.CLOSE
            pending -> if (quietForMs >= silenceMs) HandsFreeStep.CLOSE else HandsFreeStep.WAIT
            else -> HandsFreeStep.LISTEN_AGAIN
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
