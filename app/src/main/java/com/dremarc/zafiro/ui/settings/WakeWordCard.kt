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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.dremarc.zafiro.data.voice.VoskDownloader
import com.dremarc.zafiro.data.voice.VoskState
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.system.QuickAccess
import com.dremarc.zafiro.ui.common.MutedText
import com.dremarc.zafiro.ui.common.SectionCard
import com.dremarc.zafiro.ui.common.ZIcons
import com.dremarc.zafiro.ui.theme.Spacing
import com.dremarc.zafiro.wake.WakeMediaMode
import com.dremarc.zafiro.wake.WakeState
import com.dremarc.zafiro.wake.WakeWord

/**
 * Ajustes → Despertar con «Zafiro». Apagado por defecto. Usa Vosk (sin internet) con una lista
 * de pocas palabras y solo cuando hay sonido; tras 5 segundos sin hablarle vuelve a reposo.
 */
@Composable
internal fun WakeWordCard(refresh: Int) {
    val context = LocalContext.current
    val voskState by remember { VoskDownloader.shared(context) }.state.collectAsState()
    val wakeState by WakeWord.state.collectAsState()
    var enabled by remember { mutableStateOf(WakeWord.isEnabled(context)) }
    var mediaMode by remember { mutableStateOf(WakeWord.mediaMode(context)) }
    val hasMic = remember(refresh) { WakeWord.hasMic(context) }
    val canOpen = remember(refresh) { QuickAccess.isAssistant(context) || Settings.canDrawOverlays(context) }
    val ready = voskState == VoskState.Ready && hasMic

    SectionCard(title = tr("Despertar con «Zafiro»"), icon = ZIcons.Wave) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            MutedText(
                tr("Di «Zafiro» y se abre el panel de voz. En reposo solo reconoce esa palabra, sin internet y sin enviar audio a la IA. Si pasan 5 segundos sin que le hables, vuelve a reposo."),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(value = enabled, enabled = ready || enabled, role = Role.Switch) { on ->
                        enabled = on
                        WakeWord.setEnabled(context, on)
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(tr("Escuchar «Zafiro»"), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Switch(checked = enabled, onCheckedChange = null, enabled = ready || enabled)
            }
            when {
                voskState != VoskState.Ready -> MutedText(tr("Primero baja Vosk en «Reconocimiento de voz», más arriba."))
                !hasMic -> MutedText(tr("Falta el permiso de micrófono (más abajo)."))
                enabled -> MutedText(stateText(wakeState))
            }
            if (enabled) {
                Text(tr("Cuando suena música o un video"), style = MaterialTheme.typography.bodyLarge)
                Column(Modifier.selectableGroup()) {
                    WakeMediaMode.entries.forEach { option ->
                        val label = when (option) {
                            WakeMediaMode.STRICT -> tr("Más estricto")
                            WakeMediaMode.PAUSE -> tr("Pausar la escucha")
                            WakeMediaMode.NORMAL -> tr("Normal")
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(
                                selected = mediaMode == option,
                                role = Role.RadioButton,
                                onClick = {
                                    WakeWord.setMediaMode(context, option)
                                    mediaMode = option
                                },
                            ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                        ) {
                            RadioButton(selected = mediaMode == option, onClick = null)
                            Text(label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
                MutedText(tr("Si el teléfono suena fuerte (un vídeo o música), usa audífonos o baja el volumen: el altavoz se mezcla con tu voz y no se puede separar del todo."))
                MutedText(tr("Gasta algo de batería: el micrófono queda encendido con una notificación fija. Puedes apagarlo desde esa notificación."))
                if (!canOpen) {
                    MutedText(
                        tr("Para que el panel se abra solo sobre otras apps, elige a Zafiro como asistente predeterminado o permite «Mostrar sobre otras apps». Si no, te llega un aviso para tocar."),
                    )
                    OutlinedButton(
                        onClick = {
                            val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            try {
                                context.startActivity(intent)
                            } catch (_: ActivityNotFoundException) {
                                context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) { Text(tr("Permitir mostrar sobre otras apps")) }
                }
            }
        }
    }
}

private fun stateText(state: WakeState): String = when (state) {
    WakeState.Off -> tr("Apagado.")
    WakeState.Loading -> tr("Cargando Vosk…")
    WakeState.Listening -> tr("Escuchando «Zafiro».")
    WakeState.Paused -> tr("En pausa mientras usas la voz.")
    WakeState.MediaPaused -> tr("En pausa mientras suena un video o música")
    WakeState.Retrying -> tr("No puedo abrir el micrófono; reintento con calma.")
    WakeState.Suspended -> tr("Otra app está usando el micrófono; sigo cuando lo suelte.")
    WakeState.Muted -> tr("Android no me deja oír el micrófono. Abre Zafiro después de encender el teléfono y revisa que el micrófono no esté bloqueado.")
    is WakeState.Failed -> state.message
}
