package com.dremarc.zafiro.ui.theme

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

object Radius {
    val chip = 4.dp
    val control = 4.dp
    val card = 4.dp
    val sheet = 4.dp
}

/**
 * Atajos a la hoja actual ([LocalPaper]), negra o blanca. El nombre viene del tema claro anterior.
 * Las pantallas leen de aquí, de [LocalPaper] o de MaterialTheme, nunca literales.
 */
object Arena {
    val background: Color @Composable @ReadOnlyComposable get() = LocalPaper.current.sheet
    val sand: Color @Composable @ReadOnlyComposable get() = LocalPaper.current.fieldDeep
    val card: Color @Composable @ReadOnlyComposable get() = LocalPaper.current.field
    val textPrimary: Color @Composable @ReadOnlyComposable get() = LocalPaper.current.ink
    val textSecondary: Color @Composable @ReadOnlyComposable get() = LocalPaper.current.dim
    val border: Color @Composable @ReadOnlyComposable get() = LocalPaper.current.rule
    /** Azul para rellenos con texto [onAccent] encima. */
    val accentFilled: Color @Composable @ReadOnlyComposable get() = LocalPaper.current.sapphire
    /** Azul para texto pequeño, iconos y enlaces sobre la hoja. */
    val accentText: Color @Composable @ReadOnlyComposable get() = LocalPaper.current.sapphire
    val accentSoft: Color @Composable @ReadOnlyComposable get() = LocalPaper.current.sapphireWash
    val onAccent: Color @Composable @ReadOnlyComposable get() = LocalPaper.current.onSapphire
    val error: Color @Composable @ReadOnlyComposable get() = LocalPaper.current.error

    /** Casi recto, como un rectángulo hecho a mano. */
    val cardRadius = 4.dp
    val cardShape = RoundedCornerShape(cardRadius)
    val borderWidth = 1.dp
}

object Elevation {
    val flat = 0.dp
    val raised = 2.dp
    val floating = 8.dp
}

object Glow {
    /** Azul zafiro neón. */
    val neon = Color(0xFF4D8DFF)
    val cyan = Color(0xFF22D3EE)
    val violet = Color(0xFFA78BFA)
    const val soft = 0.16f
    const val strong = 0.40f
}

object Motion {
    const val Instant = 90
    const val Short = 160
    const val Medium = 280
    const val Long = 420
    val Standard = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val Decelerate = CubicBezierEasing(0f, 0f, 0f, 1f)
    val Accelerate = CubicBezierEasing(0.3f, 0f, 1f, 1f)

    fun <T> press(): SpringSpec<T> = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium)
    fun <T> settle(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = Spring.StiffnessMediumLow)
}

val LocalReduceMotion: ProvidableCompositionLocal<Boolean> = compositionLocalOf { false }

internal fun animationsDisabled(context: Context): Boolean = runCatching {
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
}.getOrDefault(false)

@Composable
internal fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) { animationsDisabled(context) }
}
