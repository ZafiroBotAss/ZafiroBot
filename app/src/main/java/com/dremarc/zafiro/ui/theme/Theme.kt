package com.dremarc.zafiro.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.dremarc.zafiro.R

// Oscuro futurista: casi negro con matiz azul y neones. Zafiro eléctrico (primario), cian y violeta.
// Se definen todos los roles: lo que falte, Material lo pinta morado. Oscuro por defecto.
private val DarkColors = darkColorScheme(
    primary = Color(0xFF4D8DFF),
    onPrimary = Color(0xFF020A1F),
    primaryContainer = Color(0xFF0F2A66),
    onPrimaryContainer = Color(0xFFD3E2FF),
    inversePrimary = Color(0xFF1F57D6),
    secondary = Color(0xFF22D3EE),
    onSecondary = Color(0xFF00222A),
    secondaryContainer = Color(0xFF0A3440),
    onSecondaryContainer = Color(0xFFBDF4FF),
    tertiary = Color(0xFFA78BFA),
    onTertiary = Color(0xFF1D0B4A),
    tertiaryContainer = Color(0xFF34267A),
    onTertiaryContainer = Color(0xFFE6DEFF),
    background = Color(0xFF05070D),
    onBackground = Color(0xFFE8EEFC),
    surface = Color(0xFF05070D),
    onSurface = Color(0xFFE8EEFC),
    surfaceVariant = Color(0xFF151D30),
    onSurfaceVariant = Color(0xFFA9B6D3),
    surfaceTint = Color(0xFF4D8DFF),
    inverseSurface = Color(0xFFE8EEFC),
    inverseOnSurface = Color(0xFF0B1020),
    surfaceContainerLowest = Color(0xFF03050A),
    surfaceContainerLow = Color(0xFF0A0F1B),
    surfaceContainer = Color(0xFF0E1525),
    surfaceContainerHigh = Color(0xFF141D32),
    surfaceContainerHighest = Color(0xFF1C2742),
    outline = Color(0xFF6F7FA5),
    outlineVariant = Color(0xFF22304F),
    error = Color(0xFFFF6B81),
    onError = Color(0xFF4A0010),
    errorContainer = Color(0xFF7A1226),
    onErrorContainer = Color(0xFFFFD9DF),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF1F57D6),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD3E2FF),
    onPrimaryContainer = Color(0xFF001A4D),
    inversePrimary = Color(0xFF4D8DFF),
    secondary = Color(0xFF00677A),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFBDF4FF),
    onSecondaryContainer = Color(0xFF001F26),
    tertiary = Color(0xFF5B3FC4),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFE6DEFF),
    onTertiaryContainer = Color(0xFF1A0A52),
    background = Color(0xFFF6F8FE),
    onBackground = Color(0xFF0B1020),
    surface = Color(0xFFF6F8FE),
    onSurface = Color(0xFF0B1020),
    surfaceVariant = Color(0xFFE3E8F5),
    onSurfaceVariant = Color(0xFF414B63),
    surfaceTint = Color(0xFF1F57D6),
    inverseSurface = Color(0xFF1B2236),
    inverseOnSurface = Color(0xFFE8EEFC),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEFF3FC),
    surfaceContainer = Color(0xFFE8EDF9),
    surfaceContainerHigh = Color(0xFFE1E7F5),
    surfaceContainerHighest = Color(0xFFD9E0F1),
    outline = Color(0xFF6F7FA5),
    outlineVariant = Color(0xFFC3CCE2),
    error = Color(0xFFBA1A2E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFD9DF),
    onErrorContainer = Color(0xFF410010),
)

/** Zafiro a cian neón: acciones principales y mensajes propios. Encima va siempre [OnSapphire]. */
val SapphireGradient = Brush.linearGradient(listOf(Color(0xFF3F7DFF), Color(0xFF4D8DFF), Color(0xFF22D3EE)))
val OnSapphire = Color(0xFF020A1F)

/** Nombres anteriores, conservados para que el resto de pantallas compile. */
val GoldGradient = SapphireGradient
val OnGold = OnSapphire

@OptIn(ExperimentalTextApi::class)
private fun variableFamily(resource: Int, vararg extra: FontVariation.Setting) = FontFamily(
    listOf(400, 500, 600, 700, 800).map { weight ->
        Font(resource, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight), *extra))
    },
)

/** Manrope, sans geométrica (OFL, ver docs/licenses), para todo: títulos, lectura e interfaz. */
val TextFont = variableFamily(R.font.manrope)
val DisplayFont = TextFont
val ReadingFont = TextFont

// Sin ligaduras ("fi" dejaba la i de Z4firo sin punto), cifras alineadas y tracking algo negativo en títulos.
private val ZafiroTypography = Typography().run {
    fun TextStyle.display() = copy(fontFamily = DisplayFont, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "liga 0, lnum")
    fun TextStyle.text() = copy(fontFamily = TextFont, fontFeatureSettings = "liga 0")
    fun TextStyle.strong() = text().copy(fontWeight = FontWeight.SemiBold)
    Typography(
        displayLarge = displayLarge.display().copy(letterSpacing = (-0.8).sp),
        displayMedium = displayMedium.display().copy(letterSpacing = (-0.6).sp),
        displaySmall = displaySmall.display().copy(letterSpacing = (-0.5).sp),
        headlineLarge = headlineLarge.display().copy(letterSpacing = (-0.4).sp),
        headlineMedium = headlineMedium.display().copy(letterSpacing = (-0.3).sp),
        headlineSmall = headlineSmall.display().copy(letterSpacing = (-0.2).sp),
        titleLarge = titleLarge.display().copy(letterSpacing = (-0.1).sp),
        titleMedium = titleMedium.strong(),
        titleSmall = titleSmall.strong(),
        bodyLarge = bodyLarge.text().copy(letterSpacing = 0.1.sp),
        bodyMedium = bodyMedium.text().copy(lineHeight = 22.sp),
        bodySmall = bodySmall.text(),
        labelLarge = labelLarge.strong(),
        labelMedium = labelMedium.strong(),
        labelSmall = labelSmall.text().copy(fontWeight = FontWeight.Medium),
    )
}

/** Esquinas contenidas (14 a 20 dp) y coherentes en toda la app. */
private val ZafiroShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(Radius.chip),
    medium = RoundedCornerShape(Radius.control),
    large = RoundedCornerShape(Radius.card),
    extraLarge = RoundedCornerShape(Radius.sheet),
)

/** Separaciones sobre una rejilla de 8 dp (4 y 12 como medios pasos). */
object Spacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
}

@Composable
fun ZafiroTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) DarkColors else LightColors
    val view = LocalView.current
    // Barras del sistema del mismo color que la app, también en tema claro.
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        window.statusBarColor = colors.background.toArgb()
        window.navigationBarColor = colors.background.toArgb()
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !darkTheme
            isAppearanceLightNavigationBars = !darkTheme
        }
    }
    val reduceMotion = rememberReduceMotion()
    CompositionLocalProvider(LocalReduceMotion provides reduceMotion) {
        MaterialTheme(
            colorScheme = colors,
            typography = ZafiroTypography,
            shapes = ZafiroShapes,
            content = content,
        )
    }
}
