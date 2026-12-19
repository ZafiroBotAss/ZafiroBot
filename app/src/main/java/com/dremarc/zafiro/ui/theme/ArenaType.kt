package com.dremarc.zafiro.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.dremarc.zafiro.R

@OptIn(ExperimentalTextApi::class)
private fun weightedFamily(resource: Int, weights: List<Int>) = FontFamily(
    weights.map { weight ->
        Font(resource, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))
    },
)

/** Newsreader, serif de libro (OFL, ver docs/licenses): títulos y saludos del tema Arena. */
val ArenaSerif = weightedFamily(R.font.newsreader, listOf(400, 500, 600))

/** Inter (OFL, ver docs/licenses): cuerpo, etiquetas e interfaz del tema Arena. */
val ArenaSans = weightedFamily(R.font.inter, listOf(400, 500, 600, 700))

internal val ArenaTypography = Typography().run {
    fun TextStyle.serif(weight: FontWeight = FontWeight.Medium) = copy(fontFamily = ArenaSerif, fontWeight = weight)
    fun TextStyle.sans(weight: FontWeight? = null) = copy(fontFamily = ArenaSans, fontWeight = weight ?: fontWeight)
    Typography(
        displayLarge = displayLarge.serif(),
        displayMedium = displayMedium.serif(),
        displaySmall = displaySmall.serif(),
        headlineLarge = headlineLarge.serif().copy(fontSize = 32.sp, lineHeight = 40.sp),
        headlineMedium = headlineMedium.serif().copy(fontSize = 28.sp, lineHeight = 36.sp),
        headlineSmall = headlineSmall.serif().copy(fontSize = 24.sp, lineHeight = 32.sp),
        titleLarge = titleLarge.serif().copy(fontSize = 22.sp, lineHeight = 28.sp),
        titleMedium = titleMedium.serif().copy(fontSize = 18.sp, lineHeight = 24.sp, letterSpacing = 0.sp),
        titleSmall = titleSmall.sans(FontWeight.SemiBold),
        bodyLarge = bodyLarge.sans(FontWeight.Normal).copy(fontSize = 16.sp, lineHeight = 24.sp),
        bodyMedium = bodyMedium.sans(FontWeight.Normal).copy(fontSize = 14.sp, lineHeight = 21.sp),
        bodySmall = bodySmall.sans(FontWeight.Normal).copy(fontSize = 12.sp, lineHeight = 18.sp),
        labelLarge = labelLarge.sans(FontWeight.SemiBold),
        labelMedium = labelMedium.sans(FontWeight.Medium),
        labelSmall = labelSmall.sans(FontWeight.Medium),
    )
}
