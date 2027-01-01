package com.dremarc.zafiro.ui.common

import android.graphics.Bitmap
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.dremarc.zafiro.ui.anim.GuppyPen
import com.dremarc.zafiro.ui.anim.StillPisces
import com.dremarc.zafiro.ui.anim.guppies
import com.dremarc.zafiro.ui.theme.LocalPaper
import com.dremarc.zafiro.ui.theme.LocalReduceMotion
import com.dremarc.zafiro.ui.theme.PaperColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * El estilo lápiz de Zafiro, el mismo del menú de Muxgara: hoja cuadriculada, cajas y líneas que
 * tiemblan un poco y grano de papel. Todo se calcula una vez por tamaño (drawWithCache), no en cada cuadro.
 */

private const val GRAIN_SIZE = 96
private const val GRAIN_MIN = 0.5f

/** Grano del papel por color: pocas entradas (los colores de las dos hojas). Solo se usa al dibujar, en el hilo principal. */
private val grains = HashMap<Int, Brush>()

internal fun pencilBrush(color: Color): Brush = grains.getOrPut(color.toArgb()) {
    val random = Random(11)
    val argb = color.toArgb()
    val alpha = argb ushr 24
    val rgb = argb and 0x00FFFFFF
    val pixels = IntArray(GRAIN_SIZE * GRAIN_SIZE) {
        val strength = (GRAIN_MIN + random.nextFloat() * 1.1f).coerceAtMost(1f)
        ((alpha * strength).toInt() shl 24) or rgb
    }
    val bitmap = Bitmap.createBitmap(pixels, GRAIN_SIZE, GRAIN_SIZE, Bitmap.Config.ARGB_8888)
    ShaderBrush(ImageShader(bitmap.asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
}

internal fun pathOf(points: FloatArray, close: Boolean = false): Path = Path().apply {
    moveTo(points[0], points[1])
    for (i in 2 until points.size step 2) lineTo(points[i], points[i + 1])
    if (close) close()
}

private fun Density.pencilStroke(width: Dp) = Stroke(width.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)

/** Fondo de hoja cuadriculada. Empieza siempre arriba a la izquierda, para que barras y contenido calcen. */
@Composable
fun Modifier.paperSheet(paper: PaperColors = LocalPaper.current): Modifier = drawWithCache {
    val cell = 33.dp.toPx()
    val line = 0.6.dp.toPx()
    onDrawBehind {
        drawRect(paper.sheet)
        var x = cell
        while (x < size.width) {
            drawLine(paper.grid, Offset(x, 0f), Offset(x, size.height), line)
            x += cell
        }
        var y = cell
        while (y < size.height) {
            drawLine(paper.grid, Offset(0f, y), Offset(size.width, y), line)
            y += cell
        }
    }
}

/** Caja hecha a lápiz, con relleno liso opcional. Cada [seed] da una caja un poco distinta. */
fun Modifier.pencilBox(
    color: Color,
    fill: Color = Color.Transparent,
    width: Dp = 1.8.dp,
    seed: Int = 1,
): Modifier = drawWithCache {
    val corners = PencilGeometry.boxCorners(size.width, size.height, seed, density)
    val edge = pathOf(PencilGeometry.wobble(corners, seed, 0.55f * density, density))
    val area = pathOf(corners.copyOf(8), close = true)
    val brush = pencilBrush(color)
    val stroke = pencilStroke(width)
    onDrawBehind {
        if (fill != Color.Transparent) drawPath(area, fill)
        drawPath(edge, brush, style = stroke)
    }
}

/** Círculo hecho a lápiz que llena el elemento. */
fun Modifier.pencilCircle(color: Color, fill: Color = Color.Transparent, width: Dp = 2.4.dp, seed: Int = 1): Modifier =
    drawWithCache {
        val radius = size.minDimension / 2 - width.toPx()
        val points = PencilGeometry.circle(size.width / 2, size.height / 2, radius, seed)
        val edge = pathOf(PencilGeometry.wobble(points, seed, 0.3f * density, density))
        val brush = pencilBrush(color)
        val stroke = pencilStroke(width)
        onDrawBehind {
            if (fill != Color.Transparent) drawCircle(fill, radius)
            drawPath(edge, brush, style = stroke)
        }
    }

/** Subrayado a mano, justo debajo del elemento y un poco más ancho que él. */
fun Modifier.pencilUnderline(color: Color, width: Dp = 2.dp, overhang: Dp = 8.dp, gap: Dp = 2.dp, seed: Int = 2): Modifier =
    drawWithCache {
        val y = size.height + gap.toPx()
        val reach = overhang.toPx()
        val line = pathOf(PencilGeometry.wobble(floatArrayOf(-reach, y, size.width + reach, y), seed, 0.9f * density, density))
        val brush = pencilBrush(color)
        val stroke = pencilStroke(width)
        onDrawBehind { drawPath(line, brush, style = stroke) }
    }

/** Separador a lápiz. Mismo nombre y parámetros que el de Material para usarlo en su lugar. */
@Composable
fun HorizontalDivider(modifier: Modifier = Modifier, thickness: Dp = 1.4.dp, color: Color = LocalPaper.current.rule) {
    Spacer(
        modifier.fillMaxWidth().height(6.dp).drawWithCache {
            val y = size.height / 2
            val line = pathOf(PencilGeometry.wobble(floatArrayOf(0f, y, size.width, y), size.width.toInt() + 3, density, density))
            val brush = pencilBrush(color)
            val stroke = pencilStroke(thickness)
            onDrawBehind { drawPath(line, brush, style = stroke) }
        },
    )
}

/** Volver: las dos flechas del menú de Muxgara. */
@Composable
fun PencilBack(modifier: Modifier = Modifier, color: Color = LocalPaper.current.dim) {
    val fill = LocalPaper.current.field
    Spacer(
        modifier.size(width = 34.dp, height = 24.dp).drawWithCache {
            val inset = 1.5.dp.toPx()
            val middle = size.height / 2
            val half = (size.width - inset * 2) / 2
            val marks = listOf(0f, half).mapIndexed { i, shift ->
                val tip = inset + shift
                val points = floatArrayOf(tip + half, inset, tip, middle, tip + half, size.height - inset, tip + half, inset)
                pathOf(PencilGeometry.wobble(points, 5 + i, 0.4f * density, density, 4f * density), close = true)
            }
            val brush = pencilBrush(color)
            val stroke = pencilStroke(1.8.dp)
            onDrawBehind {
                marks.forEach {
                    drawPath(it, fill)
                    drawPath(it, brush, style = stroke)
                }
            }
        },
    )
}

/** Hoja arrancada: el borde de arriba queda roto, como al sacar una página del cuaderno. */
class TornPaperShape(private val seed: Int = 3) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val unit = density.density
        val path = pathOf(PencilGeometry.tornEdge(size.width, 7f * unit, seed, unit))
        path.lineTo(size.width, size.height)
        path.lineTo(0f, size.height)
        path.close()
        return Outline.Generic(path)
    }
}

