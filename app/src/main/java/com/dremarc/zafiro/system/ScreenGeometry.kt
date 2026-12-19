package com.dremarc.zafiro.system

import kotlin.math.roundToInt

data class ScreenPoint(val x: Int, val y: Int)

data class ScreenRect(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
    val isEmpty: Boolean get() = width <= 0 || height <= 0
    val centerX: Int get() = (left + right) / 2
    val centerY: Int get() = (top + bottom) / 2
    fun contains(x: Int, y: Int): Boolean = x in left until right && y in top until bottom
}

object ScreenGeometry {
    const val RELATIVE_MAX = 1000

    fun toAbsolute(relative: Int, size: Int): Int {
        if (size <= 0) return 0
        val r = relative.coerceIn(0, RELATIVE_MAX)
        return (r.toDouble() / RELATIVE_MAX * size).toInt().coerceIn(0, size - 1)
    }

    fun toRelative(absolute: Int, size: Int): Int {
        if (size <= 0) return 0
        return (absolute.toDouble() * RELATIVE_MAX / size).roundToInt().coerceIn(0, RELATIVE_MAX)
    }

    fun toAbsolute(relX: Int, relY: Int, width: Int, height: Int): ScreenPoint =
        ScreenPoint(toAbsolute(relX, width), toAbsolute(relY, height))

    fun toRelative(rect: ScreenRect, width: Int, height: Int): ScreenRect = ScreenRect(
        toRelative(rect.left, width),
        toRelative(rect.top, height),
        toRelative(rect.right, width),
        toRelative(rect.bottom, height),
    )

    fun isValidRelative(x: Int, y: Int): Boolean = x in 0..RELATIVE_MAX && y in 0..RELATIVE_MAX

    fun clampDuration(ms: Long, min: Long = 1, max: Long = 60_000): Long = ms.coerceIn(min, max)
}
