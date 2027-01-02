package com.dremarc.zafiro.ui.settings

import com.dremarc.zafiro.i18n.tr
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import com.dremarc.zafiro.ui.common.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import com.dremarc.zafiro.ui.common.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import com.dremarc.zafiro.data.backup.BackupManager
import com.dremarc.zafiro.data.storage.StorageCatalog
import com.dremarc.zafiro.data.storage.StorageEntry
import com.dremarc.zafiro.data.storage.StorageRisk
import com.dremarc.zafiro.data.storage.StorageUsage
import com.dremarc.zafiro.ui.common.HorizontalDivider
import com.dremarc.zafiro.ui.common.MutedText
import com.dremarc.zafiro.ui.common.SectionCard
import com.dremarc.zafiro.ui.theme.Spacing
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/** [onRestored] permite recargar los ajustes en pantalla tras importar. */
@Composable
fun BackupSection(backup: BackupManager, onRestored: () -> Unit) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }

    fun run(action: suspend () -> String, then: () -> Unit = {}) {
        busy = true
        result = null
        scope.launch {
            result = try {
                action().also { then() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                tr("No se pudo completar: {0}", e.message)
            }
            busy = false
        }
    }

    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) run({ backup.export(uri) })
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) run({ backup.import(uri) }, onRestored)
    }

    SectionCard {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            MutedText(tr("Guarda conversaciones, ajustes y recordatorios en un archivo."))
            PrivacyNotice(
                tr("No incluye claves, sesión de Claude, imágenes ni Linux. El archivo no va cifrado: tus conversaciones se pueden leer."),
            )
            Button(
                onClick = { export.launch("zafiro-copia.json") },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Text(tr("Exportar copia"))
            }
            OutlinedButton(
                onClick = { import.launch(arrayOf("*/*")) },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Text(tr("Restaurar copia"))
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            result?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

@Composable
fun StorageSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var entries by remember { mutableStateOf<List<StorageEntry>?>(null) }
    var apkBytes by remember { mutableStateOf(0L) }
    var pending by remember { mutableStateOf<StorageEntry?>(null) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }

    fun reload() {
        scope.launch {
            val (list, apk) = withContext(Dispatchers.IO) {
                StorageUsage.measure(StorageCatalog.items(context)) to StorageCatalog.apkBytes(context)
            }
            entries = list
            apkBytes = apk
        }
    }
    LaunchedEffect(Unit) { reload() }

    fun delete(entry: StorageEntry) {
        if (entry.item.id.startsWith("local-") && StorageCatalog.localAiBusy(context)) {
            notice = tr("La IA local se está descargando. Espera a que termine o cancélala antes de borrar.")
            return
        }
        busy = true
        notice = null
        scope.launch {
            val freed = withContext(Dispatchers.IO) { StorageCatalog.delete(context, entry.item) }
            notice = tr("Listo: se liberaron {0}.", formatSize(freed))
            busy = false
            entries = null
            reload()
        }
    }

    SectionCard {
        val current = entries
        if (current == null) {
            MutedText(tr("Calculando…"))
            LinearProgressIndicator(Modifier.fillMaxWidth())
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                Text(
                    tr("Zafiro usa {0} en total", formatSize(apkBytes + current.sumOf { it.bytes })),
                    style = MaterialTheme.typography.titleMedium,
                )
                SizeRow(tr("La app (APK)"), apkBytes)
                current.forEach { entry ->
                    HorizontalDivider()
                    StorageRow(entry, enabled = !busy, onDelete = { pending = entry })
                }
                HorizontalDivider()
                current.firstOrNull { it.item.id == "cache" }?.let { cache ->
                    OutlinedButton(
                        onClick = { pending = cache },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) { Text(tr("Vaciar caché")) }
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                notice?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            }
        }
    }

    pending?.let { entry ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(tr("¿Borrar {0}?", entry.item.label)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    Text(tr("Se liberarán unos {0}.", formatSize(entry.bytes)))
                    if (entry.item.note.isNotEmpty()) Text(entry.item.note)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    pending = null
                    delete(entry)
                }) { Text(tr("Borrar")) }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text(tr("Cancelar")) } },
        )
    }
}

@Composable
private fun StorageRow(entry: StorageEntry, enabled: Boolean, onDelete: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        SizeRow(entry.item.label, entry.bytes)
        if (entry.item.risk == StorageRisk.USER_DATA) {
            MutedText(tr("Tus datos: no se borran desde aquí."))
        } else if (entry.item.note.isNotEmpty() && entry.item.id != "cache") {
            MutedText(entry.item.note)
        }
        if (entry.item.deletable && entry.item.id != "cache" && entry.bytes > 0) {
            OutlinedButton(
                onClick = onDelete,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(tr("Borrar")) }
        }
    }
}

@Composable
private fun SizeRow(label: String, bytes: Long) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Text(
            formatSize(bytes),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

internal fun formatSize(bytes: Long): String = when {
    bytes >= 1L shl 30 -> "%.1f GB".format(Locale.US, bytes / (1L shl 30).toDouble())
    bytes >= 1L shl 20 -> "%.1f MB".format(Locale.US, bytes / (1L shl 20).toDouble())
    else -> "${bytes / 1024} KB"
}
