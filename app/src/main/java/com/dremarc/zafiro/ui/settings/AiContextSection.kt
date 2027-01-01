package com.dremarc.zafiro.ui.settings

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import com.dremarc.zafiro.ui.common.HorizontalDivider
import com.dremarc.zafiro.ui.common.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.phonecontext.ContextSettings
import com.dremarc.zafiro.phonecontext.ContextSettingsStore
import com.dremarc.zafiro.ui.common.MutedText
import com.dremarc.zafiro.ui.common.SectionCard
import com.dremarc.zafiro.ui.common.ZIcons
import com.dremarc.zafiro.ui.theme.Spacing

/** Cada fuente de datos del teléfono con su interruptor; se guarda al tocar. */
@Composable
fun AiContextSection(store: ContextSettingsStore) {
    val context = LocalContext.current
    var current by remember { mutableStateOf(store.load()) }
    var denied by remember { mutableStateOf(false) }

    fun change(next: ContextSettings) {
        current = next
        store.save(next)
    }

    val calendar = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        denied = !granted
        change(current.copy(calendar = granted))
    }
    val calendarGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
    val listening = NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    SectionCard(title = tr("Qué puede ver la IA"), icon = ZIcons.Auto) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            MutedText(tr("Lo que actives se envía a la IA que responda, incluidas las gratuitas, cuando tu pregunta lo necesita. Nunca se envían SMS, chats, contactos, teléfonos ni códigos de verificación."))
            SwitchRow(tr("Pendientes"), current.tasks, { change(current.copy(tasks = it)) })
            HorizontalDivider()
            SwitchRow(tr("Recordatorios"), current.reminders, { change(current.copy(reminders = it)) })
            HorizontalDivider()
            SwitchRow(tr("Fecha y hora"), current.dateTime, { change(current.copy(dateTime = it)) })
            HorizontalDivider()
            SwitchRow(tr("Batería"), current.battery, { change(current.copy(battery = it)) })
            HorizontalDivider()
            SwitchRow(
                title = tr("Calendario"),
                checked = current.calendar && calendarGranted,
                onCheckedChange = { on ->
                    denied = false
                    if (on && !calendarGranted) calendar.launch(Manifest.permission.READ_CALENDAR)
                    else change(current.copy(calendar = on))
                },
                subtitle = if (denied) tr("Sin permiso de calendario. Actívalo en los ajustes de la app.") else tr("Eventos de hoy y los próximos días"),
            )
            HorizontalDivider()
            SwitchRow(
                title = tr("Notificaciones recientes"),
                checked = current.notifications,
                onCheckedChange = { change(current.copy(notifications = it)) },
                subtitle = if (listening) tr("Sin las de mensajería") else tr("Necesita el acceso a notificaciones"),
            )
            if (current.notifications && !listening) {
                OutlinedButton(
                    onClick = {
                        try {
                            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        } catch (_: ActivityNotFoundException) {
                        }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(tr("Abrir acceso a notificaciones")) }
            }
            HorizontalDivider()
            SwitchRow(
                title = tr("Notas de la memoria"),
                checked = current.memory,
                onCheckedChange = { change(current.copy(memory = it)) },
                subtitle = tr("Lo que Zafiro tiene guardado sobre ti"),
            )
        }
    }
}
