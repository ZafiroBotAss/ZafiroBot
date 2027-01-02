package com.dremarc.zafiro.voice.stopwatch

/**
 * Máquina de estados pura del cronómetro (sin Android, probable en JVM).
 *
 * Reloj elegido: hora de pared (`System.currentTimeMillis()`), no `elapsedRealtime`. Este último se
 * reinicia al reiniciar el teléfono y el cronómetro perdería lo contado; la hora de pared sobrevive
 * a reinicios y a la muerte del proceso. Coste: si el usuario cambia la hora a mano, el cronómetro
 * se desvía. Controles de cordura: un reloj que va hacia atrás (ajuste de hora) nunca da tiempo
 * negativo ni resta lo ya acumulado: ese tramo cuenta 0.
 *
 * Se guarda solo (estado, acumulado, inicio del tramo actual): sin contenido del usuario.
 */
enum class StopwatchStatus { IDLE, RUNNING, PAUSED }

data class StopwatchState(
    val status: StopwatchStatus = StopwatchStatus.IDLE,
    /** Milisegundos ya contados en tramos anteriores (antes de la última pausa). */
    val accumulatedMs: Long = 0L,
    /** Hora de pared en que empezó el tramo actual; solo tiene sentido en RUNNING. */
    val segmentStartMs: Long = 0L,
) {
    fun elapsedMs(nowMs: Long): Long = when (status) {
        StopwatchStatus.IDLE -> 0L
        StopwatchStatus.PAUSED -> accumulatedMs
        StopwatchStatus.RUNNING -> accumulatedMs + (nowMs - segmentStartMs).coerceIn(0L, MAX_SEGMENT_MS)
    }

    /** Arranca desde cero. Si ya corre o está en pausa no cambia nada. */
    fun start(nowMs: Long): StopwatchState =
        if (status == StopwatchStatus.IDLE) StopwatchState(StopwatchStatus.RUNNING, 0L, nowMs) else this

    fun pause(nowMs: Long): StopwatchState =
        if (status == StopwatchStatus.RUNNING) StopwatchState(StopwatchStatus.PAUSED, elapsedMs(nowMs), 0L) else this

    fun resume(nowMs: Long): StopwatchState =
        if (status == StopwatchStatus.PAUSED) StopwatchState(StopwatchStatus.RUNNING, accumulatedMs, nowMs) else this

    /** Vuelve a cero y a reposo, esté como esté. */
    fun reset(): StopwatchState = StopwatchState()

    /** Para y devuelve el tiempo final junto con el estado de reposo. */
    fun stop(nowMs: Long): Pair<Long, StopwatchState> = elapsedMs(nowMs) to StopwatchState()

    companion object {
        /** Un tramo seguido de más de 365 días se considera un reloj roto, no tiempo real. */
        const val MAX_SEGMENT_MS = 365L * 24 * 3600 * 1000

        /** Reconstruye desde lo guardado; cualquier dato raro cae a un estado coherente. */
        fun restore(status: String?, accumulatedMs: Long, segmentStartMs: Long, nowMs: Long): StopwatchState {
            val parsed = StopwatchStatus.values().firstOrNull { it.name == status } ?: return StopwatchState()
            val acc = accumulatedMs.coerceAtLeast(0L)
            return when (parsed) {
                StopwatchStatus.IDLE -> StopwatchState()
                StopwatchStatus.PAUSED -> StopwatchState(parsed, acc, 0L)
                // Inicio en el futuro (la hora retrocedió): se reancla a ahora, conservando lo acumulado.
                StopwatchStatus.RUNNING -> StopwatchState(parsed, acc, if (segmentStartMs in 1..nowMs) segmentStartMs else nowMs)
            }
        }
    }
}
