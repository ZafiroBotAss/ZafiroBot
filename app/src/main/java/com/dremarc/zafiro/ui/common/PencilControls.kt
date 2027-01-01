package com.dremarc.zafiro.ui.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.ui.theme.LocalPaper
import com.dremarc.zafiro.ui.theme.Spacing

/**
 * Controles a lápiz con el mismo nombre y parámetros que los de Material 3: para usarlos en una pantalla
 * basta con cambiar el import. Solo cambian el dibujo; rol, tamaño táctil y estados son los mismos.
 */

private val ButtonPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.sm)
private const val DISABLED_ALPHA = 0.45f

@Composable
private fun PencilButton(
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    ink: Color,
    edge: Color,
    fill: Color,
    contentPadding: PaddingValues,
    content: @Composable RowScope.() -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .pressScale(source)
            .heightIn(min = 48.dp)
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .pencilBox(edge, fill)
            .clickable(interactionSource = source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(contentPadding),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val row = this
        CompositionLocalProvider(LocalContentColor provides ink) {
            ProvideTextStyle(MaterialTheme.typography.labelLarge) { row.content() }
        }
    }
}

/** Acción principal: caja azul con un lavado del mismo azul. [colors] solo hace falta para un botón ya activo. */
@Composable
fun Button(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors? = null,
    contentPadding: PaddingValues = ButtonPadding,
    content: @Composable RowScope.() -> Unit,
) {
    val paper = LocalPaper.current
    PencilButton(
        onClick, modifier, enabled,
        ink = colors?.contentColor ?: paper.sapphire,
        edge = paper.sapphire,
        fill = colors?.containerColor ?: paper.sapphireWash,
        contentPadding = contentPadding,
        content = content,
    )
}

/** Acción normal: caja en blanco con el trazo principal. */
@Composable
fun OutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = ButtonPadding,
    content: @Composable RowScope.() -> Unit,
) {
    val paper = LocalPaper.current
    PencilButton(onClick, modifier, enabled, paper.ink, paper.ink, Color.Transparent, contentPadding, content)
}

/** Acción secundaria: trazo suave. */
@Composable
fun FilledTonalButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = ButtonPadding,
    content: @Composable RowScope.() -> Unit,
) {
    val paper = LocalPaper.current
    PencilButton(onClick, modifier, enabled, paper.ink, paper.faint, paper.field, contentPadding, content)
}

/** Interruptor con palabras, como en el menú del juego: «Encendido» en azul, «Apagado» en gris. */
@Composable
fun Switch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val paper = LocalPaper.current
    val toggle = if (onCheckedChange == null) Modifier else {
        Modifier.toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
    }
    Box(modifier.then(toggle).heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .alpha(if (enabled) 1f else DISABLED_ALPHA)
                .widthIn(min = 92.dp)
                .heightIn(min = 36.dp)
                .pencilBox(if (checked) paper.sapphire else paper.faint, seed = if (checked) 3 else 4)
                .padding(horizontal = Spacing.sm, vertical = Spacing.xs)
                // El estado ya lo dice el interruptor: sin esto se leería dos veces.
                .clearAndSetSemantics { },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (checked) tr("Encendido") else tr("Apagado"),
                style = MaterialTheme.typography.labelMedium,
                color = if (checked) paper.sapphire else paper.dim,
                maxLines = 1,
            )
        }
    }
}

/** Pantalla sobre la hoja cuadriculada. */
@Composable
fun Scaffold(
    modifier: Modifier = Modifier,
    topBar: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    snackbarHost: @Composable () -> Unit = {},
    contentWindowInsets: WindowInsets = ScaffoldDefaults.contentWindowInsets,
    content: @Composable (PaddingValues) -> Unit,
) {
    androidx.compose.material3.Scaffold(
        modifier = modifier.paperSheet(),
        topBar = topBar,
        bottomBar = bottomBar,
        snackbarHost = snackbarHost,
        containerColor = Color.Transparent,
        contentColor = LocalPaper.current.ink,
        contentWindowInsets = contentWindowInsets,
        content = content,
    )
}
