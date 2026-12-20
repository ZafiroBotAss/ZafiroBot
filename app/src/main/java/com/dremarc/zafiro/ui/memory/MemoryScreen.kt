package com.dremarc.zafiro.ui.memory

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.memory.MemoryItem
import com.dremarc.zafiro.memory.MemoryService
import com.dremarc.zafiro.memory.MemorySettings
import com.dremarc.zafiro.memory.MemorySettingsStore
import com.dremarc.zafiro.memory.MemoryStatus
import com.dremarc.zafiro.memory.update
import com.dremarc.zafiro.ui.common.MutedText
import com.dremarc.zafiro.ui.common.ScreenColumn
import com.dremarc.zafiro.ui.settings.SwitchRow
import com.dremarc.zafiro.ui.theme.Spacing
import com.dremarc.zafiro.vault.VaultSync
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun MemoryScreen(
    memory: MemoryService,
    settingsStore: MemorySettingsStore,
    sync: VaultSync,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var settings by remember { mutableStateOf(settingsStore.load()) }
    var items by remember { mutableStateOf<List<MemoryItem>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }

    fun refresh() {
        scope.launch { items = withContext(Dispatchers.IO) { memory.search(query) } }
    }

    fun change(block: suspend () -> Unit) {
        scope.launch {
            withContext(Dispatchers.IO) { block() }
            refresh()
        }
    }

    fun edit(transform: (MemorySettings) -> MemorySettings) {
        settings = withSettings(settingsStore, transform)
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
                edit { it.copy(vaultUri = uri.toString()) }
                status = tr("Carpeta guardada")
            }.onFailure { status = tr("No se pudo guardar el permiso de la carpeta") }
        }
    }

    LaunchedEffect(query) { refresh() }

    ScreenColumn(title = tr("Memoria"), onBack = onBack) {
        SwitchRow(
            title = tr("Usar memoria"),
            subtitle = tr("Recuerda lo que le pides y lo usa como contexto en el chat."),
            checked = settings.enabled,
            onCheckedChange = { value -> edit { it.copy(enabled = value) } },
        )
        HorizontalDivider()
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Text(tr("Carpeta de Obsidian"), style = MaterialTheme.typography.titleMedium)
            MutedText(if (settings.vaultConfigured) Uri.parse(settings.vaultUri).lastPathSegment.orEmpty() else tr("Sin carpeta"))
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Button(onClick = { picker.launch(null) }) { Text(tr("Elegir carpeta")) }
                if (settings.vaultConfigured) {
                    TextButton(onClick = {
                        scope.launch {
                            status = tr("Sincronizando…")
                            withContext(Dispatchers.IO) { runCatching { sync.syncAll() } }
                            status = tr("Sincronizado")
                            refresh()
                        }
                    }) { Text(tr("Sincronizar ahora")) }
                    TextButton(onClick = { edit { it.copy(vaultUri = "", readNotes = false) } }) { Text(tr("Quitar")) }
                }
            }
            MutedText(tr("Zafiro solo escribe dentro de la subcarpeta Zafiro/. El resto de tus notas es de solo lectura."))
            if (settings.vaultConfigured) {
                SwitchRow(
                    title = tr("Leer mis notas"),
                    subtitle = tr("Indexa una subcarpeta como datos no confiables."),
                    checked = settings.readNotes,
                    onCheckedChange = { value -> edit { it.copy(readNotes = value) } },
                )
                if (settings.readNotes) {
                    OutlinedTextField(
                        value = settings.notesFolder,
                        onValueChange = { value -> edit { it.copy(notesFolder = value.trim().trim('/')) } },
                        label = { Text(tr("Subcarpeta a leer")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            status?.let { MutedText(it) }
        }
        HorizontalDivider()
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text(tr("Buscar en la memoria")) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        if (items.isEmpty()) MutedText(tr("No hay recuerdos. Di «recuerda que…» en el chat."))
        items.forEach { item ->
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(item.text, style = MaterialTheme.typography.bodyMedium)
                MutedText("${label(item.kind.name)} · ${label(item.source.name)} · ${label(item.status.name)}" + if (item.pinned) " · ${tr("fijado")}" else "")
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    if (item.status == MemoryStatus.QUARANTINED) {
                        TextButton(onClick = { change { memory.approve(item.id) } }) { Text(tr("Aprobar")) }
                    }
                    TextButton(onClick = { change { memory.setPinned(item.id, !item.pinned) } }) {
                        Text(if (item.pinned) tr("Desfijar") else tr("Fijar"))
                    }
                    TextButton(onClick = { change { memory.delete(item.id) } }) { Text(tr("Borrar")) }
                }
            }
            HorizontalDivider()
        }
    }
}

private fun withSettings(store: MemorySettingsStore, transform: (MemorySettings) -> MemorySettings): MemorySettings =
    store.update(transform)

private fun label(name: String): String = name.lowercase()
