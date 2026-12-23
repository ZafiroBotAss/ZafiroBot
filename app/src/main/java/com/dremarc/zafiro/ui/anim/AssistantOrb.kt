package com.dremarc.zafiro.ui.anim

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import com.dremarc.zafiro.ui.theme.LocalReduceMotion
import com.dremarc.zafiro.voice.VoiceStatus
import kotlinx.coroutines.flow.collectLatest

enum class OrbMode { Idle, Listening, Thinking, Speaking, Error }

data class OrbTargets(
    val mode: OrbMode,
    val thinking: Float,
    val speaking: Float,
    val rings: Boolean,
    val listening: Boolean,
    val error: Boolean,
)

fun orbTargets(status: VoiceStatus): OrbTargets = when (status) {
    VoiceStatus.Idle -> OrbTargets(OrbMode.Idle, 0f, 0f, rings = false, listening = false, error = false)
    VoiceStatus.Listening -> OrbTargets(OrbMode.Listening, 0f, 0f, rings = false, listening = true, error = false)
    VoiceStatus.Thinking -> OrbTargets(OrbMode.Thinking, 1f, 0f, rings = true, listening = false, error = false)
    VoiceStatus.Speaking -> OrbTargets(OrbMode.Speaking, 0f, 1f, rings = false, listening = false, error = false)
    VoiceStatus.Error -> OrbTargets(OrbMode.Error, 0f, 0f, rings = false, listening = false, error = true)
}

const val ORB_IDLE_MS = 3000
const val ORB_THINKING_MS = 1200
const val ORB_SPEAKING_MS = 900
const val ORB_BLEND_MS = 250
const val ORB_LISTEN_GAIN = 0.6f

private const val ORB_BODY = 40f
private const val ORB_HIGHLIGHT = 19f
private const val ORB_RING_STROKE = 2.5f
private const val ORB_BOX = 160f
private const val ORB_HIGHLIGHT_ALPHA = 0.9f

private val OrbTerracotta = Color(0xFF2E6BF0) // zafiro (nombre heredado)
private val OrbHighlight = Color(0xFF7FA8FF)

private enum class Seg { Ease, Linear, Hold }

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
        Seg.Linear -> a.v + (b.v - a.v) * f
        Seg.Ease -> a.v + (b.v - a.v) * orbEase.transform(f)
    }
}

private fun ease(vararg points: Pair<Float, Float>): List<Key> =
    points.mapIndexed { i, p -> Key(p.first, p.second, if (i == points.lastIndex) Seg.Hold else Seg.Ease) }

private val idleScaleKeys = ease(0f to 1f, 0.5f to 1.04f, 1f to 1f)
private val idleHxKeys = ease(0f to -12f, 0.5f to -8f, 1f to -12f)
private val idleHyKeys = ease(0f to -14f, 0.5f to -11f, 1f to -14f)

private val thinkScaleKeys = ease(0f to 1f, 0.5f to 1.06f, 1f to 1f)
private val thinkHxKeys = ease(0f to -12f, 0.5f to -9f, 1f to -12f)
private val thinkHyKeys = ease(0f to -14f, 0.5f to -12f, 1f to -14f)

private val speakScaleKeys = ease(
    0f to 1f,
    8f / 54f to 1.06f,
    17f / 54f to 1.015f,
    28f / 54f to 1.085f,
    38f / 54f to 1.02f,
    47f / 54f to 1.05f,
    1f to 1f,
)
private val speakHxKeys = ease(0f to -12f, 14f / 54f to -10f, 27f / 54f to -13f, 41f / 54f to -10f, 1f to -12f)
private val speakHyKeys = ease(0f to -14f, 14f / 54f to -12f, 27f / 54f to -15f, 41f / 54f to -12f, 1f to -14f)

private val ringAScaleKeys = listOf(Key(0f, 1f, Seg.Linear), Key(1f, 1.75f, Seg.Hold))
private val ringAAlphaKeys = listOf(Key(0f, 0f, Seg.Linear), Key(8f / 72f, 0.5f, Seg.Linear), Key(1f, 0f, Seg.Hold))
private val ringBScaleKeys = listOf(
    Key(0f, 1.375f, Seg.Linear),
    Key(0.5f, 1.75f, Seg.Hold),
    Key(37f / 72f, 1.0104f, Seg.Linear),
    Key(1f, 1.375f, Seg.Hold),
)
private val ringBAlphaKeys = listOf(
    Key(0f, 0.281f, Seg.Linear),
    Key(0.5f, 0f, Seg.Linear),
    Key(44f / 72f, 0.5f, Seg.Linear),
    Key(1f, 0.281f, Seg.Hold),
)

