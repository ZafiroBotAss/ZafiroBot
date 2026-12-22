package com.dremarc.zafiro.voice

import com.dremarc.zafiro.data.voice.AudioTuning
import com.dremarc.zafiro.data.voice.SpeechText

object ProseHold {
    enum class Verdict { HOLD, RELEASE, WAIT }

    fun decide(text: CharSequence, final: Boolean): Verdict {
        if (hasStructure(text)) return Verdict.WAIT
        if (final || text.length >= AudioTuning.Speech.PROSE_HOLD_CHARS) return Verdict.RELEASE
        if (!startsLikeProse(text)) return Verdict.HOLD
        val end = SpeechText.sentenceEnd(text, 0, false)
        if (end < 0) return Verdict.HOLD
        var ahead = 0
        for (i in end until text.length) if (!text[i].isWhitespace()) ahead++
        return if (ahead >= AudioTuning.Speech.PROSE_LOOKAHEAD_CHARS) Verdict.RELEASE else Verdict.HOLD
    }

    fun hasStructure(text: CharSequence): Boolean = text.any { it == '{' || it == '`' }

    fun safeEnd(text: CharSequence, from: Int): Int {
        for (i in from until text.length) if (text[i] == '{' || text[i] == '`') return i
        return text.length
    }

    private fun startsLikeProse(text: CharSequence): Boolean {
        val first = text.firstOrNull { !it.isWhitespace() } ?: return false
        return first.isLetterOrDigit() || first in "¿¡\"«“'"
    }
}
