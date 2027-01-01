package com.dremarc.zafiro.ui.anim

import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.ui.theme.LocalPaper
import com.dremarc.zafiro.ui.theme.LocalReduceMotion

/** Cargando: dos guppys a lápiz que nadan en círculo mientras el trazo se redibuja. Sin [animating], el dibujo quieto. */
@Composable
fun PiscesLoader(modifier: Modifier = Modifier, size: Dp = 32.dp, animating: Boolean = true) {
    val moving = animating && !LocalReduceMotion.current
    val paper = LocalPaper.current
    val colors = remember(paper) { paper.guppies() }
    val pen = remember { GuppyPen() }
    val elapsed = remember { mutableLongStateOf(0L) }
    if (moving) {
        LaunchedEffect(Unit) {
            val start = withInfiniteAnimationFrameMillis { it }
            var drawn = -FRAME_MS
            while (true) withInfiniteAnimationFrameMillis {
                if (it - drawn >= FRAME_MS) {
                    drawn = it
                    elapsed.longValue = it - start
                }
            }
        }
    }
    val label = tr("Cargando")
    Canvas(modifier.size(size).semantics { contentDescription = label }) {
        // El tiempo se lee solo al dibujar: nadar no recompone.
        val pose = if (moving) loadingPose(elapsed.longValue) else StillPisces
        pen.pair(this, center, this.size.minDimension / 2, pose, colors)
    }
}
