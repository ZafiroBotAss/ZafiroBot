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

// AMOLED: negro puro de fondo y grises neutros; el naranja dorado es lo único que sobresale.
// Se definen todos los roles: lo que falte, Material lo pinta morado. Oscuro por defecto.
private val DarkColors = darkColorScheme(
    primary = Color(0xFFFFA51F),
    onPrimary = Color(0xFF1A0E00),
    primaryContainer = Color(0xFF3D2700),
    onPrimaryContainer = Color(0xFFFFD98A),
    inversePrimary = Color(0xFF8A5200),
    secondary = Color(0xFFFFD36B),
    onSecondary = Color(0xFF231800),
    secondaryContainer = Color(0xFF2E2410),
    onSecondaryContainer = Color(0xFFFFE3A6),
    tertiary = Color(0xFFFFA48C),
    onTertiary = Color(0xFF3F0D00),
    tertiaryContainer = Color(0xFF5C1D0A),
    onTertiaryContainer = Color(0xFFFFDBD1),
    background = Color(0xFF000000),
    onBackground = Color(0xFFF5F2EC),
    surface = Color(0xFF000000),
    onSurface = Color(0xFFF5F2EC),
    surfaceVariant = Color(0xFF1E1E22),
    onSurfaceVariant = Color(0xFFBDB8AF),
    surfaceTint = Color(0xFFFFA51F),
    inverseSurface = Color(0xFFF5F2EC),
    inverseOnSurface = Color(0xFF141416),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF0D0D0F),
    surfaceContainer = Color(0xFF131315),
    surfaceContainerHigh = Color(0xFF1A1A1D),
    surfaceContainerHighest = Color(0xFF242428),
    outline = Color(0xFF7D776D),
    outlineVariant = Color(0xFF2A2A2F),
    error = Color(0xFFFF8A80),
    onError = Color(0xFF450004),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFFFDAD6),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF8A5200),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDDA8),
    onPrimaryContainer = Color(0xFF2C1700),
    inversePrimary = Color(0xFFFFA51F),
    secondary = Color(0xFF775A0B),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFE6AE),
    onSecondaryContainer = Color(0xFF251A00),
    tertiary = Color(0xFFA33D22),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDBD1),
    onTertiaryContainer = Color(0xFF3C0800),
    background = Color(0xFFFCFAF6),
    onBackground = Color(0xFF1C1B19),
    surface = Color(0xFFFCFAF6),
    onSurface = Color(0xFF1C1B19),
    surfaceVariant = Color(0xFFECE7DE),
    onSurfaceVariant = Color(0xFF4F4A42),
    surfaceTint = Color(0xFF8A5200),
    inverseSurface = Color(0xFF31302D),
    inverseOnSurface = Color(0xFFF5F2EC),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF6F3EE),
    surfaceContainer = Color(0xFFF1EDE6),
    surfaceContainerHigh = Color(0xFFEBE6DE),
    surfaceContainerHighest = Color(0xFFE4DFD6),
    outline = Color(0xFF7D776D),
    outlineVariant = Color(0xFFD5CEC2),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
)

/** Naranja a dorado: acciones principales y mensajes propios. Encima va siempre [OnGold]. */
val GoldGradient = Brush.linearGradient(listOf(Color(0xFFFF8A00), Color(0xFFFFB22E), Color(0xFFFFD875)))
val OnGold = Color(0xFF1A0E00)

@OptIn(ExperimentalTextApi::class)
private fun variableFamily(resource: Int, vararg extra: FontVariation.Setting) = FontFamily(
    listOf(400, 500, 600, 700).map { weight ->
        Font(resource, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight), *extra))
    },
)

/** Fraunces para títulos y Manrope para el texto (ambas OFL, ver docs/licenses). */
@OptIn(ExperimentalTextApi::class)
val DisplayFont = variableFamily(R.font.fraunces, FontVariation.Setting("opsz", 24f))

/** Fraunces afinada para leer respuestas largas. */
@OptIn(ExperimentalTextApi::class)
val ReadingFont = variableFamily(R.font.fraunces, FontVariation.Setting("opsz", 14f))
val TextFont = variableFamily(R.font.manrope)

// Sin ligaduras ("fi" dejaba la i de Z4firo sin punto) y con cifras alineadas en los títulos.
private val ZafiroTypography = Typography().run {
    fun TextStyle.display() = copy(fontFamily = DisplayFont, fontWeight = FontWeight.Medium, fontFeatureSettings = "liga 0, lnum")
    fun TextStyle.text() = copy(fontFamily = TextFont, fontFeatureSettings = "liga 0")
    fun TextStyle.strong() = text().copy(fontWeight = FontWeight.SemiBold)
    Typography(
        displayLarge = displayLarge.display(),
        displayMedium = displayMedium.display(),
        displaySmall = displaySmall.display(),
        headlineLarge = headlineLarge.display().copy(letterSpacing = (-0.5).sp),
        headlineMedium = headlineMedium.display().copy(letterSpacing = (-0.4).sp),
        headlineSmall = headlineSmall.display(),
        titleLarge = titleLarge.display().copy(letterSpacing = (-0.2).sp),
        titleMedium = titleMedium.strong(),
        titleSmall = titleSmall.strong(),
        bodyLarge = bodyLarge.text().copy(letterSpacing = 0.1.sp),
        bodyMedium = bodyMedium.text().copy(lineHeight = 22.sp),
        bodySmall = bodySmall.text(),
        labelLarge = labelLarge.strong(),
        labelMedium = labelMedium.strong(),
        labelSmall = labelSmall.text(),
    )
}

/** Esquinas amplias y coherentes en toda la app. */
private val ZafiroShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(Radius.chip),
    medium = RoundedCornerShape(Radius.control),
    large = RoundedCornerShape(Radius.card),
    extraLarge = RoundedCornerShape(Radius.sheet),
)

/** Separaciones en múltiplos de 4. */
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
