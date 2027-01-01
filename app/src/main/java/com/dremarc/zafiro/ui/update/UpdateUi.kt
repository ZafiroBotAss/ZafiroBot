package com.dremarc.zafiro.ui.update

import com.dremarc.zafiro.i18n.tr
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
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.SystemUpdate
import com.dremarc.zafiro.ui.common.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import com.dremarc.zafiro.ui.common.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dremarc.zafiro.data.update.AppUpdater
import com.dremarc.zafiro.data.update.UpdateNoticePrefs
import com.dremarc.zafiro.data.update.UpdateNoticeScheduler
import com.dremarc.zafiro.data.update.UpdateState
import com.dremarc.zafiro.ui.settings.SwitchRow
import com.dremarc.zafiro.ui.common.IconBadge
import com.dremarc.zafiro.ui.common.MutedText
import com.dremarc.zafiro.ui.common.SectionCard
import com.dremarc.zafiro.ui.common.openUrl
import com.dremarc.zafiro.ui.theme.Spacing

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
            is UpdateState.Available -> tr("Actualizar") to { updater.download(current.update) }
            is UpdateState.Ready -> tr("Instalar") to { updater.install(current.apk) }
            else -> null
        },
    ) {
        when (current) {
            is UpdateState.Available -> {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                ) {
                    Column(
                        modifier = Modifier.padding(Spacing.md),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                    ) {
                        Text(
                            tr("Versión actual: {0}", updater.versionName),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            tr("Versión nueva: {0}", current.update.title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                Notes(tr("Novedades"), current.update.notes)
            }

            is UpdateState.Downloading -> {
                Text(tr("Descargando…"), style = MaterialTheme.typography.titleMedium)
                val progress = current.progress
                if (progress == null || progress < 0f) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                } else {
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                }
            }

            is UpdateState.Ready -> {
                Text(tr("Lista para instalar"), style = MaterialTheme.typography.titleMedium)
                MutedText(tr("Tus datos se conservan. Si Android pide permiso, actívalo, vuelve y pulsa Instalar."))
            }

            is UpdateState.Failed -> Text(
                current.message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )

            UpdateState.Idle, UpdateState.Checking, UpdateState.UpToDate -> Unit
        }
    }
}

/** Secciones de Ajustes: versión instalada, novedades, búsqueda manual y enlaces. */
@Composable
fun UpdateSection(updater: AppUpdater) {
    val state by updater.state.collectAsStateWithLifecycle()
    SectionCard(title = tr("Versión instalada: {0}", updater.versionName), icon = Icons.Filled.SystemUpdate) {
        Notes(tr("Novedades de esta versión"), Changelog)
        Button(
            onClick = { updater.check(silent = false) },
            enabled = state != UpdateState.Checking,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) {
            Text(if (state == UpdateState.Checking) tr("Buscando…") else tr("Buscar actualización"))
        }
        val context = LocalContext.current
        val notices = remember { UpdateNoticePrefs(context) }
        var noticeOn by remember { mutableStateOf(notices.enabled) }
        SwitchRow(
            title = tr("Avisarme cuando haya una actualización"),
            checked = noticeOn,
            onCheckedChange = {
                noticeOn = it
                notices.enabled = it
                UpdateNoticeScheduler.apply(context, it)
            },
        )
        if (state == UpdateState.UpToDate) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(tr("Ya tienes la última versión."), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
    SectionCard(title = tr("Acerca de"), icon = Icons.Filled.Info) {
        LinkButton("GitHub: DDREMARC", GITHUB_URL)
        LinkButton(tr("Repositorio: ZafiroBotAss/ZafiroBot"), REPO_URL)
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
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(Modifier.padding(Spacing.xl), verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                    ) {
                        IconBadge(Icons.Filled.SystemUpdate)
                        Text("Zafiro", style = MaterialTheme.typography.headlineSmall)
                    }
                    content()
                    LinkButton("GitHub: DDREMARC", GITHUB_URL)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.End),
                ) {
                    TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text(if (confirm != null) tr("Más tarde") else tr("Cerrar")) }
                    if (confirm != null) Button(onClick = confirm.second, modifier = Modifier.heightIn(min = 48.dp)) { Text(confirm.first) }
                }
            }
        }
    }
}

@Composable
private fun LinkButton(label: String, url: String) {
    val context = LocalContext.current
    OutlinedButton(onClick = { openUrl(context, url) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Text(label, modifier = Modifier.weight(1f))
        Icon(Icons.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun Notes(title: String, notes: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        if (notes.isEmpty()) MutedText(tr("Sin notas para esta versión."))
        notes.forEach { note ->
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text("•", color = MaterialTheme.colorScheme.primary)
                Text(tr(note), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            }
        }
    }
}
