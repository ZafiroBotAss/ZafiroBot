package com.dremarc.zafiro.ui.theme

import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.material3.Shapes
import androidx.compose.foundation.shape.RoundedCornerShape
import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

// Paleta del usuario: #003049 azul noche, #D62828 rojo, #F77F00 naranja, #FCBF49 amarillo.
// Se definen todos los roles: lo que falte, Material lo pinta morado. Oscuro por defecto.
private val DarkColors = darkColorScheme(
    primary = Color(0xFFF77F00),
    onPrimary = Color(0xFF1F0F00),
    primaryContainer = Color(0xFF944B00),
    onPrimaryContainer = Color(0xFFFFFFFF),
    inversePrimary = Color(0xFF9A4F00),
    secondary = Color(0xFFFCBF49),
    onSecondary = Color(0xFF2A1D00),
    secondaryContainer = Color(0xFF5C4300),
    onSecondaryContainer = Color(0xFFFFE7B0),
    tertiary = Color(0xFFFFA8A0),
    onTertiary = Color(0xFF4A0508),
    tertiaryContainer = Color(0xFF8F1A1C),
    onTertiaryContainer = Color(0xFFFFE0DD),
    background = Color(0xFF001B2A),
    onBackground = Color(0xFFF3F1EC),
    surface = Color(0xFF001B2A),
    onSurface = Color(0xFFF3F1EC),
    surfaceVariant = Color(0xFF103E58),
    onSurfaceVariant = Color(0xFFC3D3DE),
    surfaceTint = Color(0xFFF77F00),
    inverseSurface = Color(0xFFF3F1EC),
    inverseOnSurface = Color(0xFF002235),
    surfaceContainerLowest = Color(0xFF001420),
    surfaceContainerLow = Color(0xFF002438),
    surfaceContainer = Color(0xFF003049),
    surfaceContainerHigh = Color(0xFF06354F),
    surfaceContainerHighest = Color(0xFF0D3A52),
    outline = Color(0xFF7592A6),
    outlineVariant = Color(0xFF1D4C68),
    error = Color(0xFFFF9A92),
    onError = Color(0xFF4A0003),
    errorContainer = Color(0xFFD62828),
    onErrorContainer = Color(0xFFFFFFFF),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF003049),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFCBF49),
    onPrimaryContainer = Color(0xFF002235),
    inversePrimary = Color(0xFFF77F00),
    secondary = Color(0xFF8F4900),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFDDB5),
    onSecondaryContainer = Color(0xFF3A1D00),
    tertiary = Color(0xFFB01E1E),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDAD6),
    onTertiaryContainer = Color(0xFF410002),
    background = Color(0xFFFFFAF2),
    onBackground = Color(0xFF002235),
    surface = Color(0xFFFFFAF2),
    onSurface = Color(0xFF002235),
    surfaceVariant = Color(0xFFF3E9D8),
    onSurfaceVariant = Color(0xFF3F5666),
    surfaceTint = Color(0xFF003049),
    inverseSurface = Color(0xFF003049),
    inverseOnSurface = Color(0xFFFFFAF2),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFDF3E4),
    surfaceContainer = Color(0xFFF9ECD9),
    surfaceContainerHigh = Color(0xFFF4E5CF),
    surfaceContainerHighest = Color(0xFFEEDDC4),
    outline = Color(0xFF6C7E8A),
    outlineVariant = Color(0xFFDCCBB0),
    error = Color(0xFFC11F1F),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
)

// Títulos con más peso para marcar jerarquía. Sin ligaduras: "fi" dejaba la i de Z4firo sin punto.
private val ZafiroTypography = Typography().run {
    fun TextStyle.title() = copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "liga 0")
    copy(
        headlineLarge = headlineLarge.title().copy(letterSpacing = (-0.5).sp),
        headlineMedium = headlineMedium.title().copy(letterSpacing = (-0.4).sp),
        headlineSmall = headlineSmall.title().copy(letterSpacing = (-0.2).sp),
        titleLarge = titleLarge.title().copy(letterSpacing = (-0.2).sp),
        titleMedium = titleMedium.title(),
        titleSmall = titleSmall.title(),
    )
}

/** Esquinas amplias y coherentes en toda la app. */
private val ZafiroShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** Separaciones en múltiplos de 4. */
object Spacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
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
    MaterialTheme(
        colorScheme = colors,
        typography = ZafiroTypography,
        shapes = ZafiroShapes,
        content = content,
    )
}
