package com.dremarc.zafiro.ui.settings

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import com.dremarc.zafiro.ui.common.ShortHelp
import com.dremarc.zafiro.ui.common.neonGlow
import com.dremarc.zafiro.ui.theme.Glow
import androidx.compose.ui.graphics.vector.ImageVector
import com.dremarc.zafiro.ui.common.IconBadge
import com.dremarc.zafiro.ui.common.ZIcons
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.system.BackgroundSystem
import com.dremarc.zafiro.system.QuickAccess
import com.dremarc.zafiro.ui.common.MutedText
import com.dremarc.zafiro.ui.common.SectionCard
import com.dremarc.zafiro.ui.theme.Spacing

internal fun openFirst(context: Context, vararg actions: String) {
    for (action in actions) {
        try {
            context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        } catch (_: ActivityNotFoundException) {
        }
    }
}

internal fun hasMicrophone(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

internal fun openAssistantSettings(context: Context) =
    openFirst(context, Settings.ACTION_VOICE_INPUT_SETTINGS, Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS, Settings.ACTION_SETTINGS)

internal fun openOverlaySettings(context: Context) {
    val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

@Composable
internal fun rememberResumeTick(): Int {
    var tick by remember { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) tick++ }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return tick
}

@Composable
internal fun VoiceIntroNote() {
    ShortHelp(
        summary = tr("Opcional. Nada sale del teléfono salvo lo que le pides a la IA."),
        title = tr("Privacidad"),
        details = listOf(tr("Todo es opcional y lo activas tú. Nada sale del teléfono salvo lo que tú le pides a la IA; Zafiro no guarda ni registra lo que lee.")),
    )
}

@Composable
internal fun MicPermissionCard(refresh: Int) {
    val context = LocalContext.current
    var granted by remember(refresh) { mutableStateOf(hasMicrophone(context)) }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = hasMicrophone(context) }
    PermissionCard(
        title = tr("Micrófono"),
        icon = ZIcons.Mic,
        enabled = granted,
        description = tr("Para escucharte cuando hablas con el asistente. El reconocimiento de voz lo hace el sistema."),
        action = tr("Conceder permiso"),
        onClick = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) },
    )
}

@Composable
internal fun AccessibilityPermissionCard(refresh: Int) {
    val context = LocalContext.current
    val enabled = remember(refresh) { BackgroundSystem.accessibilityOn(context) }
    var showDisclosure by remember { mutableStateOf(false) }
    PermissionCard(
        title = tr("Accesibilidad"),
        icon = ZIcons.Accessibility,
        enabled = enabled,
        description = tr("Permite leer lo que hay en pantalla y pulsar o escribir por ti cuando lo pides."),
        action = tr("Abrir ajustes de accesibilidad"),
        onClick = { showDisclosure = true },
    )
    if (showDisclosure) AccessibilityDisclosureDialog(onDismiss = { showDisclosure = false })
}

@Composable
internal fun NotificationAccessCard(refresh: Int) {
    val context = LocalContext.current
    val enabled = remember(refresh) { NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName) }
    PermissionCard(
        title = tr("Acceso a notificaciones"),
        icon = ZIcons.Notifications,
        enabled = enabled,
        description = tr("Permite leerte tus notificaciones recientes. Solo se guardan en memoria, nunca en disco."),
        action = tr("Abrir acceso a notificaciones"),
        onClick = { openFirst(context, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) },
    )
}

@Composable
internal fun DefaultAssistantCard(refresh: Int) {
    val context = LocalContext.current
    val enabled = remember(refresh) { QuickAccess.isAssistant(context) }
    PermissionCard(
        title = tr("Asistente predeterminado"),
        icon = ZIcons.Gem,
        enabled = enabled,
        description = tr("Para llamar a Zafiro con el gesto de asistente o manteniendo pulsado el botón de encendido."),
        action = tr("Abrir ajustes del asistente"),
        onClick = { openAssistantSettings(context) },
    )
}

@Composable
internal fun AccessibilityDisclosureDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Uso del servicio de accesibilidad")) },
        text = {
            Text(
                tr(
                    "Zafiro usa el servicio de accesibilidad de Android solo para que el asistente de voz pueda leer el texto de la pantalla que tienes abierta, pulsar botones y escribir en campos cuando tú se lo pides. " +
                        "No lee campos de contraseña, no guarda ni registra lo que ve y no lo envía a ningún sitio salvo el texto que tú decidas mandar a la IA. " +
                        "Puedes desactivarlo cuando quieras en los ajustes de accesibilidad."
                )
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onDismiss()
                    openFirst(context, Settings.ACTION_ACCESSIBILITY_SETTINGS)
                },
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text(tr("Entiendo y continúo")) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text(tr("Cancelar")) }
        },
    )
}

@Composable
internal fun PermissionCard(title: String, icon: ImageVector, enabled: Boolean, description: String, action: String, onClick: () -> Unit) {
    SectionCard {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md), modifier = Modifier.weight(1f)) {
                    IconBadge(icon)
                    Text(title, style = MaterialTheme.typography.titleMedium)
                }
                StatusDot(enabled)
                Text(
                    if (enabled) tr("Activado") else tr("Desactivado"),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            MutedText(description)
            OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(action) }
        }
    }
}

/** Punto de estado: neón zafiro encendido o gris apagado. */
@Composable
private fun StatusDot(enabled: Boolean) {
    val color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    androidx.compose.foundation.layout.Box(
        Modifier.padding(end = Spacing.sm).size(8.dp)
            .then(if (enabled) Modifier.neonGlow(Glow.strong, 1f) else Modifier)
            .background(color, CircleShape),
    )
}
