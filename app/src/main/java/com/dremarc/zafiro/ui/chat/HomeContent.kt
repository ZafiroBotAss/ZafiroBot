package com.dremarc.zafiro.ui.chat

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.sp
import com.dremarc.zafiro.ui.common.SapphireHueShift
import com.dremarc.zafiro.ui.common.glassStroke
import com.dremarc.zafiro.ui.common.pressScale
import com.dremarc.zafiro.ui.theme.LocalReduceMotion
import com.dremarc.zafiro.ui.theme.Motion
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dremarc.zafiro.R
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.ui.theme.Spacing
import java.util.Calendar

/** Tarjeta con foto de la pantalla de inicio: abre una herramienta. */
/** [hueShift] gira el tono de las fotos doradas heredadas; las imágenes nuevas ya son zafiro y no lo necesitan. */
class HomeCard(
    val title: String,
    val detail: String,
    @DrawableRes val photo: Int,
    val onClick: () -> Unit,
    val hueShift: Boolean = true,
)

/** Saludo según la hora del teléfono. */
internal fun greeting(hour: Int): String = when (hour) {
    in 5..11 -> tr("Buenos días")
    in 12..18 -> tr("Buenas tardes")
    else -> tr("Buenas noches")
}

/**
 * Inicio: foto y saludo arriba, herramientas en un carrusel y sugerencias al alcance del pulgar.
 * [insets] deja libre el hueco de las barras acrílicas, que flotan por encima.
 */
@Composable
fun HomeContent(
    cards: List<HomeCard>,
    onSuggestion: (String) -> Unit,
    insets: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val reduce = LocalReduceMotion.current
    val entered = remember { Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(Unit) {
        entered.animateTo(1f, tween(if (reduce) Motion.Short else Motion.Long, easing = Motion.Decelerate))
    }
    val suggestions = listOf(
        tr("Explícame algo difícil con un ejemplo"),
        tr("Avisa por WhatsApp que llego tarde"),
        "/imagine " + tr("un zafiro brillante"),
    )
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(insets)
            .padding(vertical = Spacing.sm)
            .graphicsLayer {
                alpha = entered.value
                translationY = (1f - entered.value) * 16.dp.toPx()
            },
        verticalArrangement = Arrangement.spacedBy(Spacing.xl),
    ) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().height(210.dp)) {
                Image(
                    painterResource(R.drawable.photo_hero),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    colorFilter = SapphireHueShift,
                    modifier = Modifier.fillMaxSize(),
                )
                // Funde la foto con el fondo para que no se vea un rectángulo.
                val back = MaterialTheme.colorScheme.background
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(0f to back, 0.25f to Color.Transparent, 0.65f to Color.Transparent, 1f to back),
                    ),
                )
            }
            Text(
                greeting(hour),
                style = MaterialTheme.typography.displaySmall.copy(letterSpacing = (-0.6).sp),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = Spacing.xl).semantics { heading() },
            )
            Text(
                tr("¿Qué resolvemos hoy?"),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = Spacing.xl, vertical = Spacing.sm),
            )
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = Spacing.lg),
            horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
        ) {
            items(cards, key = { it.title }) { PhotoCard(it) }
        }
        Column(
            Modifier.fillMaxWidth().padding(horizontal = Spacing.lg),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            suggestions.forEach { suggestion ->
                val source = remember { MutableInteractionSource() }
                Box(
                    Modifier.pressScale(source).heightIn(min = 48.dp).clip(MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .border(glassStroke(), MaterialTheme.shapes.medium)
                        .clickable(interactionSource = source, indication = null, role = Role.Button) { onSuggestion(suggestion) }
                        .padding(horizontal = Spacing.xl, vertical = Spacing.md),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(suggestion, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun PhotoCard(card: HomeCard) {
    val source = remember { MutableInteractionSource() }
    val shape = MaterialTheme.shapes.large
    Box(
        Modifier.pressScale(source).clip(shape).border(glassStroke(), shape)
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = card.onClick),
    ) {
        Box(Modifier.width(164.dp).height(144.dp)) {
            Image(
                painterResource(card.photo),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                colorFilter = if (card.hueShift) SapphireHueShift else null,
                modifier = Modifier.fillMaxSize(),
            )
            // Velo oscuro: el texto blanco se lee sobre cualquier foto, también en tema claro.
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(0f to Color.Transparent, 0.35f to Color(0x66000000), 1f to Color(0xE6000000)),
                ),
            )
            Column(Modifier.align(Alignment.BottomStart).padding(Spacing.md)) {
                Text(card.title, style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 1)
                Text(
                    card.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFD5DDF2),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
