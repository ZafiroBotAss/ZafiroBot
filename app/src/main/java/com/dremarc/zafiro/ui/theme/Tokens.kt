package com.dremarc.zafiro.ui.theme

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

object Radius {
    val chip = 14.dp
    val control = 16.dp
    val card = 18.dp
    val sheet = 20.dp
}

/** Tema claro Arena: colores, medidas de tarjeta y logo. Las pantallas leen de aquí o de MaterialTheme, nunca literales. */
object Arena {
    val background = Color(ArenaHex.BACKGROUND)
    val sand = Color(ArenaHex.SAND)
    val sandDeep = Color(ArenaHex.SAND_DEEP)
    val card = Color(ArenaHex.CARD)
    val textPrimary = Color(ArenaHex.INK)
    /** Tinta al 66 % (el 60 % del diseño daba 3,99:1; con 66 % pasa 4,5:1 sobre fondo, tarjeta y arena). */
    val textSecondary = Color(ArenaHex.INK).copy(alpha = ArenaHex.TEXT_SECONDARY_ALPHA)
    val border = Color(ArenaHex.INK).copy(alpha = ArenaHex.BORDER_ALPHA)
    /** Terracota de marca: decoración, iconos y texto grande. Con texto blanco encima usar [accentFilled]. */
    val accent = Color(ArenaHex.ACCENT)
    /** Terracota algo más oscura para fondos de botón y pestaña activa con texto [onAccent] (4,6:1). */
    val accentFilled = Color(ArenaHex.ACCENT_FILLED)
    /** Terracota para texto pequeño sobre fondo claro (4,9:1). */
    val accentText = Color(ArenaHex.ACCENT_TEXT)
    val accentSoft = Color(ArenaHex.ACCENT_SOFT)
    val onAccent = Color(ArenaHex.ON_ACCENT)
    val error = Color(ArenaHex.ERROR)
    val errorSoft = Color(ArenaHex.ERROR_SOFT)
    val fishBlue = Glow.neon
    val fishCyan = Glow.cyan

    val cardRadius = 20.dp
    val cardShape = RoundedCornerShape(cardRadius)
    val borderWidth = 1.dp
    const val borderAlpha = ArenaHex.BORDER_ALPHA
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
