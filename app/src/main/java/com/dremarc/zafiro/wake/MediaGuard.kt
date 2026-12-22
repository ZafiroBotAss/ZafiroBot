package com.dremarc.zafiro.wake

import java.text.Normalizer

object GrammarMatch {
    private val phrases = setOf("zafiro", "oye zafiro", "hola zafiro")

    fun exact(text: String?): Boolean {
        if (text.isNullOrBlank()) return false
        val plain = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .replace(Regex("[^a-z ]+"), " ")
            .trim()
            .replace(Regex(" +"), " ")
        return plain in phrases
    }
}

class MediaGuard {
    private var falseCount = 0
    private var penaltyUntil = 0L
    private var blockedUntil = 0L
    private var lastTriggerMedia = false
    private var lastFalseAt = 0L

    @Synchronized
    fun extraMarginDb(media: Boolean, now: Long): Float {
        val base = if (media) MEDIA_EXTRA_MARGIN_DB else 0f
        val penalty = if (now < penaltyUntil) PENALTY_STEP_DB * minOf(falseCount, MAX_STEPS) else 0f
        return base + penalty
    }

    fun extraStartMs(media: Boolean): Int = if (media) MEDIA_EXTRA_START_MS else 0

    @Synchronized
    fun accept(media: Boolean, exactGrammar: Boolean, onset: Boolean, isFinal: Boolean, now: Long): Boolean {
        if (media && now < blockedUntil) return false
        if (!media) return true
        return exactGrammar && onset && isFinal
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
            lastFalseAt = 0L
        } else {
            if (falseCount > 0 && lastFalseAt > 0L) {
                val halvings = ((now - lastFalseAt) / DECAY_MS).coerceIn(0L, 30L).toInt()
                falseCount = falseCount shr halvings
            }
            falseCount++
            lastFalseAt = now
            penaltyUntil = now + PENALTY_MS
            blockedUntil = if (lastTriggerMedia) now + COOLDOWN_MS * minOf(falseCount, MAX_STEPS) else 0L
        }
        lastTriggerMedia = false
    }

    @Synchronized
    fun falseTriggers(): Int = falseCount

    companion object {
        const val MEDIA_EXTRA_MARGIN_DB = 8f
        const val MEDIA_EXTRA_START_MS = 220
        const val PENALTY_STEP_DB = 4f
        const val MAX_STEPS = 3
        const val PENALTY_MS = 60_000L
        const val COOLDOWN_MS = 10_000L
        const val DECAY_MS = 300_000L
    }
}

enum class MicSourceChoice { VOICE_COMMUNICATION, VOICE_RECOGNITION }

object MicSourcePlan {
    fun candidates(echoCancelerAvailable: Boolean): List<MicSourceChoice> =
        if (echoCancelerAvailable) listOf(MicSourceChoice.VOICE_COMMUNICATION, MicSourceChoice.VOICE_RECOGNITION)
        else listOf(MicSourceChoice.VOICE_RECOGNITION, MicSourceChoice.VOICE_COMMUNICATION)
}
