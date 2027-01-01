package com.dremarc.zafiro.ui.mods

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import com.dremarc.zafiro.ui.common.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import com.dremarc.zafiro.ui.common.OutlinedButton
import androidx.compose.material3.Surface
import com.dremarc.zafiro.ui.common.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.mods.InstalledMod
import com.dremarc.zafiro.mods.ModArchive
import com.dremarc.zafiro.mods.ModInstallException
import com.dremarc.zafiro.mods.ModPermissions
import com.dremarc.zafiro.mods.ModRepository
import com.dremarc.zafiro.mods.TrustLevel
import com.dremarc.zafiro.mods.installErrorMessage
import com.dremarc.zafiro.ui.common.MutedText
import com.dremarc.zafiro.ui.common.ScreenColumn
import com.dremarc.zafiro.ui.common.SectionCard
import com.dremarc.zafiro.ui.theme.Spacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val MOD_MIME_TYPES = arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")

@Composable
fun ModsScreen(mods: ModRepository, onBack: () -> Unit) {
    val snapshot by mods.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var reviewing by remember { mutableStateOf<InstalledMod?>(null) }
    var removing by remember { mutableStateOf<InstalledMod?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var installing by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        error = null
        installing = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { readCapped(context, uri) }.mapCatching { bytes -> mods.install(bytes).getOrThrow() }
            }
            installing = false
            result.onSuccess { reviewing = it }.onFailure { error = installErrorMessage(it) }
        }
    }

    ScreenColumn(title = tr("Mods"), onBack = onBack) {
        MutedText(tr("Los mods añaden órdenes de voz y acciones a Zafiro. Son declarativos: no ejecutan código y pasan por las mismas confirmaciones que tu voz."))

        SectionCard(title = tr("Interruptor general"), icon = Icons.Filled.PowerSettingsNew) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(tr("Mods desactivados"), style = MaterialTheme.typography.titleSmall)
                    MutedText(tr("Apaga todos los mods a la vez sin desinstalarlos."))
                }
                Switch(
                    checked = !snapshot.globalEnabled,
                    onCheckedChange = { off -> mods.setGlobalEnabled(!off) },
                    modifier = Modifier.semantics { contentDescription = tr("Mods desactivados") },
                )
            }
        }

        SectionCard(title = tr("Instalados"), icon = Icons.Filled.Extension) {
            if (snapshot.mods.isEmpty()) MutedText(tr("No hay mods instalados."))
            snapshot.mods.forEachIndexed { index, mod ->
                key(mod.id) {
                    if (index > 0) HorizontalDivider()
                    ModRow(
                        mod = mod,
                        dimmed = !snapshot.globalEnabled,
                        onToggle = { on -> if (on) reviewing = mod else mods.disable(mod.id) },
                        onRemove = { removing = mod },
                    )
                }
            }
            OutlinedButton(
                onClick = { picker.launch(MOD_MIME_TYPES) },
                enabled = !installing,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(tr("Instalar desde archivo")) }
            if (installing) LinearProgressIndicator(Modifier.fillMaxWidth())
            error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
        }

        RecommendedSection(mods = mods, onReview = { reviewing = it })
    }

    reviewing?.let { mod ->
        PermissionReviewDialog(
            mod = mod,
            onEnable = { granted ->
                mods.enable(mod.id, granted)
                reviewing = null
            },
            onDismiss = { reviewing = null },
        )
    }

    removing?.let { mod ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text(tr("¿Desinstalar {0}?", mod.manifest.name)) },
            text = { Text(tr("Se borrarán el mod y sus ajustes.")) },
            confirmButton = {
                TextButton(onClick = {
                    mods.uninstall(mod.id)
                    removing = null
                }) { Text(tr("Desinstalar")) }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text(tr("Cancelar")) } },
        )
    }
}

