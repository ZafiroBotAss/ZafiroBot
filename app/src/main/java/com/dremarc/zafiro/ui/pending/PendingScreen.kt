package com.dremarc.zafiro.ui.pending

import android.Manifest
import android.app.TimePickerDialog
import android.content.Context
import android.text.format.DateFormat
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import com.dremarc.zafiro.ui.common.Button
import androidx.compose.material3.Checkbox
import com.dremarc.zafiro.ui.common.OutlinedButton
import com.dremarc.zafiro.ui.common.HorizontalDivider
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.reminders.DeviceReader
import com.dremarc.zafiro.reminders.PendingTask
import com.dremarc.zafiro.reminders.ReminderConfig
import com.dremarc.zafiro.reminders.ReminderFormat
import com.dremarc.zafiro.reminders.ReminderMessages
import com.dremarc.zafiro.reminders.ReminderService
import com.dremarc.zafiro.reminders.Repeat
import com.dremarc.zafiro.reminders.SpokenAlertService
import com.dremarc.zafiro.ui.common.MutedText
import com.dremarc.zafiro.ui.common.ScreenColumn
import com.dremarc.zafiro.ui.settings.SwitchRow
import com.dremarc.zafiro.ui.theme.Spacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.ZoneId

private data class PendingSnapshot(
    val tasks: List<PendingTask>,
    val config: ReminderConfig,
    val delivery: Boolean,
    val done: List<PendingTask> = emptyList(),
)