fun orbIdleScale(phase: Float): Float = sample(idleScaleKeys, phase)
fun orbIdleHighlight(phase: Float): Offset = Offset(sample(idleHxKeys, phase), sample(idleHyKeys, phase))

fun orbThinkingScale(phase: Float): Float = sample(thinkScaleKeys, phase)
fun orbThinkingHighlight(phase: Float): Offset = Offset(sample(thinkHxKeys, phase), sample(thinkHyKeys, phase))

fun orbSpeakingScale(phase: Float): Float = sample(speakScaleKeys, phase)
fun orbSpeakingHighlight(phase: Float): Offset = Offset(sample(speakHxKeys, phase), sample(speakHyKeys, phase))

fun orbRingScale(ring: Int, phase: Float): Float = sample(if (ring == 0) ringAScaleKeys else ringBScaleKeys, phase)
fun orbRingAlpha(ring: Int, phase: Float): Float = sample(if (ring == 0) ringAAlphaKeys else ringBAlphaKeys, phase)

@Composable
private fun rememberOrbPhase(durationMs: Int, animate: Boolean, label: String): State<Float> {
    if (!animate) return remember { mutableStateOf(0f) }
    return rememberInfiniteTransition(label = label).animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMs, easing = LinearEasing), RepeatMode.Restart),
        label = label,
    )
}

@Composable
fun AssistantOrb(status: VoiceStatus, amplitude: () -> Float, modifier: Modifier = Modifier) {
    val reduce = LocalReduceMotion.current
    val targets = orbTargets(status)
    val blend = if (reduce) 0 else ORB_BLEND_MS
    val thinking = animateFloatAsState(targets.thinking, tween(blend), label = "orb-thinking")
    val speaking = animateFloatAsState(targets.speaking, tween(blend), label = "orb-speaking")
    val ringsOn = animateFloatAsState(if (targets.rings && !reduce) 1f else 0f, tween(blend), label = "orb-rings")
    val idlePhase = rememberOrbPhase(ORB_IDLE_MS, !reduce, "orb-idle")
    val thinkPhase = rememberOrbPhase(ORB_THINKING_MS, !reduce, "orb-think")
    val speakPhase = rememberOrbPhase(ORB_SPEAKING_MS, !reduce, "orb-speak")

    val level = remember { Animatable(0f) }
    LaunchedEffect(targets.listening, reduce) {
        snapshotFlow { if (targets.listening) amplitude() else 0f }.collectLatest {
            if (reduce) level.snapTo(it) else level.animateTo(it, tween(120))
        }
    }

    val base = if (targets.error) MaterialTheme.colorScheme.error else OrbTerracotta
    val highlight = if (targets.error) lerp(base, Color.White, 0.3f) else OrbHighlight

    Canvas(modifier) {
        val u = size.minDimension / ORB_BOX
        val center = Offset(size.width / 2f, size.height / 2f)
        val wT = thinking.value.coerceIn(0f, 1f)
        val wS = speaking.value.coerceIn(0f, 1f)
        val wI = (1f - wT - wS).coerceIn(0f, 1f)
        val pI = idlePhase.value
        val pT = thinkPhase.value
        val pS = speakPhase.value

        val pulse = wI * orbIdleScale(pI) + wT * orbThinkingScale(pT) + wS * orbSpeakingScale(pS)
        val hl = orbIdleHighlight(pI) * wI + orbThinkingHighlight(pT) * wT + orbSpeakingHighlight(pS) * wS
        val scale = pulse * (1f + level.value * ORB_LISTEN_GAIN)

        val ringBlend = ringsOn.value
        if (ringBlend > 0.01f) {
            for (ring in 0..1) {
                val alpha = orbRingAlpha(ring, pT) * ringBlend
                if (alpha > 0.005f) {
                    drawCircle(
                        color = base.copy(alpha = alpha),
                        radius = ORB_BODY * u * orbRingScale(ring, pT),
                        center = center,
                        style = Stroke(width = ORB_RING_STROKE * u),
                    )
                }
            }
        }

        drawCircle(color = base, radius = ORB_BODY * u * scale, center = center)

        val hc = center + hl * (u * scale)
        val hr = ORB_HIGHLIGHT * u * scale
        drawCircle(
            brush = Brush.radialGradient(
                listOf(highlight.copy(alpha = ORB_HIGHLIGHT_ALPHA), highlight.copy(alpha = 0f)),
                center = hc,
                radius = hr,
            ),
            radius = hr,
            center = hc,
        )
    }
}
