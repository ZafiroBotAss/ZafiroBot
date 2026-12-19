package com.dremarc.zafiro.ui.theme

import kotlin.math.pow
import kotlin.math.roundToInt

/** Colores de Arena como 0xAARRGGBB; Tokens.kt los envuelve en Color y las pruebas los miden sin Compose. */
internal object ArenaHex {
    const val BACKGROUND = 0xFFF7F4EEL
    const val SAND = 0xFFEFE9DFL
    const val SAND_DEEP = 0xFFE7DFD1L
    const val CARD = 0xFFFFFFFFL
    const val INK = 0xFF2A2622L
    const val ACCENT = 0xFFC2643CL
    const val ACCENT_FILLED = 0xFFB85A33L
    const val ACCENT_TEXT = 0xFFA9512DL
    const val ACCENT_SOFT = 0xFFF6E1D6L
    const val ON_ACCENT = 0xFFFFFFFFL
    const val ERROR = 0xFFB3261EL
    const val ERROR_SOFT = 0xFFF9DEDAL
    const val TEXT_SECONDARY_ALPHA = 0.66f
    const val BORDER_ALPHA = 0.08f
}

/** Relación de contraste WCAG 2.x entre dos colores opacos 0xAARRGGBB (1 a 21). */
internal object Contrast {
    fun ratio(foreground: Long, background: Long): Double {
        val a = luminance(foreground)
        val b = luminance(background)
        return (maxOf(a, b) + 0.05) / (minOf(a, b) + 0.05)
    }

    fun luminance(argb: Long): Double {
        fun channel(shift: Int): Double {
            val c = ((argb shr shift) and 0xFF) / 255.0
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }

    /** Resultado opaco de pintar [foreground] con [alpha] sobre [background]. */
    fun over(foreground: Long, background: Long, alpha: Float): Long {
        fun mix(shift: Int): Long {
            val f = (foreground shr shift) and 0xFF
            val b = (background shr shift) and 0xFF
            return (f * alpha + b * (1 - alpha)).roundToInt().toLong()
        }
        return 0xFF000000L or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
    }
}
