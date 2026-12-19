package com.dremarc.zafiro.ui.chat.components

import android.provider.Settings
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.dremarc.zafiro.domain.chat.StreamActivity
import com.dremarc.zafiro.domain.chat.statusText
import com.dremarc.zafiro.ui.common.EngineLogo
import com.dremarc.zafiro.ui.common.engineNamed
import kotlinx.coroutines.delay

private const val FIRST_TICK_MS = 300L
private const val TICK_MS = 1000L
private const val PULSE_MS = 1100

@Composable
fun ThinkingIndicator(activity: StreamActivity, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val animate = remember(context) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
    }
    var snapshot by remember(activity) { mutableStateOf(activity.snapshot()) }
    LaunchedEffect(activity) {
        delay(FIRST_TICK_MS)
        while (true) {
            snapshot = activity.snapshot()
            delay(TICK_MS)
        }
    }
    val pulse = if (animate) {
        rememberInfiniteTransition(label = "thinking").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(PULSE_MS, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "pulse",
        )
    } else {
        null
    }
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        EngineLogo(
            engine = engineNamed(snapshot.engine),
            size = 28.dp,
            modifier = Modifier.graphicsLayer {
                val p = pulse?.value ?: 1f
                alpha = 0.55f + 0.45f * p
                scaleX = 0.94f + 0.08f * p
                scaleY = scaleX
            },
        )
        Text(
            snapshot.statusText(),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
