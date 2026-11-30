package com.dremarc.grokbot.ui.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dremarc.grokbot.data.update.AppUpdater
import com.dremarc.grokbot.data.update.UpdateState
import com.dremarc.grokbot.ui.common.openUrl

private const val GITHUB_URL = "https://github.com/DDREMARC"
private const val REPO_URL = "https://github.com/ZafiroBotAss/ZafiroBot"

/** Tarjeta global: aparece cuando hay una versión nueva, durante la descarga o si falla. */
@Composable
fun UpdateDialog(updater: AppUpdater) {
    val state by updater.state.collectAsStateWithLifecycle()
    val current = state
    if (current == UpdateState.Idle || current == UpdateState.Checking || current == UpdateState.UpToDate) return

    // Un solo diálogo para todos los estados: no se cierra y reabre al pasar de uno a otro.
    UpdateCard(
        onDismiss = updater::dismiss,
        confirm = when (current) {
            is UpdateState.Available -> "Actualizar" to { updater.download(current.update) }
            is UpdateState.Ready -> "Instalar" to { updater.install(current.apk) }
            else -> null
        },
    ) {
        when (current) {
            is UpdateState.Available -> {
                Column {
                    Text("Versión actual: ${updater.versionName}")
                    Text("Versión nueva: ${current.update.title}", color = MaterialTheme.colorScheme.primary)
                }
                Notes("Novedades", current.update.notes)
            }

            is UpdateState.Downloading -> {
                Text("Descargando…")
                val progress = current.progress
                if (progress == null || progress < 0f) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                } else {
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                }
            }

            is UpdateState.Ready -> {
                Text("Lista para instalar", style = MaterialTheme.typography.titleMedium)
                Text("Tus datos se conservan. Si Android pide permiso, actívalo, vuelve y pulsa Instalar.")
            }

            is UpdateState.Failed -> Text(current.message)

            UpdateState.Idle, UpdateState.Checking, UpdateState.UpToDate -> Unit
        }
    }
}

/** Tarjeta "Acerca de" de Ajustes: enlaces, versión instalada, novedades y búsqueda manual. */
@Composable
fun UpdateSection(updater: AppUpdater) {
    val state by updater.state.collectAsStateWithLifecycle()
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Acerca de", style = MaterialTheme.typography.titleMedium)
            Column {
                LinkButton("GitHub: DDREMARC", GITHUB_URL)
                LinkButton("Repositorio: ZafiroBotAss/ZafiroBot", REPO_URL)
            }
            Text("Versión instalada: ${updater.versionName}")
            Notes("Novedades de esta versión", Changelog)
            Button(
                onClick = { updater.check(silent = false) },
                enabled = state != UpdateState.Checking,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (state == UpdateState.Checking) "Buscando…" else "Buscar actualización")
            }
            if (state == UpdateState.UpToDate) Text("Ya tienes la última versión.")
        }
    }
}

/** El contenido se desplaza si no cabe; los botones quedan siempre visibles. */
@Composable
private fun UpdateCard(
    onDismiss: () -> Unit,
    confirm: Pair<String, () -> Unit>?,
    content: @Composable () -> Unit,
) {
    Dialog(onDismissRequest = {}) {
        Card(modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge) {
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("Z4firo", style = MaterialTheme.typography.headlineSmall)
                    LinkButton("GitHub: DDREMARC", GITHUB_URL)
                    content()
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                ) {
                    TextButton(onClick = onDismiss) { Text(if (confirm != null) "Más tarde" else "Cerrar") }
                    if (confirm != null) Button(onClick = confirm.second) { Text(confirm.first) }
                }
            }
        }
    }
}

@Composable
private fun LinkButton(label: String, url: String) {
    val context = LocalContext.current
    OutlinedButton(onClick = { openUrl(context, url) }, modifier = Modifier.fillMaxWidth()) {
        Text(label)
    }
}

@Composable
private fun Notes(title: String, notes: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        if (notes.isEmpty()) Text("Sin notas para esta versión.")
        notes.forEach { note ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("•")
                Text(note)
            }
        }
    }
}
