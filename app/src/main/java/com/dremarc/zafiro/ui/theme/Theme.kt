package com.dremarc.zafiro.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.dremarc.zafiro.R

/** Todos los roles salen de la hoja: lo que falte, Material lo pinta morado. */
private fun paperScheme(paper: PaperColors, dark: Boolean): ColorScheme {
    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = paper.sapphire,
        onPrimary = paper.onSapphire,
        primaryContainer = paper.sapphireWash,
        onPrimaryContainer = paper.sapphire,
        inversePrimary = paper.sapphireDim,
        secondary = paper.dim,
        onSecondary = paper.sheet,
        secondaryContainer = paper.sapphireWash,
        onSecondaryContainer = paper.ink,
        tertiary = paper.sapphire,
        onTertiary = paper.onSapphire,
        tertiaryContainer = paper.sapphireWash,
        onTertiaryContainer = paper.ink,
        background = paper.sheet,
        onBackground = paper.ink,
        surface = paper.sheet,
        onSurface = paper.ink,
        surfaceVariant = paper.fieldDeep,
        onSurfaceVariant = paper.dim,
        surfaceTint = paper.sapphire,
        inverseSurface = paper.ink,
        inverseOnSurface = paper.sheet,
        surfaceBright = paper.fieldDeep,
        surfaceDim = paper.sheet,
        surfaceContainerLowest = paper.sheet,
        surfaceContainerLow = paper.sheet,
        surfaceContainer = paper.field,
        surfaceContainerHigh = paper.field,
        surfaceContainerHighest = paper.fieldDeep,
        outline = paper.faint,
        outlineVariant = paper.rule,
        error = paper.error,
        onError = paper.sheet,
        errorContainer = paper.errorWash,
        onErrorContainer = paper.ink,
    )
}

private val BlackColors = paperScheme(BlackPaper, dark = true)
private val WhiteColors = paperScheme(WhitePaper, dark = false)

/** Colores fijos de la Terminal: siempre negra, también con la hoja blanca. */
internal val TerminalColorScheme get() = BlackColors
internal val TerminalBackground = Color(0xFF060708)
internal val TerminalBar = Color(0xFF060708)

/** Encima del orbe azul. */
val OnSapphire = Color(0xFF020A1F)

/** Gochi Hand (OFL, ver docs/licenses): títulos y marca, como escritos con lápiz grueso. */
val TitleHand = FontFamily(Font(R.font.gochi_hand, FontWeight.Normal))

/** Patrick Hand (OFL, ver docs/licenses): lectura, botones y etiquetas. */
val BodyHand = FontFamily(Font(R.font.patrick_hand, FontWeight.Normal))

// Letra a mano: un solo peso (sin negrita inventada) y un punto más grande, porque su altura es menor.
private val PaperTypography = Typography().run {
    fun TextStyle.title(size: Int, line: Int) =
        copy(fontFamily = TitleHand, fontWeight = FontWeight.Normal, fontSize = size.sp, lineHeight = line.sp, letterSpacing = 0.sp)
    fun TextStyle.body(size: Int, line: Int) =
        copy(fontFamily = BodyHand, fontWeight = FontWeight.Normal, fontSize = size.sp, lineHeight = line.sp, letterSpacing = 0.sp)
    Typography(
        displayLarge = displayLarge.title(54, 60),
        displayMedium = displayMedium.title(46, 52),
        displaySmall = displaySmall.title(38, 44),
        headlineLarge = headlineLarge.title(36, 42),
        headlineMedium = headlineMedium.title(32, 38),
        headlineSmall = headlineSmall.title(28, 34),
        titleLarge = titleLarge.title(28, 34),
        titleMedium = titleMedium.body(20, 26),
        titleSmall = titleSmall.body(18, 24),
        bodyLarge = bodyLarge.body(18, 25),
        bodyMedium = bodyMedium.body(17, 23),
        bodySmall = bodySmall.body(15, 20),
        labelLarge = labelLarge.body(17, 22),
        labelMedium = labelMedium.body(15, 20),
        labelSmall = labelSmall.body(14, 18),
    )
}

/** Esquinas casi rectas: las cajas se dibujan a lápiz, no con pastillas. */
private val PaperShapes = Shapes(
    extraSmall = RoundedCornerShape(3.dp),
    small = RoundedCornerShape(Radius.chip),
    medium = RoundedCornerShape(Radius.control),
    large = RoundedCornerShape(Radius.card),
    extraLarge = RoundedCornerShape(Radius.sheet),
)

/** Separaciones sobre una rejilla de 8 dp (4 y 12 como medios pasos). */
object Spacing {
    val grid = 8.dp
    val screenMargin = 20.dp
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
}

@Composable
fun ZafiroTheme(
    darkTheme: Boolean = false,
    tintSystemBars: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) BlackColors else WhiteColors
    val paper = if (darkTheme) BlackPaper else WhitePaper
    val view = LocalView.current
    // Barras del sistema del mismo color que la app, también en tema claro.
    SideEffect {
        if (!tintSystemBars) return@SideEffect
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        window.statusBarColor = colors.background.toArgb()
        window.navigationBarColor = colors.background.toArgb()
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !darkTheme
            isAppearanceLightNavigationBars = !darkTheme
        }
    }
    val reduceMotion = rememberReduceMotion()
    CompositionLocalProvider(LocalReduceMotion provides reduceMotion, LocalPaper provides paper) {
        MaterialTheme(
            colorScheme = colors,
            typography = PaperTypography,
            shapes = PaperShapes,
            content = content,
        )
    }
}
