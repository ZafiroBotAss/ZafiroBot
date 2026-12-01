package com.dremarc.zafiro.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeChild

/**
 * Material acrílico: desenfoca lo que pasa por detrás ([state], marcado con `Modifier.haze`).
 * Antes de Android 12 no hay desenfoque y queda un velo casi opaco.
 */
@Composable
fun Modifier.acrylic(state: HazeState, shape: Shape): Modifier {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val base = if (dark) Color(0xFF16161A) else Color(0xFFFFFDF9)
    val style = HazeStyle(
        backgroundColor = colors.background,
        tint = HazeTint(base.copy(alpha = if (dark) 0.64f else 0.72f)),
        blurRadius = 26.dp,
        noiseFactor = 0.08f,
        fallbackTint = HazeTint(base.copy(alpha = 0.95f)),
    )
    return clip(shape).hazeChild(state, style = style)
}

/** Borde fino con brillo arriba: separa el acrílico del negro. */
@Composable
fun acrylicBorder(): BorderStroke {
    val line = MaterialTheme.colorScheme.onSurface
    return BorderStroke(1.dp, Brush.verticalGradient(listOf(line.copy(alpha = 0.20f), line.copy(alpha = 0.06f))))
}

/** Caja de acrílico para barras y paneles flotantes. */
@Composable
fun AcrylicBox(state: HazeState, shape: Shape, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.acrylic(state, shape).border(acrylicBorder(), shape), content = content)
}
