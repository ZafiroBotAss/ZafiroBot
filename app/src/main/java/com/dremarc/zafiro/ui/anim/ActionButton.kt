package com.dremarc.zafiro.ui.anim

import com.dremarc.zafiro.ui.theme.Arena
import com.dremarc.zafiro.ui.common.pencilCircle
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.dremarc.zafiro.ui.common.ZIcons
import com.dremarc.zafiro.ui.theme.LocalReduceMotion

enum class ActionMode { Mic, Send, Stop }

fun actionModeFor(isStreaming: Boolean, canSend: Boolean): ActionMode = when {
    isStreaming -> ActionMode.Stop
    canSend -> ActionMode.Send
    else -> ActionMode.Mic
}

private val MorphEasing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)
private const val MorphMillis = 220
private const val RippleMillis = 1400

/**
 * Botón de acción del chat: micrófono, enviar o detener en un mismo círculo a lápiz relleno de zafiro.
 * Los iconos se funden con escala y giro; con `listening` salen dos ondas suaves.
 */
@Composable
fun ActionButton(
    mode: ActionMode,
    listening: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    val reduce = LocalReduceMotion.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val press by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.94f else 1f,
        animationSpec = if (reduce) snap() else spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessMedium),
        label = "actionPress",
    )
    Box(
        modifier
            .size(56.dp)
            .clickable(interactionSource = source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        if (listening && mode == ActionMode.Mic && enabled && !reduce) Ripples()
        Box(
            Modifier
                .size(40.dp)
                .graphicsLayer {
                    scaleX = press
                    scaleY = press
                    alpha = if (enabled) 1f else 0.38f
                }
                .pencilCircle(Arena.accentText, Arena.accentFilled, width = 1.6.dp),
            contentAlignment = Alignment.Center,
        ) {
            ModeIcon(ZIcons.Mic, mode == ActionMode.Mic, reduce, -45f)
            ModeIcon(ZIcons.Send, mode == ActionMode.Send, reduce, 45f)
            ModeIcon(ZIcons.Stop, mode == ActionMode.Stop, reduce, -45f)
        }
    }
}

@Composable
private fun ModeIcon(icon: ImageVector, active: Boolean, reduce: Boolean, turn: Float) {
    val p by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = if (reduce) snap() else tween(MorphMillis, easing = MorphEasing),
        label = "actionIcon",
    )
    if (p > 0f) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Arena.onAccent,
            modifier = Modifier
                .size(22.dp)
                .graphicsLayer {
                    alpha = p
                    val s = 0.6f + 0.4f * p
                    scaleX = s
                    scaleY = s
                    rotationZ = (1f - p) * turn
                },
        )
    }
}

@Composable
private fun Ripples() {
    val transition = rememberInfiniteTransition(label = "actionRipples")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(RippleMillis, easing = LinearEasing), RepeatMode.Restart),
        label = "ripplePhase",
    )
    val wave = Arena.accentFilled
    Canvas(Modifier.fillMaxSize()) {
        val base = 20.dp.toPx()
        val reach = size.minDimension / 2f
        listOf(phase, (phase + 0.5f) % 1f).forEach { t ->
            drawCircle(
                color = wave.copy(alpha = 0.35f * (1f - t)),
                radius = base + (reach - base) * t,
            )
        }
    }
}
