package com.dremarc.zafiro.ui.memory

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import com.dremarc.zafiro.ui.common.Button
import com.dremarc.zafiro.ui.common.HorizontalDivider
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import com.dremarc.zafiro.ui.common.OutlinedButton
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.dremarc.zafiro.memory.MemoryKind
import com.dremarc.zafiro.memory.MemorySource
import com.dremarc.zafiro.memory.RememberOutcome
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

@OptIn(ExperimentalMaterial3Api::class)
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
    var newFact by remember { mutableStateOf("") }
    var newExcluded by remember { mutableStateOf("") }
    var showOld by remember { mutableStateOf(false) }
    var confirmDeleteAll by remember { mutableStateOf(false) }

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
            MutedText(tr("Zafiro solo escribe dentro de las carpetas Zafiro/ y Zafiro-Memoria/. El resto de tus notas es de solo lectura."))
            if (settings.vaultConfigured) {
                SwitchRow(
                    title = tr("Memoria en Zafiro-Memoria"),
                    subtitle = tr("«Recuerda que…» crea notas ahí. La IA Local recibe solo los fragmentos más relevantes en lugar de la memoria larga."),
                    checked = settings.noteMemory,
                    onCheckedChange = { value -> edit { it.copy(noteMemory = value) } },
                )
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
            if (settings.vaultConfigured) {
                Text(tr("Carpetas excluidas"), style = MaterialTheme.typography.titleMedium)
                MutedText(tr("Zafiro no indexa estas carpetas de tu bóveda. Escribe el nombre de la carpeta."))
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    OutlinedTextField(
                        value = newExcluded,
                        onValueChange = { newExcluded = it },
                        label = { Text(tr("Carpeta a excluir")) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(
                        onClick = {
                            val name = newExcluded.trim().trim('/')
                            if (name.isNotEmpty()) edit { s -> s.copy(excludedFolders = (s.excludedFolders + name).distinct()) }
                            newExcluded = ""
                        },
                        enabled = newExcluded.isNotBlank(),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text(tr("Añadir")) }
                }
                if (settings.excludedFolders.isNotEmpty()) {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        settings.excludedFolders.forEach { folder ->
                            InputChip(
                                selected = false,
                                onClick = { edit { s -> s.copy(excludedFolders = s.excludedFolders - folder) } },
                                label = { Text(folder, maxLines = 1) },
                                trailingIcon = {
                                    Icon(Icons.Filled.Close, contentDescription = tr("Quitar carpeta"), modifier = Modifier.size(16.dp))
                                },
                            )
                        }
                    }
                }
            }
            status?.let { MutedText(it) }
        }
        HorizontalDivider()
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Text(tr("Añadir un recuerdo"), style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                value = newFact,
                onValueChange = { newFact = it },
                label = { Text(tr("Algo que Zafiro debe saber")) },
                supportingText = { Text(tr("Ej.: prefiero respuestas cortas")) },
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = {
                    val fact = newFact
                    scope.launch {
                        val outcome = withContext(Dispatchers.IO) { memory.remember(fact, MemorySource.USER, importance = 70) }
                        status = when (outcome) {
                            RememberOutcome.Rejected -> tr("No lo guardé porque parece un dato privado.")
                            is RememberOutcome.Duplicate -> tr("Ya lo tenía guardado: {0}", outcome.existing.text)
                            else -> tr("Guardado")
                        }
                        if (outcome !is RememberOutcome.Rejected) newFact = ""
                        refresh()
                    }
                },
                enabled = newFact.isNotBlank(),
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text(tr("Guardar recuerdo")) }
            MutedText(tr("También puedes decir en el chat «recuerda que…» o «olvida que…»."))
        }
        HorizontalDivider()
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text(tr("Buscar en la memoria")) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        SwitchRow(
            title = tr("Mostrar también los viejos"),
            subtitle = tr("Recuerdos archivados o reemplazados por otros más nuevos."),
            checked = showOld,
            onCheckedChange = { showOld = it },
        )
        val shown = if (showOld) items else items.filter { it.status == MemoryStatus.ACTIVE || it.status == MemoryStatus.QUARANTINED }
        if (shown.isEmpty()) MutedText(tr("No hay recuerdos. Di «recuerda que…» en el chat."))
        else MutedText(tr("{0} recuerdos", shown.size))
        shown.forEach { item ->
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(item.text, style = MaterialTheme.typography.bodyLarge)
                MutedText(listOfNotNull(kindLabel(item.kind), sourceLabel(item.source), statusLabel(item.status), if (item.pinned) tr("fijado") else null).joinToString(" · "))
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    if (item.status == MemoryStatus.QUARANTINED) {
                        TextButton(
                            onClick = { change { memory.approve(item.id) } },
                            modifier = Modifier.semantics { contentDescription = tr("Aprobar recuerdo: {0}", item.text) },
                        ) { Text(tr("Aprobar")) }
                    }
                    TextButton(
                        onClick = { change { memory.setPinned(item.id, !item.pinned) } },
                        modifier = Modifier.semantics {
                            contentDescription = if (item.pinned) tr("Desfijar recuerdo: {0}", item.text) else tr("Fijar recuerdo: {0}", item.text)
                        },
                    ) { Text(if (item.pinned) tr("Desfijar") else tr("Fijar")) }
                    TextButton(
                        onClick = { change { memory.delete(item.id) } },
                        modifier = Modifier.semantics { contentDescription = tr("Borrar recuerdo: {0}", item.text) },
                    ) { Text(tr("Borrar")) }
                }
            }
            HorizontalDivider()
        }
        if (items.isNotEmpty()) {
            OutlinedButton(
                onClick = { confirmDeleteAll = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(tr("Borrar todos los recuerdos")) }
        }
    }

    if (confirmDeleteAll) {
        AlertDialog(
            onDismissRequest = { confirmDeleteAll = false },
            title = { Text(tr("¿Borrar todos los recuerdos?")) },
            text = { Text(tr("Se borran del teléfono y no se pueden recuperar. Tus notas de Obsidian no se tocan; lo que venga de ellas puede volver al sincronizar.")) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDeleteAll = false
                    scope.launch {
                        val count = withContext(Dispatchers.IO) { memory.deleteAll() }
                        status = tr("Borrados: {0}", count)
                        refresh()
                    }
                }) { Text(tr("Borrar todo")) }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteAll = false }) { Text(tr("Cancelar")) } },
        )
    }
}

private fun kindLabel(kind: MemoryKind): String = when (kind) {
    MemoryKind.SEMANTIC -> tr("dato")
    MemoryKind.EPISODIC -> tr("algo que pasó")
    MemoryKind.PROCEDURAL -> tr("cómo hacer algo")
}

private fun sourceLabel(source: MemorySource): String = when (source) {
    MemorySource.USER -> tr("lo dijiste tú")
    MemorySource.ASSISTANT -> tr("de Zafiro")
    MemorySource.OBSIDIAN -> tr("de Obsidian")
    MemorySource.INFERRED -> tr("deducido")
}

private fun statusLabel(status: MemoryStatus): String? = when (status) {
    MemoryStatus.ACTIVE -> null
    MemoryStatus.QUARANTINED -> tr("en revisión")
    MemoryStatus.SUPERSEDED -> tr("reemplazado")
    MemoryStatus.ARCHIVED -> tr("archivado")
}

private fun withSettings(store: MemorySettingsStore, transform: (MemorySettings) -> MemorySettings): MemorySettings =
    store.update(transform)
