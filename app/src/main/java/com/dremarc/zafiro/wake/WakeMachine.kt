package com.dremarc.zafiro.wake

enum class WakeMode { IDLE_LISTENING, CAPTURING, RELEASED_FOR_PANEL, SUSPENDED_BY_OTHER_MIC, ERROR_BACKOFF }

class WakeBackoff(private val initialMs: Long = INITIAL_MS, private val maxMs: Long = MAX_MS) {
    var failures = 0
        private set
    private var current = 0L

    fun next(): Long {
        failures++
        current = if (current == 0L) initialMs else minOf(current * 2, maxMs)
        return current
    }

    fun reset() {
        failures = 0
        current = 0L
    }

    companion object {
        const val INITIAL_MS = 2_000L
        const val MAX_MS = 30_000L
    }
}

class WakeMachine(
    val backoff: WakeBackoff = WakeBackoff(),
    private val onChange: ((WakeMode, WakeMode) -> Unit)? = null,
    private val noticeAfterFailures: Int = NOTICE_AFTER_FAILURES,
) {
    var mode: WakeMode = WakeMode.IDLE_LISTENING
        private set
    private var healthyFrames = 0
    private var noticed = false

    private fun move(to: WakeMode) {
        if (mode == to) return
        val from = mode
        mode = to
        onChange?.invoke(from, to)
    }

    fun gateOpened() {
        if (mode == WakeMode.IDLE_LISTENING) move(WakeMode.CAPTURING)
    }

    fun gateClosed() {
        if (mode == WakeMode.CAPTURING) move(WakeMode.IDLE_LISTENING)
    }

    fun released() {
        move(WakeMode.RELEASED_FOR_PANEL)
        healthyFrames = 0
    }

    fun reacquired() {
        if (mode == WakeMode.RELEASED_FOR_PANEL) move(WakeMode.IDLE_LISTENING)
    }

    fun micFailed(): Long {
        healthyFrames = 0
        move(WakeMode.ERROR_BACKOFF)
        return backoff.next()
    }

    fun frameRead() {
        if (mode == WakeMode.ERROR_BACKOFF) move(WakeMode.IDLE_LISTENING)
        if (++healthyFrames >= STABLE_FRAMES) {
            backoff.reset()
            noticed = false
            healthyFrames = STABLE_FRAMES
        }
    }

    fun suspended(byOther: Boolean) {
        if (mode == WakeMode.RELEASED_FOR_PANEL || mode == WakeMode.ERROR_BACKOFF) return
        if (byOther) move(WakeMode.SUSPENDED_BY_OTHER_MIC)
        else if (mode == WakeMode.SUSPENDED_BY_OTHER_MIC) {
            noticed = false
            move(WakeMode.IDLE_LISTENING)
        }
    }

    fun shouldNotify(): Boolean {
        val due = when (mode) {
            WakeMode.SUSPENDED_BY_OTHER_MIC -> true
            WakeMode.ERROR_BACKOFF -> backoff.failures >= noticeAfterFailures
            else -> false
        }
        if (!due || noticed) return false
        noticed = true
        return true
    }

    companion object {
        const val STABLE_FRAMES = 50
        const val NOTICE_AFTER_FAILURES = 3
    }
}

object MutedPolicy {
    fun seconds(mediaPlaying: Boolean): Int =
        if (mediaPlaying) WakeSpec.MUTED_SECONDS * 3 else WakeSpec.MUTED_SECONDS
}
