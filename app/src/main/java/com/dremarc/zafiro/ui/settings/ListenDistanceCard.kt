package com.dremarc.zafiro.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import com.dremarc.zafiro.ui.common.OutlinedButton
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import android.Manifest
import android.content.pm.PackageManager
import com.dremarc.zafiro.data.voice.ListenDistance
import com.dremarc.zafiro.data.voice.ListenPrefs
import com.dremarc.zafiro.data.voice.MicCalibration
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.ui.common.MutedText
import com.dremarc.zafiro.ui.common.SectionCard
import com.dremarc.zafiro.ui.common.ZIcons
import com.dremarc.zafiro.ui.theme.Spacing
import kotlin.math.roundToInt

/** Hasta dónde escuchan «Zafiro», interrumpir hablando y Vosk, con calibración opcional. */
@Composable
internal fun ListenDistanceCard() {
    val context = LocalContext.current
    val prefs = remember { ListenPrefs(context) }
    var distance by remember { mutableStateOf(prefs.distance) }
    var calibrated by remember { mutableStateOf(prefs.calibratedDb) }
    var measuring by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    SectionCard(title = tr("Distancia de escucha"), icon = ZIcons.Mic) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            MutedText(
                tr(
                    "Ignora voces lejanas en la palabra «Zafiro», al interrumpir hablando y en el dictado con Vosk. " +
                        "El reconocedor del sistema (Google) no lo permite: puede seguir oyendo voces lejanas."
                )
            )
            Column(Modifier.selectableGroup()) {
                ListenDistance.entries.forEach { option ->
                    val label = when (option) {
                        ListenDistance.NEAR -> tr("Cerca (solo tú, hasta 1 m)")
                        ListenDistance.NORMAL -> tr("Normal")
                        ListenDistance.FAR -> tr("Lejos")
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(
                            selected = distance == option,
                            role = Role.RadioButton,
                            onClick = {
                                prefs.distance = option
                                distance = option
                            },
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                    ) {
                        RadioButton(selected = distance == option, onClick = null)
                        Text(label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
            MutedText(tr("Calibrar: toca el botón y di una frase normal, con el teléfono a la distancia de siempre. Solo se guarda un número."))
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                    enabled = !measuring,
                    onClick = {
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                            message = tr("Permiso de micrófono denegado")
                            return@OutlinedButton
                        }
                        measuring = true
                        message = tr("Di una frase normal…")
                        MicCalibration.measure(context) { level ->
                            measuring = false
                            if (level == null) {
                                message = tr("No te oí bien. Prueba otra vez.")
                            } else {
                                prefs.calibratedDb = level
                                calibrated = level
                                message = tr("Listo: tu voz llega a {0} dB.", level.roundToInt())
                            }
                        }
                    },
                ) { Text(tr("Calibrar")) }
                if (calibrated != null && !measuring) {
                    TextButton(onClick = {
                        prefs.calibratedDb = null
                        calibrated = null
                        message = tr("Calibración borrada.")
                    }) { Text(tr("Borrar calibración")) }
                }
            }
            message?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
            MutedText(tr("La escucha de «Zafiro» usa el cambio la próxima vez que arranca."))
        }
    }
}
