package com.dremarc.zafiro.ui.settings

import com.dremarc.zafiro.i18n.tr
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.dremarc.zafiro.data.backup.BackupManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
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

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(tr("Guarda conversaciones, ajustes y recordatorios en un archivo."))
        Text(
            tr("No incluye claves, sesión de Claude, imágenes ni Linux. El archivo no va cifrado: tus conversaciones se pueden leer."),
            style = MaterialTheme.typography.bodySmall,
        )
        Button(onClick = { export.launch("zafiro-copia.json") }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Text(tr("Exportar copia"))
        }
        OutlinedButton(onClick = { import.launch(arrayOf("*/*")) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Text(tr("Restaurar copia"))
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        result?.let { Text(it) }
    }
}

private data class Usage(val linux: Long, val chats: Long, val images: Long, val cache: Long)

@Composable
fun StorageSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var usage by remember { mutableStateOf<Usage?>(null) }
    LaunchedEffect(Unit) { usage = measure(context) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val current = usage
        if (current == null) {
            Text(tr("Calculando…"))
            LinearProgressIndicator(Modifier.fillMaxWidth())
        } else {
            SizeRow(tr("Linux y Claude Code"), current.linux)
            SizeRow(tr("Conversaciones"), current.chats)
            SizeRow(tr("Imágenes generadas"), current.images)
            SizeRow(tr("Caché"), current.cache)
            OutlinedButton(
                onClick = {
                    scope.launch {
                        withContext(Dispatchers.IO) { context.cacheDir.listFiles()?.forEach { it.deleteRecursively() } }
                        usage = measure(context)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(tr("Vaciar caché")) }
        }
    }
}

@Composable
private fun SizeRow(label: String, bytes: Long) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.weight(1f))
        Text(formatSize(bytes))
    }
}

internal fun formatSize(bytes: Long): String = when {
    bytes >= 1L shl 30 -> "%.1f GB".format(Locale.US, bytes / (1L shl 30).toDouble())
    bytes >= 1L shl 20 -> "%.1f MB".format(Locale.US, bytes / (1L shl 20).toDouble())
    else -> "${bytes / 1024} KB"
}

private suspend fun measure(context: Context): Usage = withContext(Dispatchers.IO) {
    val databases = context.getDatabasePath("zafiro.db").parentFile
    Usage(
        linux = sizeOf(File(context.filesDir, "linux")),
        chats = databases?.let(::sizeOf) ?: 0,
        images = sizeOf(File(context.filesDir, "generated")),
        cache = sizeOf(context.cacheDir),
    )
}

/** No sigue enlaces simbólicos: Ubuntu tiene muchos y algunos apuntan fuera. */
private fun sizeOf(file: File): Long {
    val path = file.toPath()
    if (Files.isSymbolicLink(path)) return 0
    if (!file.isDirectory) return file.length()
    return file.listFiles()?.sumOf(::sizeOf) ?: 0
}
