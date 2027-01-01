package com.dremarc.zafiro.ui.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import com.dremarc.zafiro.ui.common.OutlinedButton
import com.dremarc.zafiro.ui.common.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.overlay.OrbPrefs
import com.dremarc.zafiro.ui.common.ShortHelp
import com.dremarc.zafiro.ui.common.MutedText
import com.dremarc.zafiro.ui.theme.Spacing

@Composable
internal fun OverlayOrbCard(refresh: Int) {
    val context = LocalContext.current
    val prefs = remember { OrbPrefs(context) }
    val granted = remember(refresh) { prefs.canDraw() }
    var orbOn by remember { mutableStateOf(prefs.enabled) }
    val packageUri = Uri.parse("package:${context.packageName}")
    PermissionCard(
        title = tr("Mostrar sobre otras apps"),
        icon = com.dremarc.zafiro.ui.common.ZIcons.Wave,
        enabled = granted,
        description = tr("Permite que Zafiro muestre un orbe pequeño sobre la app que estás usando al decir «Zafiro», sin ocupar toda la pantalla."),
        action = tr("Abrir permiso de superposición"),
        onClick = {
            val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, packageUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                context.startActivity(intent)
            } catch (_: ActivityNotFoundException) {
                context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        },
    )
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .toggleable(value = orbOn, role = Role.Switch) {
                    orbOn = it
                    prefs.enabled = it
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(tr("Mostrar el orbe sobre otras apps"), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Switch(checked = orbOn, onCheckedChange = null)
        }
        if (!granted) MutedText(tr("El orbe solo aparece si das el permiso de arriba; sin él se abre el panel de voz."))
        ShortHelp(
            summary = tr("En Xiaomi hay dos permisos más."),
            title = tr("Permisos en Xiaomi"),
            details = listOf(tr("En Xiaomi o HyperOS, en los permisos de la app activa también «Mostrar ventanas emergentes mientras se ejecuta en segundo plano» e «Inicio automático».")),
        )
        OutlinedButton(
            onClick = {
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                try {
                    context.startActivity(intent)
                } catch (_: ActivityNotFoundException) {
                    context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) { Text(tr("Abrir ficha de la app")) }
    }
}