@Composable
private fun ModRow(mod: InstalledMod, dimmed: Boolean, onToggle: (Boolean) -> Unit, onRemove: () -> Unit) {
    Column(Modifier.padding(vertical = Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Column(Modifier.weight(1f)) {
                Text(mod.manifest.name, style = MaterialTheme.typography.titleSmall)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    MutedText(tr("Versión {0}", mod.manifest.version))
                    TrustBadge(mod.trust)
                }
            }
            Switch(
                checked = mod.enabled,
                onCheckedChange = onToggle,
                enabled = !dimmed,
                modifier = Modifier.semantics { contentDescription = mod.manifest.name },
            )
            IconButton(onClick = onRemove) {
                Icon(Icons.Filled.Delete, contentDescription = tr("Desinstalar {0}", mod.manifest.name))
            }
        }
        if (mod.manifest.description.isNotBlank()) MutedText(mod.manifest.description)
        mod.manifest.parsedPermissions.forEach { permission ->
            val active = mod.enabled && permission.name in mod.granted
            MutedText((if (active) "• " else "◦ ") + ModPermissions.label(permission))
        }
    }
}

@Composable
private fun TrustBadge(trust: TrustLevel) {
    val colors = MaterialTheme.colorScheme
    val (container, content) = when (trust) {
        TrustLevel.OFFICIAL -> colors.primaryContainer to colors.onPrimaryContainer
        TrustLevel.CATALOG -> colors.secondaryContainer to colors.onSecondaryContainer
        TrustLevel.LOCAL -> colors.errorContainer to colors.onErrorContainer
    }
    Surface(color = container, contentColor = content, shape = MaterialTheme.shapes.small) {
        Text(
            trust.label,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = Spacing.sm, vertical = 2.dp),
        )
    }
}

@Composable
private fun PermissionReviewDialog(mod: InstalledMod, onEnable: (Set<String>) -> Unit, onDismiss: () -> Unit) {
    val permissions = mod.manifest.parsedPermissions
    var chosen by remember(mod.id) {
        mutableStateOf(permissions.filter { !it.optional || it.name in mod.granted }.map { it.name }.toSet())
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Revisar permisos de {0}", mod.manifest.name)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                if (mod.trust == TrustLevel.LOCAL) LocalWarning()
                val origin = listOf(mod.manifest.author, mod.manifest.license).filter { it.isNotBlank() }.joinToString(" · ")
                if (origin.isNotEmpty()) MutedText(origin)
                if (mod.manifest.notice.isNotBlank()) MutedText(mod.manifest.notice)
                if (permissions.isEmpty()) Text(tr("Este mod no pide permisos."))
                permissions.forEach { permission ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (permission.optional) {
                            Checkbox(
                                checked = permission.name in chosen,
                                onCheckedChange = { on -> chosen = if (on) chosen + permission.name else chosen - permission.name },
                            )
                        } else {
                            Text("•", modifier = Modifier.padding(horizontal = Spacing.md))
                        }
                        Text(ModPermissions.label(permission), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onEnable(chosen) }) { Text(tr("Activar")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Ahora no")) } },
    )
}

@Composable
private fun LocalWarning() {
    val red: Color = MaterialTheme.colorScheme.error
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Icon(Icons.Filled.Warning, contentDescription = null, tint = red, modifier = Modifier.size(18.dp))
        Text(
            tr("Mod local sin verificar: no viene del catálogo ni está firmado. Actívalo solo si confías en quien te lo dio."),
            style = MaterialTheme.typography.bodyMedium,
            color = red,
            modifier = Modifier.weight(1f),
        )
    }
}

private fun readCapped(context: Context, uri: Uri): ByteArray {
    val stream = context.contentResolver.openInputStream(uri) ?: throw ModInstallException(tr("No se pudo leer el archivo."))
    return stream.use { input ->
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            if (out.size() + read > ModArchive.MAX_ZIP_BYTES) throw ModInstallException(tr("El archivo supera el máximo de 2 MB."))
            out.write(buffer, 0, read)
        }
        out.toByteArray()
    }
}
