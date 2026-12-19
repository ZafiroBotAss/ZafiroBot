package com.dremarc.zafiro.ui.common

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dremarc.zafiro.ui.theme.Glow
import com.dremarc.zafiro.ui.theme.SapphireGradient
import com.dremarc.zafiro.ui.theme.LocalReduceMotion
import com.dremarc.zafiro.ui.theme.Motion
import com.dremarc.zafiro.ui.theme.OnSapphire
import com.dremarc.zafiro.ui.theme.Radius
import com.dremarc.zafiro.ui.theme.Spacing
import dev.chrisbanes.haze.HazeState

/**
 * Bloques visuales reutilizables (ver docs/DISENO.md).
 * Uso: GlassCard { ... }, GlowButton("Guardar") { ... }, SectionHeader("Titulo"),
 * PillChip("Etiqueta", selected) { ... }, GlassSheet(onDismiss) { ... }.
 */

/** Escala con muelle al pulsar; con animaciones desactivadas solo cambia un poco el alfa. */
@Composable
fun Modifier.pressScale(source: MutableInteractionSource, pressedScale: Float = 0.96f): Modifier {
    val pressed by source.collectIsPressedAsState()
    val reduce = LocalReduceMotion.current
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reduce) pressedScale else 1f,
        animationSpec = if (reduce) tween(Motion.Instant) else Motion.press(),
        label = "pressScale",
    )
    val alpha by animateFloatAsState(
        targetValue = if (pressed && reduce) 0.8f else 1f,
        animationSpec = tween(Motion.Instant),
        label = "pressAlpha",
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
        this.alpha = alpha
    }
}

/** Halo neón (zafiro) detras del elemento; se dibuja en la fase de dibujo, sin recomponer. */
fun Modifier.neonGlow(strength: Float = Glow.soft, radius: Float = 1.15f): Modifier = drawBehind {
    val r = size.maxDimension * radius
    drawCircle(
        brush = Brush.radialGradient(
            listOf(Glow.neon.copy(alpha = strength), Color.Transparent),
            center = center,
            radius = r,
        ),
        radius = r,
        center = center,
    )
}

/** Contorno neón de 1 dp: zafiro intenso arriba a la izquierda y cian tenue al otro lado. */
@Composable
fun glassStroke(): BorderStroke {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    return remember(primary, secondary) {
        BorderStroke(1.dp, Brush.linearGradient(listOf(primary.copy(alpha = 0.55f), secondary.copy(alpha = 0.18f))))
    }
}

/**
 * Tarjeta de cristal. Sin [haze] es una superficie tonal con degradado y borde (barata, apta para listas).
 * Con [haze] desenfoca lo que pasa detras: usar solo en elementos fijos, nunca por elemento de una lista.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    haze: HazeState? = null,
    onClick: (() -> Unit)? = null,
    contentPadding: androidx.compose.ui.unit.Dp = Spacing.lg,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = MaterialTheme.shapes.large
    val colors = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val fill = if (haze != null) Modifier.acrylic(haze, shape) else Modifier.clip(shape).background(
        Brush.verticalGradient(listOf(colors.primary.copy(alpha = 0.07f).compositeOver(colors.surfaceContainer), colors.surfaceContainer)),
    )
    var base = modifier.fillMaxWidth()
    if (onClick != null) base = base.pressScale(source, 0.98f)
    base = base.then(fill).border(glassStroke(), shape)
    if (onClick != null) base = base.clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick)
    Column(base.padding(contentPadding), verticalArrangement = Arrangement.spacedBy(Spacing.sm), content = content)
}

/** Boton principal zafiro neón con halo y muelle al pulsar. Alto minimo de 52 dp. */
@Composable
fun GlowButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    val source = remember { MutableInteractionSource() }
    val colors = MaterialTheme.colorScheme
    Box(modifier.then(if (enabled) Modifier.neonGlow(Glow.soft, 0.9f) else Modifier)) {
        Row(
            Modifier.pressScale(source).heightIn(min = 52.dp).clip(MaterialTheme.shapes.medium)
                .background(if (enabled) SapphireGradient else Brush.linearGradient(listOf(colors.surfaceContainerHighest, colors.surfaceContainerHighest)))
                .clickable(interactionSource = source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(horizontal = Spacing.xl),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.CenterHorizontally),
        ) {
            val tint = if (enabled) OnSapphire else colors.onSurfaceVariant.copy(alpha = 0.7f)
            if (icon != null) Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            Text(text, style = MaterialTheme.typography.labelLarge, color = tint)
        }
    }
}

/** Titulo de seccion en mayusculas pequenas y con espaciado, como las listas de iOS. */
@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.6.sp),
        color = MaterialTheme.colorScheme.secondary,
        modifier = modifier.fillMaxWidth().padding(horizontal = Spacing.xs, vertical = Spacing.xs).semantics { heading() },
    )
}

/** Pastilla seleccionable; area tactil de 48 dp aunque el dibujo sea mas bajo. */
@Composable
fun PillChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    val source = remember { MutableInteractionSource() }
    val colors = MaterialTheme.colorScheme
    Box(modifier.heightIn(min = 48.dp).pressScale(source), contentAlignment = Alignment.Center) {
        Row(
            Modifier.clip(MaterialTheme.shapes.small)
                .background(if (selected) colors.primaryContainer else colors.surfaceContainerHigh)
                .border(BorderStroke(1.dp, if (selected) colors.primary.copy(alpha = 0.7f) else colors.outlineVariant), MaterialTheme.shapes.small)
                .clickable(interactionSource = source, indication = null, role = Role.Tab, onClick = onClick)
                .semantics { this.selected = selected }
                .padding(horizontal = Spacing.lg, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            val tint = if (selected) colors.onPrimaryContainer else colors.onSurface
            if (icon != null) Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = tint, maxLines = 1)
        }
    }
}

/** Hoja inferior con esquinas de 20 dp, fondo oscuro azulado y filo neón arriba. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlassSheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = Radius.sheet, topEnd = Radius.sheet),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        scrimColor = Color.Black.copy(alpha = 0.65f),
        content = content,
    )
}
