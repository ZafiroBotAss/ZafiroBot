package com.dremarc.zafiro.ui.common

import com.dremarc.zafiro.ui.theme.LocalPaper
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.dremarc.zafiro.ui.theme.LocalReduceMotion
import com.dremarc.zafiro.ui.theme.Motion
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

/** Contorno fino del color del lápiz. */
@Composable
fun glassStroke(): BorderStroke {
    val pencil = LocalPaper.current.faint
    return remember(pencil) { BorderStroke(1.5.dp, pencilBrush(pencil)) }
}

/**
 * Recuadro a lápiz sobre la hoja. Sin [haze] es barato y apto para listas.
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
    val paper = LocalPaper.current
    val source = remember { MutableInteractionSource() }
    val fill = if (haze != null) Modifier.acrylic(haze, MaterialTheme.shapes.large) else Modifier.pencilBox(paper.faint, paper.field, width = 1.6.dp)
    var base = modifier.fillMaxWidth()
    if (onClick != null) base = base.pressScale(source, 0.98f)
    base = base.then(fill)
    if (onClick != null) base = base.clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick)
    Column(base.padding(contentPadding), verticalArrangement = Arrangement.spacedBy(Spacing.sm), content = content)
}

/** Botón principal: el mismo [Button] a lápiz, con icono opcional. Alto mínimo de 52 dp. */
@Composable
fun GlowButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    Button(onClick = onClick, modifier = modifier.heightIn(min = 52.dp), enabled = enabled) {
        if (icon != null) Icon(icon, contentDescription = null, modifier = Modifier.padding(end = Spacing.sm).size(20.dp))
        Text(text)
    }
}

/** Título de sección, escrito a mano en gris. */
@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.secondary,
        modifier = modifier.fillMaxWidth().padding(horizontal = Spacing.xs, vertical = Spacing.xs).semantics { heading() },
    )
}

/** Opción seleccionable en un recuadro a lápiz, azul si está elegida; area tactil de 48 dp aunque el dibujo sea mas bajo. */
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
            Modifier.pencilBox(if (selected) colors.primary else colors.outline, if (selected) colors.primaryContainer else Color.Transparent, width = 1.6.dp)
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

/** Hoja arrancada del cuaderno que sube desde abajo. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlassSheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = remember { TornPaperShape() },
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        scrimColor = Color.Black.copy(alpha = 0.65f),
        content = content,
    )
}
