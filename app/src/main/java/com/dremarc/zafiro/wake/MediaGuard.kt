package com.dremarc.zafiro.wake

import android.media.AudioAttributes
import android.media.AudioManager
import com.dremarc.zafiro.data.voice.AudioTuning
import java.text.Normalizer

object GrammarMatch {
    private val phrases = setOf("zafiro", "oye zafiro", "hola zafiro")

    private fun plain(text: String): String = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")
        .replace(Regex("[^a-z ]+"), " ")
        .trim()
        .replace(Regex(" +"), " ")

    /** La frase es solo «Zafiro», «oye Zafiro» u «hola Zafiro», sin nada más. */
    fun exact(text: String?): Boolean {
        if (text.isNullOrBlank()) return false
        return plain(text) in phrases
    }

    /** La frase EMPIEZA con «Zafiro» (o «oye/hola Zafiro»): «Zafiro, pon música» sí; «le dije a Zafiro» no. */
    fun leads(text: String?): Boolean {
        if (text.isNullOrBlank()) return false
        val words = plain(text).split(' ')
        return words.firstOrNull() == "zafiro" ||
            (words.size >= 2 && words[0] in setOf("oye", "hola") && words[1] == "zafiro")
    }
}

/**
 * ¿Hay una llamada (de teléfono, WhatsApp, Meet, un chat de voz…) o suena el timbre? Entonces la
 * escucha de «Zafiro» se pausa y suelta el micrófono: lo que dices en una llamada no es para Zafiro.
 * Recibe datos sueltos para poder probarse sin Android.
 */
object CallGuard {
    private val callModes = setOf(
        AudioManager.MODE_RINGTONE,
        AudioManager.MODE_IN_CALL,
        AudioManager.MODE_IN_COMMUNICATION,
        MODE_CALL_SCREENING,
        MODE_CALL_REDIRECT,
        MODE_COMMUNICATION_REDIRECT,
    )

    fun inCall(mode: Int, playbackUsages: Collection<Int>): Boolean =
        mode in callModes || AudioAttributes.USAGE_VOICE_COMMUNICATION in playbackUsages

    // Modos de Android 11 y 13 (sus valores no cambian; así compila con cualquier versión).
    private const val MODE_CALL_SCREENING = 4
    private const val MODE_CALL_REDIRECT = 5
    private const val MODE_COMMUNICATION_REDIRECT = 6
}

class MediaGuard {
    private var falseCount = 0
    private var penaltyUntil = 0L
    private var blockedUntil = 0L
    private var lastTriggerMedia = false

    @Synchronized
    fun extraMarginDb(media: Boolean, now: Long): Float {
        val base = if (media) MEDIA_EXTRA_MARGIN_DB else 0f
        val penalty = if (now < penaltyUntil) PENALTY_STEP_DB * minOf(falseCount, MAX_STEPS) else 0f
        return base + penalty
    }

    fun extraStartMs(media: Boolean): Int = if (media) MEDIA_EXTRA_START_MS else 0

    /**
     * ¿Despierta? Siempre pide un resultado final de Vosk ([isFinal]), con buena seguridad
     * ([confident]) y que la frase empiece con «Zafiro» ([leads]). Si suena un vídeo o música,
     * además la frase debe ser solo «Zafiro» ([exactGrammar]) y empezar con voz nueva ([onset]).
     */
    @Synchronized
    fun accept(
        media: Boolean,
        exactGrammar: Boolean,
        onset: Boolean,
        isFinal: Boolean,
        now: Long,
        leads: Boolean = exactGrammar,
        confident: Boolean = true,
    ): Boolean {
        if (now < blockedUntil) return false
        if (!isFinal || !confident || !leads) return false
        if (!media) return true
        return exactGrammar && onset
    }

    @Synchronized
    fun onTrigger(media: Boolean) {
        lastTriggerMedia = media
    }

    @Synchronized
    fun onSessionEnd(heardCommand: Boolean, now: Long) {
        if (heardCommand) {
            falseCount = 0
            penaltyUntil = 0L
            blockedUntil = 0L
        } else {
            falseCount++
            penaltyUntil = now + PENALTY_MS
            blockedUntil = now + COOLDOWN_MS * minOf(falseCount, MAX_STEPS)
        }
        lastTriggerMedia = false
    }

    @Synchronized
    fun falseTriggers(): Int = falseCount

    companion object {
        const val MEDIA_EXTRA_MARGIN_DB = AudioTuning.Wake.MEDIA_EXTRA_MARGIN_DB
        const val MEDIA_EXTRA_START_MS = AudioTuning.Wake.MEDIA_EXTRA_START_MS
        const val PENALTY_STEP_DB = AudioTuning.Wake.PENALTY_STEP_DB
        const val MAX_STEPS = 3
        const val PENALTY_MS = AudioTuning.Wake.PENALTY_MS
        const val COOLDOWN_MS = AudioTuning.Wake.COOLDOWN_MS
    }
}

enum class MicSourceChoice { VOICE_COMMUNICATION, VOICE_RECOGNITION }

object MicSourcePlan {
    fun candidates(echoCancelerAvailable: Boolean): List<MicSourceChoice> =
        if (echoCancelerAvailable) listOf(MicSourceChoice.VOICE_COMMUNICATION, MicSourceChoice.VOICE_RECOGNITION)
        else listOf(MicSourceChoice.VOICE_RECOGNITION, MicSourceChoice.VOICE_COMMUNICATION)
}
