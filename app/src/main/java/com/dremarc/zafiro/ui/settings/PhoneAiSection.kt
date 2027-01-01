package com.dremarc.zafiro.ui.settings

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import com.dremarc.zafiro.ui.common.Button
import androidx.compose.material3.FilterChip
import com.dremarc.zafiro.ui.common.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import com.dremarc.zafiro.ui.common.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dremarc.zafiro.data.localai.LocalAi
import com.dremarc.zafiro.data.localai.LocalAiSpec
import com.dremarc.zafiro.data.localai.ProtectedApps
import com.dremarc.zafiro.data.localai.RamSelection
import com.dremarc.zafiro.data.localai.ShizukuCleaner
import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.domain.model.FreeProvider
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.system.AppEntry
import com.dremarc.zafiro.system.InstalledApps
import com.dremarc.zafiro.system.TextNormalizer
import com.dremarc.zafiro.ui.common.MutedText
import com.dremarc.zafiro.ui.common.SectionCard
import com.dremarc.zafiro.ui.theme.Spacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun megabytes(bytes: Long): String = "${bytes / 1_000_000} MB"

@Composable
internal fun PhoneAiSection(engine: String, onUse: () -> Unit) {
    val context = LocalContext.current
    val local = remember { LocalAi.shared(context) }
    val state by local.state.collectAsStateWithLifecycle()
    var askMetered by remember { mutableStateOf(false) }
    var askDelete by remember { mutableStateOf(false) }
    val busy = state.step != null
    val askCalendar = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    fun startDownload() {
        if (local.isMetered()) askMetered = true else local.download(allowMetered = false)
    }

    SectionCard(title = tr("IA en el teléfono (Qwen)")) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            SwitchRow(
                title = tr("IA en el teléfono (Qwen)"),
                checked = state.enabled && state.installed,
                onCheckedChange = { on ->
                    if (!on) local.setEnabled(false)
                    else if (state.installed) local.setEnabled(true)
                    else if (!busy) startDownload()
                },
            )
            MutedText(
                tr("Responde sin internet y la conversación no sale del teléfono. Es un modelo pequeño: se equivoca más que las IA en la nube. Mientras está encendida, sustituye a tu llama-server manual en «Local»."),
            )
            LocalAiSpec.MODELS.forEach { spec ->
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(
                        selected = state.model == spec,
                        enabled = !busy,
                        role = Role.RadioButton,
                        onClick = { local.selectModel(spec) },
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    RadioButton(selected = state.model == spec, onClick = null, enabled = !busy)
                    Text("${spec.label} · ${megabytes(spec.size)}", style = MaterialTheme.typography.bodyLarge)
                }
            }
            val step = state.step
            if (step != null) {
                Text("$step · ${(state.progress * 100).toInt()} %", style = MaterialTheme.typography.bodyMedium)
                LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth())
                OutlinedButton(onClick = local::cancelDownload, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(tr("Cancelar"))
                }
            } else if (!state.installed) {
                Button(onClick = ::startDownload, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(tr("Descargar ({0})", megabytes(local.downloadSize(state.model))))
                }
            } else if (state.enabled) {
                if (engine == FreeProvider.LOCAL.id) {
                    MutedText(tr("El chat responde con la IA del teléfono."))
                } else {
                    Button(onClick = onUse, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(tr("Usar para responder el chat"))
                    }
                    if (engine == AppSettings.ENGINE_AUTO) {
                        MutedText(tr("En Automático solo se usa si las demás IA gratis fallan."))
                    }
                }
            }
            SwitchRow(
                title = tr("Qwen puede ver calendario y pendientes"),
                checked = state.phoneData,
                onCheckedChange = { on ->
                    local.setPhoneData(on)
                    if (on) askCalendar.launch(Manifest.permission.READ_CALENDAR)
                },
            )
            MutedText(tr("Solo la IA del teléfono los lee. Sus respuestas con esos datos no se envían a la nube."))
            SwitchRow(
                title = tr("Buscar en internet las preguntas difíciles"),
                checked = state.webAnswers,
                onCheckedChange = local::setWebAnswers,
            )
            MutedText(tr("Usa tu clave de Groq. Sale solo la pregunta, sin historial, notas ni calendario. Las preguntas sobre ti se quedan en el teléfono."))
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (state.hasFiles && !busy) {
                TextButton(onClick = { askDelete = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(tr("Borrar archivos descargados"))
                }
            }
        }
    }

    CloseListCard(local)

    if (askMetered) {
        AlertDialog(
            onDismissRequest = { askMetered = false },
            title = { Text(tr("Sin Wi-Fi")) },
            text = { Text(tr("Vas a descargar {0} con datos móviles. ¿Continuar?", megabytes(local.downloadSize(state.model)))) },
            confirmButton = {
                TextButton(onClick = {
                    askMetered = false
                    local.download(allowMetered = true)
                }) { Text(tr("Descargar con datos")) }
            },
            dismissButton = { TextButton(onClick = { askMetered = false }) { Text(tr("Cancelar")) } },
        )
    }
    if (askDelete) {
        AlertDialog(
            onDismissRequest = { askDelete = false },
            title = { Text(tr("Borrar archivos descargados")) },
            text = { Text(tr("Se apaga la IA del teléfono y se borran el motor y los modelos.")) },
            confirmButton = {
                TextButton(onClick = {
                    askDelete = false
                    local.delete()
                }) { Text(tr("Borrar")) }
            },
            dismissButton = { TextButton(onClick = { askDelete = false }) { Text(tr("Cancelar")) } },
        )
    }
}

