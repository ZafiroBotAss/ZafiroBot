package com.dremarc.zafiro.ui.anim

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.ui.theme.LocalReduceMotion
import kotlin.math.cos
import kotlin.math.sin

private val FishBlue = Color(0xFF4D8DFF)
private val FishCyan = Color(0xFF22D3EE)

private const val DESIGN = 256f
private const val BLUE_TILT = -0.3f
private const val CYAN_TILT = 2.8415927f
private const val RAD_TO_DEG = 57.29578f

private class Vertex(val x: Float, val y: Float, val angle: Float = 0f, val reach: Float = 0f, val smooth: Boolean = false)

private val FishVertices = listOf(
    Vertex(48f, -21f, 1.5707964f, 12f, true),
    Vertex(5f, -10f, 3.1415927f, 17f, true),
    Vertex(-24f, -18f, 2.8f, 8f, true),
    Vertex(-53f, 3f),
    Vertex(-40f, -23f),
    Vertex(-53f, -43f),
    Vertex(-24f, -33f, -0.34f, 8f, true),
    Vertex(5f, -44f, 0f, 17f, true),
)

// Geometria del pez en la caja de diseño de 256, centrada en el origen del par.
private fun fishPath(): Path {
    val path = Path()
    val first = FishVertices.first()
    path.moveTo(first.x, first.y)
    for (i in FishVertices.indices) {
        val a = FishVertices[i]
        val b = FishVertices[(i + 1) % FishVertices.size]
        val ax = if (a.smooth) a.x + cos(a.angle) * a.reach else a.x
        val ay = if (a.smooth) a.y + sin(a.angle) * a.reach else a.y
        val bx = if (b.smooth) b.x - cos(b.angle) * b.reach else b.x
        val by = if (b.smooth) b.y - sin(b.angle) * b.reach else b.y
        path.cubicTo(ax, ay, bx, by, b.x, b.y)
    }
    path.close()
    return path
}

/** Cargando: dos peces que giran, se separan en diagonal y vuelven a juntarse. */
@Composable
fun PiscesLoader(modifier: Modifier = Modifier, size: Dp = 32.dp, animating: Boolean = true) {
    val reduce = LocalReduceMotion.current
    val path = remember { fishPath() }
    val label = tr("Cargando")
    val progress = if (animating && !reduce) {
        rememberInfiniteTransition(label = "pisces").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(CYCLE_MS, easing = LinearEasing), RepeatMode.Restart),
            label = "piscesProgress",
        )
    } else {
        null
    }
    Canvas(modifier.size(size).semantics { contentDescription = label }) {
        val pose = progress?.let { piscesPose(it.value) } ?: PiscesPose(0f, 0f, 0f)
        val scale = this.size.minDimension / DESIGN
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        val fishes = listOf(
            Triple(FishBlue, Offset(pose.blueX, pose.blueY), BLUE_TILT),
            Triple(FishCyan, Offset(pose.cyanX, pose.cyanY), CYAN_TILT),
        )
        for ((color, offset, tilt) in fishes) {
            withTransform({
                translate(center.x, center.y)
                scale(scale, scale, Offset.Zero)
                rotate(pose.rotation * RAD_TO_DEG, Offset.Zero)
                translate(offset.x, offset.y)
                rotate(tilt * RAD_TO_DEG, Offset.Zero)
                scale(-1f, 1f, Offset.Zero)
            }) {
                drawPath(path, color)
            }
        }
    }
}
