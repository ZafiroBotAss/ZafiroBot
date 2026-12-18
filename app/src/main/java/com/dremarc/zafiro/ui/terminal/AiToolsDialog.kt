package com.dremarc.zafiro.ui.terminal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dremarc.zafiro.data.linux.AiTool
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.ui.common.IconBadge
import com.dremarc.zafiro.ui.common.MutedText
import com.dremarc.zafiro.ui.theme.Spacing

@Composable
internal fun AiToolsDialog(store: TerminalSessionStore, onDismiss: () -> Unit) {
    val state by store.tools.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { store.refreshTools() }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { IconBadge(Icons.Filled.Terminal) },
        title = { Text(tr("Herramientas de IA")) },
        shape = MaterialTheme.shapes.extraLarge,
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                MutedText(
                    tr("Se descargan con npm; ocupan bastante: usa Wi-Fi. Cada una tiene sus propias condiciones y costes."),
                )
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                ) {
                    Column(
                        modifier = Modifier.padding(Spacing.md),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("T-Code", style = MaterialTheme.typography.titleSmall)
                                MutedText(tr("Editor de código para terminal, incluido en la app. Sin descargas."))
                            }
                            if (state.tcodeInstalled) {
                                TextButton(
                                    onClick = {
                                        store.openTcode()
                                        onDismiss()
                                    },
                                    enabled = !state.busy,
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) { Text(tr("Abrir")) }
                            }
                            TextButton(onClick = { store.installTcode() }, enabled = !state.busy, modifier = Modifier.heightIn(min = 48.dp)) {
                                Text(if (state.tcodeInstalled) tr("Actualizar") else tr("Instalar"))
                            }
                        }
                        if (state.installingTcode) LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                }
                AiTool.values().forEach { tool ->
                    val installed = tool in state.installed
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    ) {
                        Column(
                            modifier = Modifier.padding(Spacing.md),
                            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(tool.label, style = MaterialTheme.typography.titleSmall)
                                    if (installed) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.CheckCircle,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Text(
                                                tr("Escribe: {0}", tool.command),
                                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                                TextButton(onClick = { store.installTool(tool) }, enabled = !state.busy, modifier = Modifier.heightIn(min = 48.dp)) {
                                    Text(if (installed) tr("Actualizar") else tr("Instalar"))
                                }
                            }
                            if (state.installing == tool) {
                                LinearProgressIndicator(Modifier.fillMaxWidth())
                                MutedText(tr("Instalando… puede tardar varios minutos."))
                            }
                        }
                    }
                }
                state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                MutedText(
                    tr("Para pasar tus claves a la Terminal: Ajustes → Integración API's. Después reinicia la terminal."),
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text(tr("Cerrar")) } },
        // Reiniciar corta lo que esté corriendo: es una decisión del usuario.
        dismissButton = {
            TextButton(onClick = {
                store.restart()
                onDismiss()
            }, modifier = Modifier.heightIn(min = 48.dp)) { Text(tr("Reiniciar terminal")) }
        },
    )
}
