package com.dremarc.zafiro.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Hoja negra como 0xAARRGGBB, igual que [ArenaHex] con la blanca: las pruebas miden su contraste sin Compose. */
internal object NightHex {
    const val SHEET = 0xFF0D0E0FL
    const val GRID = 0xFF1B222DL
    const val FIELD = 0xFF141619L
    const val FIELD_DEEP = 0xFF1C1F24L
    const val INK = 0xFFF0EEE1L
    const val DIM = 0xFFA09E95L
    const val FAINT = 0xFF70706CL
    const val RULE = 0xFF3A3D42L
    const val SAPPHIRE = 0xFF7FAEFFL
    const val SAPPHIRE_DIM = 0xFF345896L
    const val SAPPHIRE_WASH = 0xFF17243EL
    const val ON_SAPPHIRE = 0xFF0B1020L
    const val ERROR = 0xFFF0887AL
    const val ERROR_WASH = 0xFF3B1B18L
}

/** Lo que cambia entre la hoja negra y la blanca. Se dibuja encima con los trazos de ui/common/Pencil.kt. */
@Immutable
class PaperColors(
    val sheet: Color,
    /** Cuadrícula del cuaderno. */
    val grid: Color,
    /** Relleno apenas más claro de cajas y campos. */
    val field: Color,
    val fieldDeep: Color,
    /** Trazo y texto principales. */
    val ink: Color,
    val dim: Color,
    /** Trazo suave: cajas secundarias. Nunca para texto. */
    val faint: Color,
    val rule: Color,
    /** Azul del pez: lo activo y lo que se pulsa. */
    val sapphire: Color,
    val sapphireDim: Color,
    val sapphireWash: Color,
    val onSapphire: Color,
    val error: Color,
    val errorWash: Color,
)

val BlackPaper = PaperColors(
    sheet = Color(NightHex.SHEET),
    grid = Color(NightHex.GRID),
    field = Color(NightHex.FIELD),
    fieldDeep = Color(NightHex.FIELD_DEEP),
    ink = Color(NightHex.INK),
    dim = Color(NightHex.DIM),
    faint = Color(NightHex.FAINT),
    rule = Color(NightHex.RULE),
    sapphire = Color(NightHex.SAPPHIRE),
    sapphireDim = Color(NightHex.SAPPHIRE_DIM),
    sapphireWash = Color(NightHex.SAPPHIRE_WASH),
    onSapphire = Color(NightHex.ON_SAPPHIRE),
    error = Color(NightHex.ERROR),
    errorWash = Color(NightHex.ERROR_WASH),
)

val WhitePaper = PaperColors(
    sheet = Color(ArenaHex.BACKGROUND),
    grid = Color(ArenaHex.GRID),
    field = Color(ArenaHex.CARD),
    fieldDeep = Color(ArenaHex.SAND),
    ink = Color(ArenaHex.INK),
    dim = Color(Contrast.over(ArenaHex.INK, ArenaHex.BACKGROUND, ArenaHex.TEXT_SECONDARY_ALPHA)),
    faint = Color(ArenaHex.FAINT),
    rule = Color(ArenaHex.RULE),
    sapphire = Color(ArenaHex.ACCENT_TEXT),
    sapphireDim = Color(ArenaHex.ACCENT_DIM),
    sapphireWash = Color(ArenaHex.ACCENT_SOFT),
    onSapphire = Color(ArenaHex.ON_ACCENT),
    error = Color(ArenaHex.ERROR),
    errorWash = Color(ArenaHex.ERROR_SOFT),
)

/** La hoja sobre la que se está dibujando. La pone [ZafiroTheme]; la Terminal la cambia siempre a la negra. */
val LocalPaper: ProvidableCompositionLocal<PaperColors> = staticCompositionLocalOf { WhitePaper }
