package com.dremarc.zafiro.ui.theme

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

// Paleta zafiro completa: lo que no se define aquí, Material lo pinta morado.
// Dark is the default: near-black background with soft white text.
private val DarkColors = darkColorScheme(
    primary = Color(0xFF9DBBFF),
    onPrimary = Color(0xFF062A66),
    primaryContainer = Color(0xFF1C3A6E),
    onPrimaryContainer = Color(0xFFDAE6FF),
    inversePrimary = Color(0xFF2B5CD6),
    secondary = Color(0xFFAFC6EE),
    onSecondary = Color(0xFF173056),
    secondaryContainer = Color(0xFF24395C),
    onSecondaryContainer = Color(0xFFD8E5FF),
    tertiary = Color(0xFF7FD6E8),
    onTertiary = Color(0xFF00363F),
    tertiaryContainer = Color(0xFF0F4A56),
    onTertiaryContainer = Color(0xFFB8EEFA),
    background = Color(0xFF0A0D14),
    onBackground = Color(0xFFE5E9F2),
    surface = Color(0xFF0A0D14),
    onSurface = Color(0xFFE5E9F2),
    surfaceVariant = Color(0xFF1B2230),
    onSurfaceVariant = Color(0xFFB4BED0),
    surfaceTint = Color(0xFF9DBBFF),
    inverseSurface = Color(0xFFE5E9F2),
    inverseOnSurface = Color(0xFF171C26),
    surfaceContainerLowest = Color(0xFF070910),
    surfaceContainerLow = Color(0xFF10151F),
    surfaceContainer = Color(0xFF141A26),
    surfaceContainerHigh = Color(0xFF1A2130),
    surfaceContainerHighest = Color(0xFF222A3B),
    outline = Color(0xFF5C6880),
    outlineVariant = Color(0xFF2C3547),
    error = Color(0xFFFFB4AB),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF2456C8),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD9E5FF),
    onPrimaryContainer = Color(0xFF0A2761),
    inversePrimary = Color(0xFFADC6FF),
    secondary = Color(0xFF46608C),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD6E3FA),
    onSecondaryContainer = Color(0xFF12294D),
    tertiary = Color(0xFF00687A),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFB3EBF7),
    onTertiaryContainer = Color(0xFF001F26),
    background = Color(0xFFF8FAFF),
    onBackground = Color(0xFF161B26),
    surface = Color(0xFFF8FAFF),
    onSurface = Color(0xFF161B26),
    surfaceVariant = Color(0xFFE5EAF5),
    onSurfaceVariant = Color(0xFF454E60),
    surfaceTint = Color(0xFF2456C8),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF1F5FD),
    surfaceContainer = Color(0xFFEBF0FA),
    surfaceContainerHigh = Color(0xFFE5EBF7),
    surfaceContainerHighest = Color(0xFFDFE6F3),
    outline = Color(0xFF737D91),
    outlineVariant = Color(0xFFC5CDDD),
)

// Sin ligaduras en títulos: "fi" dejaba la i de Z4firo sin punto.
private val ZafiroTypography = Typography().run {
    copy(
        headlineMedium = headlineMedium.copy(fontFeatureSettings = "liga 0"),
        titleLarge = titleLarge.copy(fontFeatureSettings = "liga 0"),
    )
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
    MaterialTheme(colorScheme = colors, typography = ZafiroTypography, content = content)
}
