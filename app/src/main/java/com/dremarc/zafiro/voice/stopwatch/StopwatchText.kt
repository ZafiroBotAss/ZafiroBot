package com.dremarc.zafiro.voice.stopwatch

import com.dremarc.zafiro.voice.SpokenDetail

object StopwatchText {
    /** «1 hora, 2 minutos y 3 segundos»; reutiliza las palabras de unidad ya traducidas. */
    fun elapsed(ms: Long): String = SpokenDetail.duration((ms.coerceAtLeast(0L) / 1000).coerceAtMost(Int.MAX_VALUE.toLong()).toInt())

    /** «1:02:03» o «2:03» para la notificación en pausa. */
    fun clock(ms: Long): String {
        val total = ms.coerceAtLeast(0L) / 1000
        val h = total / 3600
        val m = total % 3600 / 60
        val s = total % 60
        val ss = s.toString().padStart(2, '0')
        return if (h > 0) "$h:${m.toString().padStart(2, '0')}:$ss" else "$m:$ss"
    }
}
