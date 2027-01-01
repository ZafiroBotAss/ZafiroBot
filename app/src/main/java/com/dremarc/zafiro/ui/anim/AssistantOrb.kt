package com.dremarc.zafiro.ui.anim

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import com.dremarc.zafiro.ui.theme.LocalPaper
import com.dremarc.zafiro.ui.theme.LocalReduceMotion
import com.dremarc.zafiro.voice.VoiceStatus
import kotlinx.coroutines.flow.collectLatest

enum class OrbMode { Idle, Listening, Thinking, Speaking, Error }

data class OrbTargets(
    val mode: OrbMode,
    val thinking: Float,
    val speaking: Float,
    /** Escuchando y pensando, los peces dan vueltas; si no, nadan en el sitio. */
    val spins: Boolean,
    val listening: Boolean,
    val error: Boolean,
)

fun orbTargets(status: VoiceStatus): OrbTargets = when (status) {
    VoiceStatus.Idle -> OrbTargets(OrbMode.Idle, 0f, 0f, spins = false, listening = false, error = false)
    VoiceStatus.Listening -> OrbTargets(OrbMode.Listening, 0f, 0f, spins = true, listening = true, error = false)
    VoiceStatus.Thinking -> OrbTargets(OrbMode.Thinking, 1f, 0f, spins = true, listening = false, error = false)
    VoiceStatus.Speaking -> OrbTargets(OrbMode.Speaking, 0f, 1f, spins = false, listening = false, error = false)
    VoiceStatus.Error -> OrbTargets(OrbMode.Error, 0f, 0f, spins = false, listening = false, error = true)
}

const val ORB_IDLE_MS = 3000
const val ORB_THINKING_MS = 1200
const val ORB_SPEAKING_MS = 900
const val ORB_BLEND_MS = 250

/** Cuánto crecen los peces con tu voz. */
const val ORB_LISTEN_GAIN = 0.06f

/** Sitio que se deja alrededor para que al crecer no se salgan: el mayor latido por la voz. */
internal const val ORB_ROOM = 1.11f

private enum class Seg { Ease, Hold }

private class Key(val t: Float, val v: Float, val seg: Seg)

private val orbEase = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)

private fun wrap(phase: Float): Float = phase - kotlin.math.floor(phase)

private fun sample(keys: List<Key>, phase: Float): Float {
    val t = wrap(phase)
    val i = keys.indexOfLast { it.t <= t }.coerceAtLeast(0)
    val a = keys[i]
    val b = keys.getOrNull(i + 1) ?: return a.v
    val f = ((t - a.t) / (b.t - a.t)).coerceIn(0f, 1f)
    return when (a.seg) {
        Seg.Hold -> a.v
        Seg.Ease -> a.v + (b.v - a.v) * orbEase.transform(f)
    }
}

private fun ease(vararg points: Pair<Float, Float>): List<Key> =
    points.mapIndexed { i, p -> Key(p.first, p.second, if (i == points.lastIndex) Seg.Hold else Seg.Ease) }

private val idleScaleKeys = ease(0f to 1f, 0.5f to 1.04f, 1f to 1f)

private val thinkScaleKeys = ease(0f to 1f, 0.5f to 1.06f, 1f to 1f)

private val speakScaleKeys = ease(
    0f to 1f,
    8f / 54f to 1.06f,
    17f / 54f to 1.015f,
    28f / 54f to 1.085f,
    38f / 54f to 1.02f,
    47f / 54f to 1.05f,
    1f to 1f,
)

fun orbIdleScale(phase: Float): Float = sample(idleScaleKeys, phase)

fun orbThinkingScale(phase: Float): Float = sample(thinkScaleKeys, phase)

fun orbSpeakingScale(phase: Float): Float = sample(speakScaleKeys, phase)

/** Los dos guppys como cara del asistente: nadan siempre, dan vueltas al escuchar y pensar, y laten al hablar. */
@Composable
fun AssistantOrb(status: VoiceStatus, amplitude: () -> Float, modifier: Modifier = Modifier) {
    val reduce = LocalReduceMotion.current
    val targets = orbTargets(status)
    val blend = if (reduce) 0 else ORB_BLEND_MS
    val thinking = animateFloatAsState(targets.thinking, tween(blend), label = "orb-thinking")
    val speaking = animateFloatAsState(targets.speaking, tween(blend), label = "orb-speaking")
    val spin = animateFloatAsState(if (targets.spins) 1f else 0f, tween(blend), label = "orb-spin")
    val elapsed = remember { mutableLongStateOf(0L) }
    val turn = remember { mutableFloatStateOf(0f) }
    if (!reduce) {
        LaunchedEffect(Unit) {
            var last = withInfiniteAnimationFrameMillis { it }
            while (true) {
                withInfiniteAnimationFrameMillis { now ->
                    // Solo cada ~30 cuadros por segundo; `last` no avanza entre medias, así el tiempo no se pierde.
                    if (now - last < FRAME_MS) return@withInfiniteAnimationFrameMillis
                    // El giro se suma de a poco: al parar se quedan donde están, sin saltar.
                    turn.floatValue = (turn.floatValue - GuppyGeometry.TAU * (now - last) / TURN_MS * spin.value) % GuppyGeometry.TAU
                    elapsed.longValue += now - last
                    last = now
                }
            }
        }
    }

    val level = remember { Animatable(0f) }
    LaunchedEffect(targets.listening, reduce) {
        snapshotFlow { if (targets.listening) amplitude().coerceIn(0f, 1f) else 0f }.collectLatest {
            if (reduce) level.snapTo(it) else level.animateTo(it, tween(120))
        }
    }

    val paper = LocalPaper.current
    val colors = remember(paper, targets.error) { if (targets.error) paper.guppiesInTrouble() else paper.guppies() }
    val pen = remember { GuppyPen() }

    Canvas(modifier) {
        val wT = thinking.value.coerceIn(0f, 1f)
        val wS = speaking.value.coerceIn(0f, 1f)
        val wI = (1f - wT - wS).coerceIn(0f, 1f)
        val now = elapsed.longValue
        val pulse = wI * orbIdleScale(now / ORB_IDLE_MS.toFloat()) +
            wT * orbThinkingScale(now / ORB_THINKING_MS.toFloat()) +
            wS * orbSpeakingScale(now / ORB_SPEAKING_MS.toFloat())
        val reach = size.minDimension / 2 / ORB_ROOM * pulse * (1f + level.value * ORB_LISTEN_GAIN)
        pen.pair(this, center, reach, if (reduce) StillPisces else swimmingPose(now, turn.floatValue), colors)
    }
}
