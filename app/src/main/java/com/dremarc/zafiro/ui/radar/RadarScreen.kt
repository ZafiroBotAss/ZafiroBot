package com.dremarc.zafiro.ui.radar

import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.layout.Box
import com.dremarc.zafiro.ui.common.pencilBox
import com.dremarc.zafiro.ui.common.PencilRadar
import com.dremarc.zafiro.i18n.I18n
import com.dremarc.zafiro.i18n.tr
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import com.dremarc.zafiro.ui.common.HelpTip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.AlertDialog
import com.dremarc.zafiro.ui.common.FilledTonalButton
import com.dremarc.zafiro.ui.common.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import com.dremarc.zafiro.ui.common.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import com.dremarc.zafiro.ui.common.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dremarc.zafiro.data.radar.RadarController
import com.dremarc.zafiro.data.radar.RadarNotifications
import com.dremarc.zafiro.data.radar.dueMillis
import com.dremarc.zafiro.data.radar.nextAt
import com.dremarc.zafiro.ui.common.MutedText
import com.dremarc.zafiro.ui.common.ScreenColumn
import com.dremarc.zafiro.ui.common.SectionCard
import com.dremarc.zafiro.ui.theme.Spacing
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val HOUR_MS = 3_600_000L
private const val STALE_MS = HOUR_MS

private fun format(millis: Long): String = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("EEE d MMM, HH:mm", Locale(I18n.language)))

@Composable
fun RadarScreen(radar: RadarController, onBack: () -> Unit, onBriefingShown: () -> Unit = {}) {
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

    // Cuenta como "mirar el Radar" solo cuando ya hay datos en pantalla, no al abrir la pestaña vacía.
    LaunchedEffect(data.briefing) {
        if (data.briefing != null) onBriefingShown()
    }

    ScreenColumn(title = tr("Radar"), onBack = onBack) {
        if (!RadarNotifications.enabled(context)) {
            FilledTonalButton(onClick = { openNotificationSettings(context) }, modifier = Modifier.fillMaxWidth()) {
                Text(tr("Activar notificaciones"))
            }
        }

        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            PencilRadar(alerts = data.items.size, modifier = Modifier.size(200.dp).clearAndSetSemantics { })
        }

        SectionCard(title = tr("Hoy en {0}", data.city), icon = Icons.Filled.WbSunny) {
            val briefing = data.briefing
            if (status.loadingBriefing) LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(briefing?.weather ?: tr("Clima: sin datos"))
            Text(briefing?.dollar ?: tr("Dólar: sin datos"))
            Text(briefing?.holiday?.let { tr("Próximo feriado: {0}", it) } ?: tr("Feriado: sin datos"))
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = radar::refreshBriefing) { Text(tr("Actualizar")) }
                TextButton(onClick = { editingCity = true }) { Text(tr("Cambiar ciudad")) }
                Spacer(Modifier.weight(1f))
                // Las fuentes de datos van detrás de la (i): no hace falta leerlas cada vez.
                HelpTip(
                    title = tr("De dónde salen estos datos"),
                    details = listOf(tr("Gratis: Open-Meteo.com · exchangerate-api.com · Nager.Date")),
                )
            }
        }

        SectionCard(title = tr("Aviso diario"), icon = Icons.Filled.Schedule) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Column(Modifier.weight(1f)) {
                    Text(tr("Resumen a las %02d:00").format(data.dailyHour), style = MaterialTheme.typography.bodyLarge)
                    TextButton(
                        onClick = {
                            TimePickerDialog(context, { _, hour, _ -> radar.setDaily(true, hour) }, data.dailyHour, 0, true)
                                .show()
                        },
                        contentPadding = PaddingValues(horizontal = 0.dp),
                    ) { Text(tr("Cambiar hora")) }
                }
                Switch(
                    checked = data.dailyEnabled,
                    onCheckedChange = { radar.setDaily(it) },
                )
            }
        }

        SectionCard(title = tr("Pendientes de Google"), icon = Icons.Filled.Checklist) {
            FilledTonalButton(
                onClick = radar::refreshItems,
                enabled = !status.loadingItems,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (status.loadingItems) tr("Revisando…") else tr("Revisar pendientes")) }
            if (status.loadingItems) LinearProgressIndicator(Modifier.fillMaxWidth())
            MutedText(
                tr("Solo lectura. Usa tu plan de Claude.") +
                    if (data.itemsAt > 0) tr(" Última revisión: {0}.", format(data.itemsAt)) else "",
            )
            status.message?.let { Text(it) }
            if (data.items.isEmpty() && data.itemsAt > 0) {
                EmptyHint(Icons.Filled.Checklist, tr("Sin pendientes en tu última revisión."))
            }
            data.items.forEach { item ->
                Box(Modifier.fillMaxWidth().pencilBox(MaterialTheme.colorScheme.outline, width = 1.6.dp, seed = item.title.length)) {
                    Column(Modifier.padding(Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        Text(item.title, style = MaterialTheme.typography.titleSmall)
                        if (item.detail.isNotBlank()) {
                            Text(
                                item.detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        val due = item.due?.let { dueMillis(it) }
                        MutedText(listOfNotNull(item.source.ifBlank { null }, due?.let(::format)).joinToString(" · "))
                        // Dos acciones con forma de botón: la principal con relleno y la otra con icono.
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                            FilledTonalButton(
                                onClick = { newReminder = item.title },
                                contentPadding = PaddingValues(horizontal = Spacing.md),
                                modifier = Modifier.heightIn(min = 40.dp),
                            ) {
                                Icon(Icons.Filled.Alarm, contentDescription = null, modifier = Modifier.size(18.dp))
                                Text(tr("Recordarme"), modifier = Modifier.padding(start = Spacing.xs))
                            }
                            TextButton(
                                onClick = { radar.dismiss(item) },
                                contentPadding = PaddingValues(horizontal = Spacing.md),
                                modifier = Modifier.heightIn(min = 40.dp),
                            ) {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    tr("Descartar"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = Spacing.xs),
                                )
                            }
                        }
                    }
                }
            }
        }

        SectionCard(title = tr("Recordatorios"), icon = Icons.Filled.Alarm) {
            OutlinedButton(onClick = { newReminder = "" }, modifier = Modifier.fillMaxWidth()) {
                Text(tr("Nuevo recordatorio"))
            }
            if (data.reminders.isEmpty()) {
                EmptyHint(Icons.Filled.Alarm, tr("Sin recordatorios todavía."))
            }
            data.reminders.forEachIndexed { index, reminder ->
                if (index > 0) HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(reminder.text, style = MaterialTheme.typography.bodyLarge)
                        MutedText(format(reminder.at))
                    }
                    IconButton(onClick = { radar.removeReminder(reminder.id) }) {
                        Icon(Icons.Filled.Close, contentDescription = tr("Borrar recordatorio"))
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

/** Estado vacío: icono discreto y una frase que explica qué falta. */
@Composable
private fun EmptyHint(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        MutedText(text, Modifier.weight(1f))
    }
}
