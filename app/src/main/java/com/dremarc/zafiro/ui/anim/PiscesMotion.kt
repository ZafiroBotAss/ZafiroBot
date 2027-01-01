package com.dremarc.zafiro.ui.anim

import com.dremarc.zafiro.ui.anim.GuppyGeometry.TAU
import com.dremarc.zafiro.ui.anim.GuppyGeometry.ease
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** Una vuelta completa, al revés del reloj. */
const val TURN_MS = 6000

private const val SWIM_SECONDS = 1.5f
private const val SWAY_SECONDS = 3f
private const val GAP_SECONDS = 3f

/** El trazo se vuelve a dibujar 8 veces por segundo, con seis trazos distintos. */
private const val REDRAW_MS = 125L
private const val REDRAWS = 6

/** Los peces se redibujan como mucho a ~30 cuadros por segundo: el trazo cambia 8 veces por segundo y se ve igual, y se gasta menos batería en pantallas de 90 o 120 Hz. */
internal const val FRAME_MS = 33L

private const val START_SECONDS = 1.3f

/** Un instante de los dos peces. Los ángulos van en radianes; negativo es al revés del reloj. */
internal data class PiscesPose(
    val turn: Float = 0f,
    val phase: Float = 0f,
    /** 0 quietos, 1 nadando. */
    val alive: Float = 0f,
    /** Cuánto del contorno de cada pez ya trazó el lápiz. */
    val firstDrawn: Float = 1f,
    val secondDrawn: Float = 1f,
    val redraw: Int = 0,
    /** Dónde va el tramo que el lápiz está repasando (0..1), o null si ninguno. */
    val gap: Float? = null,
    val sway: Float = 0f,
) {
    /** Giro de cada pez. El segundo va enfrente del primero. */
    fun turnOf(fish: Int): Float = turn + fish * PI.toFloat() + 0.022f * alive * sin(sway + fish * 1.9f)
    fun phaseOf(fish: Int): Float = phase + fish * GuppyGeometry.SECOND_PHASE
    fun drawnOf(fish: Int): Float = if (fish == 0) firstDrawn else secondDrawn
    fun gapOf(fish: Int): Float? = gap?.let { (it + fish * 0.5f) % 1f }
}

internal val StillPisces = PiscesPose()

/** Cargando: el lápiz traza los peces, empiezan a nadar y giran mientras se siguen redibujando. */
internal fun loadingPose(elapsedMs: Long): PiscesPose {
    val seconds = elapsedMs / 1000f
    val moving = (seconds - START_SECONDS).coerceAtLeast(0f)
    return swimmingPose(elapsedMs).copy(
        turn = -TAU * 1000f / TURN_MS * (moving - 0.4f * (1f - exp(-moving / 0.4f))),
        alive = ease(moving / 0.8f),
        firstDrawn = ease((seconds - 0.05f) / 1.15f),
        secondDrawn = ease((seconds - 0.3f) / 1.15f),
        gap = if (seconds > 2f) ((seconds - 2f) / GAP_SECONDS) % 1f else null,
    )
}

/** Nadando en el sitio, ya dibujados; el giro lo pone quien llama. */
internal fun swimmingPose(elapsedMs: Long, turn: Float = 0f): PiscesPose {
    val seconds = elapsedMs / 1000f
    return PiscesPose(
        turn = turn,
        phase = TAU * seconds / SWIM_SECONDS,
        alive = 1f,
        redraw = ((elapsedMs / REDRAW_MS) % REDRAWS).toInt(),
        gap = (seconds / GAP_SECONDS) % 1f,
        sway = TAU * seconds / SWAY_SECONDS,
    )
}