@Composable
private fun CloseListCard(local: LocalAi) {
    val context = LocalContext.current
    val state by local.state.collectAsStateWithLifecycle()
    val tick = rememberResumeTick()
    var filter by rememberSaveable { mutableStateOf("") }
    var open by rememberSaveable { mutableStateOf(false) }
    var checks by remember { mutableStateOf(0) }
    val granted = remember(tick, checks) { ShizukuCleaner.granted() }
    val apps by produceState<List<AppEntry>?>(initialValue = null, open) {
        if (open) {
            value = withContext(Dispatchers.IO) {
                val list = InstalledApps(context).list()
                val fixed = ProtectedApps.of(context, list.map { it.packageName })
                list.filterNot { RamSelection.isProtected(it.packageName, fixed) }.sortedBy { it.label.lowercase() }
            }
        }
    }

    SectionCard(title = tr("Liberar memoria")) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            MutedText(
                tr("Si falta memoria al arrancar la IA, Zafiro puede cerrar con Shizuku apps de tu lista «Se pueden cerrar». Antes te las muestra y espera tu sí. Nunca cierra teléfono, mensajes, WhatsApp, reloj, teclado, inicio, apps del sistema, la app en pantalla ni la que está sonando."),
            )
            Text(
                if (granted) tr("Shizuku: listo") else tr("Shizuku: no disponible o sin permiso"),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (!granted) {
                OutlinedButton(
                    onClick = {
                        ShizukuCleaner.requestPermission()
                        checks++
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Text(tr("Permitir Shizuku"))
                }
            }
            MutedText(tr("Se pueden cerrar: {0} · Nunca cerrar: {1}", state.closable.size, state.never.size))
            TextButton(onClick = { open = !open }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(if (open) tr("Ocultar apps") else tr("Elegir apps"))
            }
            if (!open) return@Column
            val list = apps
            if (list == null) {
                Text(tr("Cargando apps…"), style = MaterialTheme.typography.bodyMedium)
                return@Column
            }
            OutlinedTextField(
                value = filter,
                onValueChange = { filter = it },
                label = { Text(tr("Buscar app")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            val query = TextNormalizer.normalize(filter)
            list.filter { query.isEmpty() || TextNormalizer.normalize(it.label).contains(query) }.forEach { app ->
                val closable = app.packageName in state.closable
                val never = app.packageName in state.never
                HorizontalDivider()
                Text(app.label, style = MaterialTheme.typography.bodyLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    FilterChip(
                        selected = closable && !never,
                        onClick = { local.mark(app.packageName, closable = !closable || never, never = false) },
                        label = { Text(tr("Se pueden cerrar")) },
                    )
                    FilterChip(
                        selected = never,
                        onClick = { local.mark(app.packageName, closable = false, never = !never) },
                        label = { Text(tr("Nunca cerrar")) },
                    )
                }
            }
        }
    }
}