private const val WAVE_BARS = 21

/** Tu voz dibujada a rayas. [amplitude] se lee al dibujar: no recompone con cada cambio del micrófono. */
@Composable
fun PencilWave(amplitude: () -> Float, modifier: Modifier = Modifier, color: Color = LocalPaper.current.sapphire) {
    val brush = pencilBrush(color)
    Canvas(modifier) {
        val gap = size.width / WAVE_BARS
        val stroke = (gap * 0.36f).coerceAtMost(3.dp.toPx())
        val reach = size.height / 2 - stroke
        val level = 0.3f + 0.7f * amplitude().coerceIn(0f, 1f)
        for (i in 0 until WAVE_BARS) {
            val envelope = sin(PI.toFloat() * (i + 0.7f) / (WAVE_BARS + 0.4f))
            val bar = reach * level * envelope * (0.25f + 0.75f * abs(sin(i * 1.9f + 0.6f)))
            val x = gap * (i + 0.5f)
            drawLine(brush, Offset(x, center.y - bar), Offset(x, center.y + bar), stroke, StrokeCap.Round)
        }
    }
}

private const val SWEEP_MS = 6000
private const val SWEEP_DEGREES = 48f
private const val MAX_BLIPS = 6

/** Del centro del dibujo a la mitad del pez, en partes del radio y en radianes: para poner el pez justo en su aviso. */
private const val FISH_MIDDLE = 0.5f
private const val FISH_BEARING = 3.8f

