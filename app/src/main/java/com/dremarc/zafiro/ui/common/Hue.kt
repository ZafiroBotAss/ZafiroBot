package com.dremarc.zafiro.ui.common

import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import kotlin.math.cos
import kotlin.math.sin

/**
 * Gira el tono de las fotos doradas heredadas hacia el azul zafiro (170 grados). Se calcula una sola vez
 * y se aplica al dibujar, sin tocar los archivos.
 */
val SapphireHueShift: ColorFilter = run {
    val a = Math.toRadians(170.0)
    val c = cos(a).toFloat()
    val s = sin(a).toFloat()
    ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                0.213f + c * 0.787f - s * 0.213f, 0.715f - c * 0.715f - s * 0.715f, 0.072f - c * 0.072f + s * 0.928f, 0f, 0f,
                0.213f - c * 0.213f + s * 0.143f, 0.715f + c * 0.285f + s * 0.140f, 0.072f - c * 0.072f - s * 0.283f, 0f, 0f,
                0.213f - c * 0.213f - s * 0.787f, 0.715f - c * 0.715f + s * 0.715f, 0.072f + c * 0.928f + s * 0.072f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f,
            ),
        ),
    )
}
