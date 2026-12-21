package com.dremarc.zafiro.ui.settings

import android.speech.tts.TextToSpeech
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.dremarc.zafiro.data.voice.SpeechVoice
import com.dremarc.zafiro.data.voice.VoiceOption
import com.dremarc.zafiro.data.voice.VoiceSelection
import com.dremarc.zafiro.i18n.I18n
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.ui.common.MutedText
import com.dremarc.zafiro.ui.common.SectionCard
import com.dremarc.zafiro.ui.common.ZIcons
import com.dremarc.zafiro.ui.theme.Spacing
import java.util.Locale
import kotlin.math.roundToInt

/** Selector de la voz que lee las respuestas, con muestra y velocidad. */
@Composable
internal fun VoiceOutputCard() {
    val context = LocalContext.current
    val voice = remember { SpeechVoice(context) }
    val language = I18n.language
    var engine by remember { mutableStateOf<TextToSpeech?>(null) }
    var selected by remember(language) { mutableStateOf(voice.voiceName(language)) }
    var offlineOnly by remember { mutableStateOf(voice.offlineOnly) }
    var rate by remember { mutableFloatStateOf(voice.rate) }
    var choosing by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        var created: TextToSpeech? = null
        created = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) engine = created
        }
        onDispose {
            engine = null
            created?.shutdown()
        }
    }

    val choices = remember(engine, language, offlineOnly) { engine?.let { voice.choices(it, language) }.orEmpty() }
    val labels = voiceLabels(choices)
    val sample = tr("Hola, soy Zafiro. Así sonaré cuando te responda.")
    fun playSample() {
        val tts = engine ?: return
        if (voice.apply(tts, language) != null) tts.speak(sample, TextToSpeech.QUEUE_FLUSH, null, "zafiro-sample")
    }
    fun select(name: String) {
        selected = name
        voice.setVoiceName(language, name)
        playSample()
    }

    SectionCard(title = tr("Voz de las respuestas"), icon = ZIcons.Wave) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            MutedText(tr("Las voces «en línea» envían el texto que se lee al proveedor del motor de voz (Google)."))
            SwitchRow(
                title = tr("Solo voces sin conexión"),
                subtitle = tr("El texto leído no sale del teléfono."),
                checked = offlineOnly,
                onCheckedChange = {
                    offlineOnly = it
                    voice.offlineOnly = it
                },
            )
            OutlinedButton(onClick = { choosing = true }, enabled = engine != null, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(tr("Voz: {0}", labels[selected] ?: tr("Automática")))
            }
            val speed = tr("Velocidad: {0}×", String.format(Locale.getDefault(), "%.1f", rate))
            Text(speed, style = MaterialTheme.typography.bodyMedium)
            Slider(
                value = rate,
                onValueChange = { rate = (it * 10).roundToInt() / 10f },
                onValueChangeFinished = { voice.rate = rate },
                valueRange = VoiceSelection.MIN_RATE..VoiceSelection.MAX_RATE,
                modifier = Modifier.semantics { contentDescription = speed },
            )
            OutlinedButton(onClick = ::playSample, enabled = engine != null, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(tr("Escuchar muestra"))
            }
        }
    }

    if (choosing) {
        AlertDialog(
            onDismissRequest = { choosing = false },
            title = { Text(tr("Elige una voz")) },
            text = {
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    item { VoiceRow(tr("Automática"), selected !in labels) { select("") } }
                    items(choices, key = { it.name }) { option ->
                        VoiceRow(labels.getValue(option.name), selected == option.name) { select(option.name) }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { choosing = false }, modifier = Modifier.heightIn(min = 48.dp)) { Text(tr("Cerrar")) }
            },
        )
    }
}

/** Los nombres del motor son códigos: se muestran como país, número y si usa la red. */
private fun voiceLabels(choices: List<VoiceOption>): Map<String, String> =
    choices.groupBy { it.locale.displayCountry.ifBlank { it.locale.displayLanguage } }
        .flatMap { (place, voices) ->
            voices.sortedBy { it.name }.mapIndexed { index, option ->
                val network = if (option.online) tr("en línea") else tr("sin conexión")
                option.name to "$place ${index + 1} · $network"
            }
        }
        .toMap()

@Composable
private fun VoiceRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}
