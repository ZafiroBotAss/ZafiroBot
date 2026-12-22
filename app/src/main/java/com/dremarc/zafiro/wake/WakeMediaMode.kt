package com.dremarc.zafiro.wake

enum class WakeMediaMode { STRICT, PAUSE, NORMAL }

object WakeMediaPolicy {
    const val RESUME_DELAY_MS = 1_500L

    fun applyMediaRules(mode: WakeMediaMode, mediaPlaying: Boolean): Boolean =
        mediaPlaying && mode == WakeMediaMode.STRICT
}

class MediaSleepGate(private val resumeDelayMs: Long = WakeMediaPolicy.RESUME_DELAY_MS) {
    private var sleeping = false
    private var lastMediaAt = 0L

    fun sleeping(mode: WakeMediaMode, mediaPlaying: Boolean, now: Long): Boolean {
        if (mode != WakeMediaMode.PAUSE) {
            sleeping = false
            return false
        }
        if (mediaPlaying) {
            sleeping = true
            lastMediaAt = now
        } else if (sleeping && now - lastMediaAt >= resumeDelayMs) {
            sleeping = false
        }
        return sleeping
    }
}
