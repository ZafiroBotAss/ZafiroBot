package com.dremarc.grokbot.ui.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dremarc.grokbot.data.update.AppUpdater
import com.dremarc.grokbot.data.update.UpdateState

/** Diálogo global: aparece cuando hay una versión nueva, durante la descarga o si falla. */
@Composable
fun UpdateDialog(updater: AppUpdater) {
    val state by updater.state.collectAsStateWithLifecycle()
    when (val current = state) {
        is UpdateState.Available -> Dialog(
            title = "Hay una actualización",
            onDismiss = updater::dismiss,
            confirm = "Actualizar" to { updater.download(current.update) },
        ) { Text(current.update.title) }

        is UpdateState.Downloading -> Dialog(title = "Descargando…", onDismiss = updater::dismiss) {
            val progress = current.progress
            if (progress == null || progress < 0f) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            } else {
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            }
        }

        is UpdateState.Ready -> Dialog(
            title = "Lista para instalar",
            onDismiss = updater::dismiss,
            confirm = "Instalar" to { updater.install(current.apk) },
        ) { Text("Tus datos se conservan. Si Android pide permiso, actívalo, vuelve y pulsa Instalar.") }

        is UpdateState.Failed -> Dialog(title = "Actualización", onDismiss = updater::dismiss) {
            Text(current.message)
        }

        UpdateState.Idle, UpdateState.Checking, UpdateState.UpToDate -> Unit
    }
}

/** Bloque de Ajustes: versión instalada y búsqueda manual. */
@Composable
fun UpdateSection(updater: AppUpdater) {
    val state by updater.state.collectAsStateWithLifecycle()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Versión ${updater.versionName}")
        OutlinedButton(
            onClick = { updater.check(silent = false) },
            enabled = state != UpdateState.Checking,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (state == UpdateState.Checking) "Buscando…" else "Buscar actualización")
        }
        if (state == UpdateState.UpToDate) Text("Ya tienes la última versión.")
    }
}

@Composable
private fun Dialog(
    title: String,
    onDismiss: () -> Unit,
    confirm: Pair<String, () -> Unit>? = null,
    content: @Composable () -> Unit,
) {
    AlertDialog(
        onDismissRequest = {},
        title = { Text(title) },
        text = content,
        confirmButton = {
            if (confirm != null) TextButton(onClick = confirm.second) { Text(confirm.first) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (confirm != null) "Más tarde" else "Cerrar") }
        },
    )
}
