package com.dremarc.zafiro.ui.chat.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.dremarc.zafiro.domain.tasks.TaskProposal
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.ui.theme.Spacing
import kotlinx.coroutines.launch

/** Lo que la tarjeta necesita para guardar la tarea. Devuelve si se guardó y el mensaje para mostrar. */
class TaskActions(
    val add: (suspend (TaskProposal) -> Pair<Boolean, String>)? = null,
)

private enum class TaskCardState { PENDING, ADDED, DISMISSED }

/** Tarjeta de tarea sugerida por la IA: Añadir a pendientes / No, gracias. Nada se guarda sin pulsar. */
@Composable
fun TaskCard(proposal: TaskProposal, actions: TaskActions) {
    val scope = rememberCoroutineScope()
    var state by rememberSaveable(proposal) { mutableStateOf(TaskCardState.PENDING) }
    var message by rememberSaveable(proposal) { mutableStateOf<String?>(null) }
    var busy by rememberSaveable(proposal) { mutableStateOf(false) }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Icon(
                    if (state == TaskCardState.ADDED) Icons.Filled.CheckCircle else Icons.Filled.Checklist,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Column(Modifier.weight(1f)) {
                    Text(tr("Tarea sugerida"), style = MaterialTheme.typography.titleSmall)
                    Text(proposal.title, style = MaterialTheme.typography.bodyLarge)
                    if (proposal.whenText.isNotBlank()) {
                        Text(
                            tr("Cuándo: {0}", proposal.whenText),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            message?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            if (state == TaskCardState.PENDING) {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    OutlinedButton(
                        onClick = { state = TaskCardState.DISMISSED; message = tr("No se añadió.") },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) { Text(tr("No, gracias")) }
                    Button(
                        onClick = {
                            val add = actions.add ?: return@Button
                            busy = true
                            scope.launch {
                                val (ok, text) = runCatching { add(proposal) }.getOrElse { false to tr("No se pudo añadir la tarea.") }
                                busy = false
                                message = text
                                if (ok) state = TaskCardState.ADDED
                            }
                        },
                        enabled = actions.add != null && !busy,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .semantics { contentDescription = tr("Añadir a pendientes: {0}", proposal.title) },
                    ) { Text(tr("Añadir a pendientes")) }
                }
            }
        }
    }
}
