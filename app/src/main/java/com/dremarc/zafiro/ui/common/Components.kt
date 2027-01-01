package com.dremarc.zafiro.ui.common

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.RowScope
import com.dremarc.zafiro.ui.theme.LocalPaper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.ui.theme.Spacing
import dev.chrisbanes.haze.HazeState

/** Pantalla secundaria: barra sólida con volver y el contenido debajo. */
@Composable
fun ScreenColumn(
    title: String,
    onBack: () -> Unit,
    snackbarHost: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val haze = remember { HazeState() }
    Scaffold(
        topBar = { AcrylicTopBar(haze, title, onBack) },
        snackbarHost = snackbarHost,
    ) { padding ->
        Box(Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding)
                    .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.lg),
                content = content,
            )
        }
    }
}

/**
 * Barra de pantalla secundaria: flechas de volver y título a mano, centrado y subrayado. Lleva su propio
 * trozo de hoja para que el contenido que se desplaza no se vea debajo. [haze] se ignora; queda para no
 * romper a quien la llama.
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun AcrylicTopBar(haze: HazeState, title: String, onBack: () -> Unit) {
    PencilTopBar(title, navigation = {
        IconButton(onClick = onBack, modifier = Modifier.semantics { contentDescription = tr("Volver") }) { PencilBack() }
    })
}

/** Título centrado y subrayado con un botón a cada lado. */
@Composable
fun PencilTopBar(title: String, navigation: @Composable () -> Unit = {}, actions: @Composable RowScope.() -> Unit = {}) {
    val paper = LocalPaper.current
    Row(
        Modifier.fillMaxWidth().paperSheet().statusBarsPadding().heightIn(min = 64.dp).padding(horizontal = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.widthIn(min = 48.dp)) { navigation() }
        Box(Modifier.weight(1f).padding(horizontal = Spacing.md, vertical = Spacing.sm), contentAlignment = Alignment.Center) {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                color = paper.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.pencilUnderline(paper.ink).semantics { heading() },
            )
        }
        Row(Modifier.widthIn(min = 48.dp), horizontalArrangement = Arrangement.End, content = actions)
    }
}

/** Tarjeta de sección: icono y título opcionales. Va en un recuadro a lápiz. */
@Composable
fun SectionCard(
    title: String? = null,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    GlassCard(modifier = modifier, contentPadding = Spacing.xl) {
        if (title != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                if (icon != null) IconBadge(icon)
                Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            }
        }
        content()
    }
}

/** Icono decorativo en azul. */
@Composable
fun IconBadge(icon: ImageVector, modifier: Modifier = Modifier) {
    Box(modifier.size(32.dp), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
    }
}

/** Texto secundario. */
@Composable
fun MutedText(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
