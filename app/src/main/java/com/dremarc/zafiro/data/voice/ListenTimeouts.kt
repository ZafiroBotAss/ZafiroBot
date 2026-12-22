package com.dremarc.zafiro.data.voice

enum class ListenMode { COMMAND, CONFIRMATION, DICTATION }

data class ListenTimeouts(val completeSilenceMs: Long, val possiblyCompleteMs: Long, val minimumLengthMs: Long) {
    companion object {
        val COMMAND = ListenTimeouts(1_200L, 1_000L, 900L)
        val CONFIRMATION = ListenTimeouts(900L, 700L, 500L)
        val DICTATION = ListenTimeouts(1_800L, 1_500L, 1_200L)

        fun forMode(mode: ListenMode): ListenTimeouts = when (mode) {
            ListenMode.COMMAND -> COMMAND
            ListenMode.CONFIRMATION -> CONFIRMATION
            ListenMode.DICTATION -> DICTATION
        }

        fun choose(confirming: Boolean, dictating: Boolean): ListenTimeouts = forMode(
            when {
                dictating -> ListenMode.DICTATION
                confirming -> ListenMode.CONFIRMATION
                else -> ListenMode.COMMAND
            },
        )
    }
}