@Composable
fun PendingScreen(reminders: ReminderService, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val zone = remember { ZoneId.systemDefault() }
    var snapshot by remember { mutableStateOf(PendingSnapshot(emptyList(), ReminderConfig(), true)) }
    var draft by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }
    var preview by remember { mutableStateOf<String?>(null) }
    var showDone by remember { mutableStateOf(false) }

    fun refresh() {
        scope.launch {
            snapshot = withContext(Dispatchers.IO) {
                PendingSnapshot(reminders.open(), reminders.config(), reminders.deliveryAvailable(), reminders.completed())
            }
        }
    }

    fun change(block: () -> Unit) {
        scope.launch {
            withContext(Dispatchers.IO) { block() }
            refresh()
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh() }

    LaunchedEffect(Unit) { refresh() }

    ScreenColumn(title = tr("Pendientes"), onBack = onBack) {
        if (!snapshot.delivery) {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(tr("Activa las notificaciones para recibir los avisos."))
                Button(onClick = {
                    if (Build.VERSION.SDK_INT >= 33) {
                        permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        context.startActivity(
                            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                }) { Text(tr("Activar notificaciones")) }
            }
        }

        OutlinedTextField(
            value = draft,
            onValueChange = { draft = it },
            label = { Text(tr("Nuevo pendiente o recordatorio")) },
            supportingText = { Text(tr("Ej.: llamar al médico mañana a las 9")) },
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = {
                val text = draft
                scope.launch {
                    val result = withContext(Dispatchers.IO) { reminders.addFromText(text) }
                    val (ok, message) = ReminderMessages.of(result, zone)
                    status = message
                    if (ok) draft = ""
                    refresh()
                }
            },
            enabled = draft.isNotBlank(),
        ) { Text(tr("Añadir")) }
        status?.let { MutedText(it) }

        if (snapshot.tasks.isEmpty()) MutedText(tr("No tienes pendientes."))
        snapshot.tasks.forEach { task ->
            HorizontalDivider()
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                Checkbox(
                    checked = false,
                    onCheckedChange = { change { reminders.done(task.id) } },
                    modifier = Modifier.semantics { contentDescription = tr("Marcar como hecha: {0}", task.title) },
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(task.title, style = MaterialTheme.typography.bodyLarge)
                    dueLabel(task, zone)?.let { MutedText(it) }
                }
                TextButton(
                    onClick = { change { reminders.delete(task.id) } },
                    modifier = Modifier.semantics { contentDescription = tr("Borrar: {0}", task.title) },
                ) { Text(tr("Borrar")) }
            }
        }

        if (snapshot.done.isNotEmpty()) {
            HorizontalDivider()
            TextButton(
                onClick = { showDone = !showDone },
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text(if (showDone) tr("Ocultar hechas ({0})", snapshot.done.size) else tr("Ver hechas ({0})", snapshot.done.size)) }
            if (showDone) {
                snapshot.done.take(MAX_DONE_SHOWN).forEach { task ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        Text(
                            task.title,
                            style = MaterialTheme.typography.bodyLarge.copy(textDecoration = TextDecoration.LineThrough),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = { change { reminders.reopen(task.id) } },
                            modifier = Modifier.semantics { contentDescription = tr("Volver a abrir: {0}", task.title) },
                        ) { Text(tr("Reabrir")) }
                        TextButton(
                            onClick = { change { reminders.delete(task.id) } },
                            modifier = Modifier.semantics { contentDescription = tr("Borrar: {0}", task.title) },
                        ) { Text(tr("Borrar")) }
                    }
                }
            }
        }

        HorizontalDivider()
        val config = snapshot.config
        SwitchRow(
            title = tr("Silenciar avisos de {0} a {1}", clock(config.quietStartMinute), clock(config.quietEndMinute)),
            checked = config.quietEnabled,
            onCheckedChange = { value -> change { reminders.updateConfig { it.copy(quietEnabled = value) } } },
        )
        HorizontalDivider()
        Text(tr("Resumen de la mañana"), style = MaterialTheme.typography.titleMedium)
        MutedText(tr("Un aviso con tus pendientes, la agenda de hoy y el clima."))
        SwitchRow(
            title = tr("Resumen diario a las {0}", clock(config.briefingMinute)),
            checked = config.briefingEnabled,
            onCheckedChange = { value -> change { reminders.updateConfig { it.copy(briefingEnabled = value) } } },
        )
        Column {
            TextButton(
                onClick = {
                    pickTime(context, config.briefingMinute) { m -> change { reminders.updateConfig { it.copy(briefingMinute = m) } } }
                },
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text(tr("Hora del resumen: {0}", clock(config.briefingMinute))) }
            TextButton(
                onClick = {
                    pickTime(context, config.quietStartMinute) { m -> change { reminders.updateConfig { it.copy(quietStartMinute = m) } } }
                },
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text(tr("Inicio del silencio: {0}", clock(config.quietStartMinute))) }
            TextButton(
                onClick = {
                    pickTime(context, config.quietEndMinute) { m -> change { reminders.updateConfig { it.copy(quietEndMinute = m) } } }
                },
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text(tr("Fin del silencio: {0}", clock(config.quietEndMinute))) }
            TextButton(
                onClick = {
                    scope.launch {
                        preview = withContext(Dispatchers.IO) { reminders.briefingText(DeviceReader.todayEvents(context)) }
                            ?: tr("Hoy no hay nada que contar.")
                    }
                },
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text(tr("Ver el resumen de hoy")) }
        }
        preview?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        MutedText(tr("La agenda sale si activas Calendario en Ajustes → Privacidad y seguridad → Qué puede ver la IA. El clima, si el Radar lo leyó hoy."))
        SwitchRow(
            title = tr("Decir los avisos en voz alta"),
            checked = config.speakAloud,
            onCheckedChange = { value -> change { reminders.updateConfig { it.copy(speakAloud = value) } } },
        )
        MutedText(tr("No habla en las horas de silencio, con No molestar, en modo silencio o vibración ni durante una llamada. Entonces deja la notificación con el botón Escuchar."))
        SwitchRow(
            title = tr("Avisar antes de mis eventos"),
            checked = config.nudgeEvents,
            onCheckedChange = { value -> change { reminders.updateConfig { it.copy(nudgeEvents = value) } } },
        )
        SwitchRow(
            title = tr("Avisar de pendientes vencidos"),
            checked = config.nudgeOverdue,
            onCheckedChange = { value -> change { reminders.updateConfig { it.copy(nudgeOverdue = value) } } },
        )
        SwitchRow(
            title = tr("Avisar si queda poca batería"),
            checked = config.nudgeBattery,
            onCheckedChange = { value -> change { reminders.updateConfig { it.copy(nudgeBattery = value) } } },
        )
        SwitchRow(
            title = tr("Contarme a las 21:00 lo de mañana"),
            checked = config.nudgeTomorrow,
            onCheckedChange = { value -> change { reminders.updateConfig { it.copy(nudgeTomorrow = value) } } },
        )
        MutedText(tr("Zafiro avisa unos 20 minutos antes de un evento del calendario y, como mucho cada 4 horas, de los pendientes vencidos. Nunca en las horas de silencio; solo avisa, no hace nada por ti."))
        Column {
            TextButton(
                onClick = {
                    scope.launch {
                        val text = withContext(Dispatchers.IO) { reminders.briefingText(DeviceReader.todayEvents(context)) }
                        SpokenAlertService.start(context, text ?: tr("Hola. Así sonarán tus avisos."), requested = true)
                    }
                },
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text(tr("Probar la voz")) }
            TextButton(
                onClick = {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                },
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text(tr("Permitir en segundo plano")) }
        }
        MutedText(tr("En Xiaomi activa Inicio automático y pon Ahorro de batería en Sin restricciones, o los avisos pueden llegar tarde."))
    }
}

private const val MAX_DONE_SHOWN = 30

/** Abre el selector de hora del sistema (funciona con TalkBack) y devuelve el minuto del día elegido. */
private fun pickTime(context: Context, minuteOfDay: Int, onPicked: (Int) -> Unit) {
    TimePickerDialog(
        context,
        { _, hour, minute -> onPicked(hour * 60 + minute) },
        minuteOfDay / 60,
        minuteOfDay % 60,
        DateFormat.is24HourFormat(context),
    ).show()
}

private fun clock(minuteOfDay: Int): String = "%02d:%02d".format(minuteOfDay / 60, minuteOfDay % 60)

private fun dueLabel(task: PendingTask, zone: ZoneId): String? {
    val due = task.dueAt ?: return null
    val base = ReminderFormat.dateTime(due, zone)
    return when (task.repeat) {
        Repeat.NONE -> base
        Repeat.DAILY -> "$base · ${tr("Cada día")}"
        Repeat.WEEKLY -> "$base · ${tr("Cada semana")}"
        Repeat.WEEKDAYS -> "$base · ${tr("De lunes a viernes")}"
    }
}
