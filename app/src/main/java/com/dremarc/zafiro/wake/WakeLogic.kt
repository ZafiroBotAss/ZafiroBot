package com.dremarc.zafiro.wake

import com.dremarc.zafiro.voice.VoiceStatus
import java.text.Normalizer
import kotlin.math.log10
import kotlin.math.sqrt

/**
 * Palabra de activación «Zafiro». Funciona en tres niveles, como un caño con un grifo pequeño:
 * 1. [EnergyGate]: casi gratis, solo mira si hay sonido más fuerte que el ruido de fondo.
 * 2. Vosk con una gramática de pocas palabras: solo corre mientras el grifo está abierto.
 * 3. La conversación completa (panel de voz), que se cierra tras [WakeSpec.SILENCE_CLOSE_MS] sin voz.
 * Nada de esto sale del teléfono: el audio en reposo no va a internet ni a la IA.
 */
object WakeSpec {
    const val SAMPLE_RATE = 16_000
    const val FRAME_MS = 100
    const val FRAME_SAMPLES = SAMPLE_RATE * FRAME_MS / 1000

    /** Audio guardado de antes de abrir el grifo, para no perder el «Za» del principio. */
    const val PREROLL_FRAMES = 6

    /** Tope de escucha con Vosk por cada vez que se abre el grifo. */
    const val LISTEN_MAX_FRAMES = 30

    /** Segundos de silencio digital para avisar de que el micrófono no llega. */
    const val MUTED_SECONDS = 5

    /** Intentos de abrir el micrófono: otra parte puede tardar un momento en soltarlo. */
    const val MIC_RETRIES = 10

    /** Tras abrir el panel por voz: si no le hablas en estos milisegundos, vuelve a reposo. */
    const val SILENCE_CLOSE_MS = 5_000L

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

/**
 * El grifo pequeño: se abre cuando el sonido supera el ruido de fondo durante [openFrames]
 * bloques seguidos, y se cierra tras [closeFrames] bloques en calma. El ruido de fondo se aprende
 * solo mientras está cerrado, así un ventilador o la calle no lo dejan abierto todo el rato.
 */
class EnergyGate(
    private val marginDb: Float = 10f,
    private val minDb: Float = -50f,
    private val openFrames: Int = 2,
    private val closeFrames: Int = 8,
    private val learnRate: Float = 0.05f,
) {
    var noiseFloorDb: Float = -60f
        private set
    var isOpen: Boolean = false
        private set
    private var loud = 0
    private var quiet = 0
    private var primed = false

    /** Añade el volumen de un bloque y dice si el grifo queda abierto. */
    fun feed(db: Float): Boolean {
        if (!primed) {
            noiseFloorDb = db.coerceIn(-80f, -30f)
            primed = true
        }
        val loudNow = db >= minDb && db >= noiseFloorDb + marginDb
        if (isOpen) {
            if (loudNow) quiet = 0 else quiet++
            if (quiet >= closeFrames) {
                isOpen = false
                loud = 0
                quiet = 0
            }
        } else {
            if (loudNow) loud++ else {
                loud = 0
                noiseFloorDb = (noiseFloorDb + (db - noiseFloorDb) * learnRate).coerceIn(-80f, -30f)
            }
            if (loud >= openFrames) {
                isOpen = true
                quiet = 0
            }
        }
        return isOpen
    }

    fun reset() {
        isOpen = false
        loud = 0
        quiet = 0
    }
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
    fun feed(samples: ShortArray, count: Int = samples.size): Boolean {
        for (i in 0 until count) {
            if (samples[i].toInt() != 0) {
                zeros = 0
                return false
            }
        }
        zeros = (zeros + count).coerceAtMost(neededSamples)
        return zeros >= neededSamples
    }

    fun reset() {
        zeros = 0
    }
}

/** Motivo fijo de pausa. El dictado y la lectura en voz alta usan su propio objeto como motivo. */
enum class WakePause { PANEL }