/** Radar a lápiz con un barrido lento; cada aviso es un pez chico. Solo adorna: la lista va debajo. */
@Composable
fun PencilRadar(alerts: Int, modifier: Modifier = Modifier) {
    val paper = LocalPaper.current
    // Se lee solo al dibujar: el giro no recompone ni vuelve a calcular los trazos.
    val angle: State<Float> = if (LocalReduceMotion.current) {
        remember { mutableFloatStateOf(0f) }
    } else {
        rememberInfiniteTransition(label = "radar").animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(SWEEP_MS, easing = LinearEasing), RepeatMode.Restart),
            label = "radarSweep",
        )
    }
    Spacer(
        modifier.drawWithCache {
            val radius = size.minDimension / 2 - 3.dp.toPx()
            val cx = size.width / 2
            val cy = size.height / 2
            val rings = listOf(1f, 0.66f, 0.33f).mapIndexed { i, k ->
                pathOf(PencilGeometry.wobble(PencilGeometry.circle(cx, cy, radius * k, i + 4), i + 4, 0.35f * density, density))
            }
            val axes = listOf(
                floatArrayOf(cx - radius, cy, cx + radius, cy),
                floatArrayOf(cx, cy - radius, cx, cy + radius),
            ).mapIndexed { i, line -> pathOf(PencilGeometry.wobble(line, i + 9, density, density)) }
            val ring = pencilBrush(paper.faint)
            val rule = pencilBrush(paper.rule)
            val sapphire = pencilBrush(paper.sapphire)
            val hatch = pencilBrush(paper.sapphireDim)
            val thin = pencilStroke(1.3.dp)
            val thick = pencilStroke(2.dp)
            val pen = GuppyPen()
            val fish = paper.guppies()
            val reach = radius * 0.2f
            onDrawBehind {
                rotate(angle.value, Offset(cx, cy)) { sweep(Offset(cx, cy), radius, paper.sapphireWash, hatch, sapphire) }
                axes.forEach { drawPath(it, rule, style = thin) }
                rings.forEachIndexed { i, path -> drawPath(path, ring, style = if (i == 0) thick else thin) }
                repeat(alerts.coerceIn(0, MAX_BLIPS)) { i ->
                    val at = i * 2.4f + 0.7f
                    val far = radius * (0.45f + 0.4f * ((i * 0.37f) % 1f))
                    val turn = i * 1.3f
                    val middle = Offset(
                        cx + far * cos(at) - reach * FISH_MIDDLE * cos(FISH_BEARING + turn),
                        cy + far * sin(at) - reach * FISH_MIDDLE * sin(FISH_BEARING + turn),
                    )
                    pen.one(this, middle, reach, StillPisces.copy(turn = turn), fish = 0, colors = fish[i % 2], fill = paper.sheet)
                }
                drawCircle(paper.ink, 3.dp.toPx(), Offset(cx, cy))
            }
        },
    )
}

private fun DrawScope.sweep(center: Offset, radius: Float, wash: Color, hatch: Brush, edge: Brush) {
    val corner = Offset(center.x - radius, center.y - radius)
    drawArc(wash, -90f - SWEEP_DEGREES, SWEEP_DEGREES, useCenter = true, topLeft = corner, size = Size(radius * 2, radius * 2))
    fun ray(degrees: Float, from: Float, to: Float): Pair<Offset, Offset> {
        val a = Math.toRadians(degrees.toDouble())
        val dx = cos(a).toFloat()
        val dy = sin(a).toFloat()
        return Offset(center.x + dx * from, center.y + dy * from) to Offset(center.x + dx * to, center.y + dy * to)
    }
    for (i in 1..6) {
        val (a, b) = ray(-90f - i * SWEEP_DEGREES / 7, radius * 0.24f, radius * 0.95f)
        drawLine(hatch, a, b, 1.2.dp.toPx(), StrokeCap.Round)
    }
    val (a, b) = ray(-90f, 0f, radius * 0.98f)
    drawLine(edge, a, b, 2.4.dp.toPx(), StrokeCap.Round)
}
