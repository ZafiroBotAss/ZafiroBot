package com.dremarc.zafiro.ui.settings

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import com.dremarc.zafiro.ui.common.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.dremarc.zafiro.data.voice.OnDeviceLanguage
import com.dremarc.zafiro.data.voice.SpeechChoice
import com.dremarc.zafiro.data.voice.SpeechChoiceStore
import com.dremarc.zafiro.data.voice.SpeechEngines
import com.dremarc.zafiro.data.voice.VoskDownloader
import com.dremarc.zafiro.data.voice.VoskState
import com.dremarc.zafiro.i18n.I18n
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.ui.common.MutedText
import com.dremarc.zafiro.ui.common.SectionCard
import com.dremarc.zafiro.ui.common.ZIcons
import com.dremarc.zafiro.ui.theme.Spacing

/**
 * Ajustes → Reconocimiento de voz: el del sistema (con internet), el del teléfono sin internet o
 * Vosk. Si el elegido falla, Zafiro vuelve solo al del sistema.
 */
@Composable
internal fun SpeechEngineCard() {
    val context = LocalContext.current
    val store = remember { SpeechChoiceStore(context) }
    var choice by remember { mutableStateOf(store.choice) }
    val vosk = remember { VoskDownloader.shared(context) }
    val voskState by vosk.state.collectAsState()
    val language = I18n.language.ifBlank { "es" }
    var phoneStatus by remember { mutableStateOf(OnDeviceLanguage.Status.UNKNOWN) }
    var recheck by remember { mutableIntStateOf(0) }
    LaunchedEffect(recheck, language) {
        OnDeviceLanguage.check(context, language) { phoneStatus = it }
    }

    fun select(value: SpeechChoice) {
        choice = value
        store.choice = value
    }

    SectionCard(title = tr("Reconocimiento de voz"), icon = ZIcons.Mic) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            MutedText(tr("Elige quién convierte tu voz en texto. Si el elegido falla, Zafiro usa el del sistema."))
            EngineOption(tr("Del sistema (suele usar internet)"), choice == SpeechChoice.SYSTEM) { select(SpeechChoice.SYSTEM) }
            EngineOption(tr("Del teléfono, sin internet"), choice == SpeechChoice.PHONE_OFFLINE) { select(SpeechChoice.PHONE_OFFLINE) }
            if (choice == SpeechChoice.PHONE_OFFLINE) {
                MutedText(phoneStatusText(phoneStatus, SpeechEngines.onDeviceAvailable(context)))
            }
            // Siempre a mano, aunque no se haya elegido: así el español ya está si un día se va el internet.
            if (phoneStatus == OnDeviceLanguage.Status.DOWNLOADABLE) {
                if (choice != SpeechChoice.PHONE_OFFLINE) MutedText(tr("Baja el idioma para poder hablarle a Zafiro sin internet."))
                OutlinedButton(
                    onClick = {
                        OnDeviceLanguage.download(context, language)
                        recheck++
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(tr("Bajar el idioma al teléfono")) }
            }
            EngineOption(tr("Vosk, sin internet (solo español)"), choice == SpeechChoice.VOSK) { select(SpeechChoice.VOSK) }
            if (choice == SpeechChoice.VOSK) VoskControls(voskState, vosk)
        }
    }
}

@Composable
private fun VoskControls(state: VoskState, vosk: VoskDownloader) {
    when (state) {
        VoskState.Missing -> {
            MutedText(tr("Se baja aparte, unos 50 MB en total. Usa más memoria y se equivoca algo más con ruido."))
            OutlinedButton(onClick = vosk::download, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(tr("Bajar Vosk"))
            }
        }
        is VoskState.Downloading -> {
            MutedText(tr("Bajando: {0}", state.step))
            LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth())
            TextButton(onClick = vosk::cancel, modifier = Modifier.heightIn(min = 48.dp)) { Text(tr("Cancelar")) }
        }
        VoskState.Ready -> {
            MutedText(tr("Vosk está listo. Funciona sin internet."))
            TextButton(onClick = vosk::delete, modifier = Modifier.heightIn(min = 48.dp)) { Text(tr("Borrar Vosk")) }
        }
        is VoskState.Failed -> {
            MutedText(state.message)
            OutlinedButton(onClick = vosk::download, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(tr("Reintentar"))
            }
        }
    }
}

private fun phoneStatusText(status: OnDeviceLanguage.Status, available: Boolean): String = when {
    !available && Build.VERSION.SDK_INT < 31 -> tr("Necesita Android 12 o más. Se usará el del sistema.")
    !available -> tr("Este teléfono no tiene reconocimiento sin internet. Se usará el del sistema.")
    status == OnDeviceLanguage.Status.INSTALLED -> tr("El idioma ya está en el teléfono.")
    status == OnDeviceLanguage.Status.DOWNLOADING -> tr("El teléfono está bajando el idioma.")
    status == OnDeviceLanguage.Status.DOWNLOADABLE -> tr("Falta bajar el idioma al teléfono.")
    status == OnDeviceLanguage.Status.UNSUPPORTED -> tr("Este idioma no está disponible sin internet. Se usará el del sistema.")
    else -> tr("No se pudo comprobar el idioma. Pruébalo hablando.")
}

@Composable
private fun EngineOption(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}
