package com.dremarc.zafiro.ui.terminal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dremarc.zafiro.data.linux.AiTool
import com.dremarc.zafiro.i18n.tr

@Composable
internal fun AiToolsDialog(store: TerminalSessionStore, onDismiss: () -> Unit) {
    val state by store.tools.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { store.refreshTools() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Herramientas de IA")) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    tr("Se descargan con npm; ocupan bastante: usa Wi-Fi. Cada una tiene sus propias condiciones y costes."),
                    style = MaterialTheme.typography.bodySmall,
                )
                AiTool.values().forEach { tool ->
                    val installed = tool in state.installed
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(tool.label, style = MaterialTheme.typography.titleSmall)
                            if (installed) {
                                Text(tr("Escribe: {0}", tool.command), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        TextButton(onClick = { store.installTool(tool) }, enabled = state.installing == null) {
                            Text(if (installed) tr("Actualizar") else tr("Instalar"))
                        }
                    }
                    if (state.installing == tool) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text(tr("Instalando… puede tardar varios minutos."), style = MaterialTheme.typography.bodySmall)
                    }
                }
                state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Text(
                    tr("Para pasar tus claves a la Terminal: Ajustes → IA gratis y Grok. Después reinicia la terminal."),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("Cerrar")) } },
        // Reiniciar corta lo que esté corriendo: es una decisión del usuario.
        dismissButton = {
            TextButton(onClick = {
                store.restart()
                onDismiss()
            }) { Text(tr("Reiniciar terminal")) }
        },
    )
}
