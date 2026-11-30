package com.dremarc.zafiro.ui.radar

import com.dremarc.zafiro.i18n.I18n
import com.dremarc.zafiro.i18n.tr
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dremarc.zafiro.data.radar.RadarController
import com.dremarc.zafiro.data.radar.RadarNotifications
import com.dremarc.zafiro.data.radar.dueMillis
import com.dremarc.zafiro.data.radar.nextAt
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import androidx.compose.material3.CardDefaults

private const val HOUR_MS = 3_600_000L
private const val STALE_MS = HOUR_MS

private fun format(millis: Long): String = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("EEE d MMM, HH:mm", Locale(I18n.language)))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RadarScreen(radar: RadarController, onBack: () -> Unit) {
    val data by radar.data.collectAsStateWithLifecycle()
    val status by radar.status.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var editingCity by rememberSaveable { mutableStateOf(false) }
    var newReminder by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        RadarNotifications.createChannel(context)
        val age = System.currentTimeMillis() - (radar.data.value.briefing?.updatedAt ?: 0)
        if (age > STALE_MS) radar.refreshBriefing()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("Radar")) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Volver"))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!RadarNotifications.enabled(context)) {
                OutlinedButton(onClick = { openNotificationSettings(context) }, modifier = Modifier.fillMaxWidth()) {
                    Text(tr("Activar notificaciones"))
                }
            }

            Section(tr("Hoy en {0}", data.city)) {
                val briefing = data.briefing
                if (status.loadingBriefing) LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(briefing?.weather ?: tr("Clima: sin datos"))
                Text(briefing?.dollar ?: tr("Dólar: sin datos"))
                Text(briefing?.holiday?.let { tr("Próximo feriado: {0}", it) } ?: tr("Feriado: sin datos"))
                Row {
                    TextButton(onClick = radar::refreshBriefing) { Text(tr("Actualizar")) }
                    TextButton(onClick = { editingCity = true }) { Text(tr("Cambiar ciudad")) }
                }
                Text(
                    tr("Gratis: Open-Meteo.com · exchangerate-api.com · Nager.Date"),
                    style = MaterialTheme.typography.labelSmall,
                )
            }

            Section(tr("Aviso diario")) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Resumen a las %02d:00").format(data.dailyHour), Modifier.weight(1f))
                    TextButton(onClick = {
                        TimePickerDialog(context, { _, hour, _ -> radar.setDaily(true, hour) }, data.dailyHour, 0, true)
                            .show()
                    }) { Text(tr("Hora")) }
                    Switch(checked = data.dailyEnabled, onCheckedChange = { radar.setDaily(it) })
                }
            }

            Section(tr("Pendientes de Google")) {
                Button(
                    onClick = radar::refreshItems,
                    enabled = !status.loadingItems,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (status.loadingItems) tr("Revisando…") else tr("Revisar pendientes")) }
                if (status.loadingItems) LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(
                    tr("Solo lectura. Usa tu plan de Claude.") +
                        if (data.itemsAt > 0) tr(" Última revisión: {0}.", format(data.itemsAt)) else "",
                    style = MaterialTheme.typography.labelSmall,
                )
                status.message?.let { Text(it) }
                data.items.forEach { item ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text(item.title, style = MaterialTheme.typography.titleSmall)
                            if (item.detail.isNotBlank()) Text(item.detail, style = MaterialTheme.typography.bodySmall)
                            val due = item.due?.let { dueMillis(it) }
                            Text(
                                listOfNotNull(item.source.ifBlank { null }, due?.let(::format)).joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall,
                            )
                            Row {
                                TextButton(onClick = { newReminder = item.title }) { Text(tr("Recordarme")) }
                                TextButton(onClick = { radar.dismiss(item) }) { Text(tr("Descartar")) }
                            }
                        }
                    }
                }
            }

            Section(tr("Recordatorios")) {
                OutlinedButton(onClick = { newReminder = "" }, modifier = Modifier.fillMaxWidth()) {
                    Text(tr("Nuevo recordatorio"))
                }
                data.reminders.forEach { reminder ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(reminder.text)
                            Text(format(reminder.at), style = MaterialTheme.typography.labelSmall)
                        }
                        IconButton(onClick = { radar.removeReminder(reminder.id) }) {
                            Icon(Icons.Filled.Close, contentDescription = tr("Borrar recordatorio"))
                        }
                    }
                }
            }
        }
    }

    if (editingCity) {
        var city by remember { mutableStateOf(data.city) }
        AlertDialog(
            onDismissRequest = { editingCity = false },
            title = { Text(tr("Ciudad")) },
            text = { OutlinedTextField(value = city, onValueChange = { city = it }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    editingCity = false
                    radar.setCity(city)
                }) { Text(tr("Guardar")) }
            },
            dismissButton = { TextButton(onClick = { editingCity = false }) { Text(tr("Cancelar")) } },
        )
    }

    newReminder?.let { initial ->
        ReminderDialog(
            initial = initial,
            onDismiss = { newReminder = null },
            onSave = { text, at ->
                newReminder = null
                radar.addReminder(text, at)
            },
        )
    }
}

@Composable
private fun ReminderDialog(initial: String, onDismiss: () -> Unit, onSave: (String, Long) -> Unit) {
    var text by rememberSaveable { mutableStateOf(initial) }
    val context = LocalContext.current
    val valid = text.isNotBlank()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Recordatorio")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedTextField(value = text, onValueChange = { text = it }, label = { Text(tr("¿Qué te recuerdo?")) })
                TextButton(enabled = valid, onClick = { onSave(text, System.currentTimeMillis() + HOUR_MS) }) {
                    Text(tr("En 1 hora"))
                }
                TextButton(enabled = valid, onClick = {
                    onSave(text, nextAt(8, ZonedDateTime.now()).toInstant().toEpochMilli())
                }) { Text(tr("A las 08:00")) }
                TextButton(enabled = valid, onClick = { pickDateTime(context) { onSave(text, it) } }) {
                    Text(tr("Elegir fecha y hora"))
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancelar")) } },
    )
}

private fun pickDateTime(context: Context, onPicked: (Long) -> Unit) {
    val now = ZonedDateTime.now()
    DatePickerDialog(context, { _, year, month, day ->
        TimePickerDialog(context, { _, hour, minute ->
            val at = ZonedDateTime.of(year, month + 1, day, hour, minute, 0, 0, now.zone)
            onPicked(at.toInstant().toEpochMilli())
        }, now.hour, now.minute, true).show()
    }, now.year, now.monthValue - 1, now.dayOfMonth).apply {
        datePicker.minDate = System.currentTimeMillis() - 1000
    }.show()
}

private fun openNotificationSettings(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
    )
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}
