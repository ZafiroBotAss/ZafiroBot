package com.dremarc.zafiro.ui.anim

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.dremarc.zafiro.ui.common.pencilBrush
import com.dremarc.zafiro.ui.theme.PaperColors
import kotlin.math.sin

/** Trazo, líneas suaves de adentro y ojo de un pez. */
internal class GuppyColors(val line: Color, val soft: Color, val eye: Color)

/** El azul y el del color del lápiz; cada uno lleva el ojo del otro, como el yin y yang. */
internal fun PaperColors.guppies(): List<GuppyColors> =
    listOf(GuppyColors(sapphire, sapphireDim, ink), GuppyColors(ink, faint, sapphire))

internal fun PaperColors.guppiesInTrouble(): List<GuppyColors> =
    List(2) { GuppyColors(error, error.copy(alpha = 0.5f), error) }

/** Lo que tiembla la mano, en partes del radio. */
private const val TREMBLE = 0.003f

/** Parte del contorno que el lápiz va repasando. */
private const val GAP = 0.16f

/** Desde este radio (dp) se ven la boca, los rayos de la cola y la aleta de abajo. */
internal const val DETAIL_RADIUS = 34f

/** Grosor del lápiz (dp) para un radio (dp): en chico no baja tanto, para que se siga viendo. */
internal fun guppyStroke(radius: Float): Float = 0.95f + 0.016f * radius

/** Dibuja los peces. Guarda el camino y la lista de puntos para no crear otros en cada cuadro. */
internal class GuppyPen {
    private val points = FloatArray(GuppyGeometry.longest)
    private val path = Path()

    /** Los dos peces dentro de un círculo de [reach] px. */
    fun pair(scope: DrawScope, center: Offset, reach: Float, pose: PiscesPose, colors: List<GuppyColors>) {
        for (fish in 0..1) one(scope, center, reach, pose, fish, colors[fish])
    }

    fun one(scope: DrawScope, center: Offset, reach: Float, pose: PiscesPose, fish: Int, colors: GuppyColors, fill: Color = Color.Unspecified) {
        val drawn = pose.drawnOf(fish)
        if (drawn <= 0.01f) return
        val width = guppyStroke(reach / scope.density) * scope.density
        val radius = reach - width / 2
        val detailed = radius / scope.density >= DETAIL_RADIUS
        val turn = pose.turnOf(fish)
        val phase = pose.phaseOf(fish)
        val swim = pose.alive * if (detailed) GuppyGeometry.SWIM else GuppyGeometry.SWIM_SMALL
        val seed = pose.redraw + fish * 11
        val line = pencilBrush(colors.line)
        val soft = pencilBrush(colors.soft)

        fun trace(shape: FloatArray, brush: Brush, thickness: Float, from: Float = 0f, to: Float = 1f) {
            val last = GuppyGeometry.place(shape, turn, phase, swim, points) / 2 - 1
            val first = (from * last).toInt()
            val end = (to * last).toInt().coerceAtLeast(first + 1)
            path.rewind()
            for (k in first..end) {
                // Al pasar del final sigue desde la nariz: el contorno es cerrado.
                val i = if (k > last) k - last else k
                val x = points[i * 2] + TREMBLE * (sin(i * 0.17f + seed * 2.1f) + sin(i * 0.07f + seed * 1.3f))
                val y = points[i * 2 + 1] + TREMBLE * (sin(i * 0.15f + seed * 1.7f) + sin(i * 0.06f + seed * 2.9f))
                if (k == first) path.moveTo(center.x + x * radius, center.y + y * radius) else path.lineTo(center.x + x * radius, center.y + y * radius)
            }
            scope.drawPath(path, brush, style = Stroke(width * thickness, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }

        if (fill != Color.Unspecified) {
            val size = GuppyGeometry.place(GuppyGeometry.outline, turn, phase, swim, points)
            path.rewind()
            path.moveTo(center.x + points[0] * radius, center.y + points[1] * radius)
            for (i in 2 until size step 2) path.lineTo(center.x + points[i] * radius, center.y + points[i + 1] * radius)
            path.close()
            scope.drawPath(path, fill)
        }

        // Primero el contorno; las aletas y lo de adentro salen en la segunda mitad.
        val rest = ((drawn - 0.5f) * 2f).coerceIn(0f, 1f)
        if (rest > 0f) trace(GuppyGeometry.dorsalFin, line, if (detailed) 0.8f else 0.9f, to = rest)
        if (detailed) {
            GuppyGeometry.rays.forEachIndexed { i, ray -> if (rest > 0.3f * i) trace(ray, soft, 0.6f) }
            if (rest > 0.6f) trace(GuppyGeometry.tailBase, soft, 0.65f)
            if (rest > 0.85f) trace(GuppyGeometry.bellyFin, line, 0.8f)
            if (rest > 0.95f) trace(GuppyGeometry.mouth, line, 0.6f)
        }
        val gap = pose.gapOf(fish)
        if (gap != null && drawn >= 1f) {
            trace(GuppyGeometry.outline, soft, 0.45f, gap, gap + GAP)
            trace(GuppyGeometry.outline, line, 1f, gap + GAP, gap + 1f)
        } else {
            trace(GuppyGeometry.outline, line, 1f, to = drawn)
        }
        if (drawn > 0.1f) {
            GuppyGeometry.place(GuppyGeometry.eye, turn, phase, swim, points)
            val eye = radius * if (detailed) 0.046f else 0.059f
            scope.drawCircle(pencilBrush(colors.eye), eye, Offset(center.x + points[0] * radius, center.y + points[1] * radius))
        }
    }
}
