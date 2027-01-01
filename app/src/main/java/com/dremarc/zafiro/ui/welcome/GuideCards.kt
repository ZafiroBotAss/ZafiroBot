package com.dremarc.zafiro.ui.welcome

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import com.dremarc.zafiro.ui.common.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.dremarc.zafiro.ui.common.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.dremarc.zafiro.domain.welcome.WelcomeState
import com.dremarc.zafiro.domain.welcome.WelcomeStep
import com.dremarc.zafiro.domain.welcome.WelcomeTexts
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.ui.theme.Spacing

/** Una fila de la lista «Primeros pasos». */
internal data class GuideRow(val step: WelcomeStep, val done: Boolean)

internal fun guideRows(state: WelcomeState): List<GuideRow> = WelcomeStep.entries.map { GuideRow(it, it in state.done) }

/**
 * Pantallas 2 y 5: tarjeta «Primeros pasos» de Inicio. Título, «{n} de 4», X y cuatro filas con casilla,
 * título, ayuda y flecha. La casilla solo la marca la app al hacerse el paso: tocarla abre el paso (no marca nada).
 * Marco de tarjeta simple (el marco de lápiz lo pone el estilo después).
 */
@Composable
fun GuideListCard(state: WelcomeState, onStep: (WelcomeStep) -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(vertical = Spacing.sm)) {
            Row(
                Modifier.fillMaxWidth().padding(start = Spacing.lg, end = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    tr(WelcomeTexts.LIST_TITLE),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                Text(
                    state.progressLabel { tr(it) },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                IconButton(onClick = onClose) {
                    Icon(Icons.Filled.Close, contentDescription = tr(WelcomeTexts.LIST_CLOSE))
                }
            }
            guideRows(state).forEach { row -> GuideStepRow(row, onClick = { onStep(row.step) }) }
        }
    }
}

@Composable
private fun GuideStepRow(row: GuideRow, onClick: () -> Unit) {
    val status = if (row.done) tr("Hecho") else tr("Pendiente")
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { stateDescription = status }
            .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        // Solo muestra el estado: no se puede marcar a mano.
        Checkbox(checked = row.done, onCheckedChange = null, enabled = true)
        Column(Modifier.weight(1f)) {
            Text(
                tr(WelcomeTexts.title(row.step)),
                style = MaterialTheme.typography.titleSmall,
                color = if (row.done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                textDecoration = if (row.done) TextDecoration.LineThrough else TextDecoration.None,
            )
            Text(tr(WelcomeTexts.help(row.step)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
    }
}

/**
 * Pantalla 6: «¡Ya sabes usarme!» con marco azul y una marca grande. Si [showQwen] (no hay IA lista),
 * debajo va la tarjeta «¿Y para conversar de todo?». Las dos se van con un toque en un botón.
 */
@Composable
fun GuideFinishedCard(
    showQwen: Boolean,
    onDone: () -> Unit,
    onSeeQwen: () -> Unit,
    onQwenLater: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
        ) {
            Column(
                Modifier.padding(Spacing.lg),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(64.dp))
                Text(tr(WelcomeTexts.DONE_TITLE), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
                Text(tr(WelcomeTexts.DONE_LINE_1), style = MaterialTheme.typography.bodyLarge)
                Text(tr(WelcomeTexts.DONE_LINE_2), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = onDone, modifier = Modifier.heightIn(min = 48.dp)) {
                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(tr("Listo"), modifier = Modifier.padding(start = Spacing.sm))
                }
            }
        }
        if (showQwen) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Column(Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    Text(tr(WelcomeTexts.QWEN_TITLE), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                    Text(tr(WelcomeTexts.QWEN_BODY), style = MaterialTheme.typography.bodyMedium)
                    Text(tr(WelcomeTexts.QWEN_PATH), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(onClick = onSeeQwen, modifier = Modifier.heightIn(min = 48.dp)) { Text(tr(WelcomeTexts.QWEN_HOW)) }
                        TextButton(onClick = onQwenLater, modifier = Modifier.heightIn(min = 48.dp)) { Text(tr(WelcomeTexts.QWEN_LATER)) }
                    }
                }
            }
        }
    }
}
