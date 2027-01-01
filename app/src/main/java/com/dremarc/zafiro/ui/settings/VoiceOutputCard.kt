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
import com.dremarc.zafiro.ui.common.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.dremarc.zafiro.ZafiroApplication
import com.dremarc.zafiro.data.voice.CloudTts
import com.dremarc.zafiro.data.voice.ElevenLabsTts
import com.dremarc.zafiro.data.voice.SpeechVoice
import com.dremarc.zafiro.data.voice.TtsEngine
import com.dremarc.zafiro.data.voice.VoiceOption
import com.dremarc.zafiro.data.voice.VoiceSelection
import com.dremarc.zafiro.domain.model.FreeProvider
import com.dremarc.zafiro.i18n.I18n
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.ui.common.MutedText
import com.dremarc.zafiro.ui.common.SectionCard
import com.dremarc.zafiro.ui.common.ZIcons
import com.dremarc.zafiro.ui.theme.Spacing
import com.dremarc.zafiro.wake.WakeWord
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

/** Tiempo de sobra para decir la frase de prueba. */
private const val SAMPLE_MILLIS = 10_000L

/** Selector de la voz que lee las respuestas, con muestra y velocidad. */
@Composable
internal fun VoiceOutputCard() {
    val context = LocalContext.current
    val voice = remember { SpeechVoice(context) }
    val language = I18n.language
    var engine by remember { mutableStateOf<TextToSpeech?>(null) }
    var selected by remember(language) { mutableStateOf(voice.voiceName(language)) }
    var offlineOnly by remember { mutableStateOf(voice.offlineOnly) }
    var syncText by remember { mutableStateOf(voice.syncText) }
    var timingLogs by remember { mutableStateOf(voice.timingLogs) }
    var rate by remember { mutableFloatStateOf(voice.rate) }
    var pitch by remember { mutableFloatStateOf(voice.pitch) }
    var choosing by remember { mutableStateOf(false) }
    var choosingCloud by remember { mutableStateOf(false) }

    val container = (context.applicationContext as ZafiroApplication).container
    val speaker = remember { container.voiceSpeaker(voice) }

    DisposableEffect(Unit) {
        var created: TextToSpeech? = null
        created = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) engine = created
        }
        onDispose {
            speaker.shutdown()
            WakeWord.resume(speaker)
            engine = null
            created?.shutdown()
        }
    }

    val choices = remember(engine, language, offlineOnly) { engine?.let { voice.choices(it, language) }.orEmpty() }
    val labels = voiceLabels(choices)
    val sample = tr("Hola, soy Zafiro. Así sonaré cuando te responda.")
    val settings by container.settingsRepository.settings.collectAsState()
    var source by remember { mutableStateOf(voice.engine) }
    var cloudVoice by remember(source) { mutableStateOf(voice.cloudVoice(source)) }
    var cloudPrivate by remember { mutableStateOf(voice.cloudPrivate) }
    var elevenKey by remember { mutableStateOf("") }
    var hasElevenKey by remember { mutableStateOf(container.voiceKeys.elevenLabsKey.isNotBlank()) }
    val scope = rememberCoroutineScope()
    var pauseWake by remember { mutableStateOf<Job?>(null) }
    var sampleFailed by remember { mutableStateOf(false) }
    val hasKey = when (source) {
        TtsEngine.SYSTEM, TtsEngine.LOCAL -> true
        TtsEngine.GEMINI -> settings.freeAi[FreeProvider.GEMINI]?.apiKeys.orEmpty().isNotEmpty()
        TtsEngine.ELEVENLABS -> hasElevenKey
    }

    fun playWithSystem() {
        val tts = engine ?: return
        if (voice.apply(tts, language) != null) tts.speak(sample, TextToSpeech.QUEUE_FLUSH, null, "zafiro-sample")
    }
    fun playSample() {
        // La frase de prueba dice «soy Zafiro»: no debe despertar la escucha.
        pauseWake?.cancel()
        pauseWake = scope.launch {
            WakeWord.pause(speaker)
            delay(SAMPLE_MILLIS)
            WakeWord.resume(speaker)
        }
        sampleFailed = false
        engine?.stop()
        val handled = speaker.speak(sample, language, private = false, onDone = {}, onFallback = {
            sampleFailed = true
            playWithSystem()
        })
        if (handled) return
        sampleFailed = source != TtsEngine.SYSTEM
        playWithSystem()
    }
    fun select(name: String) {
        selected = name
        voice.setVoiceName(language, name)
        playSample()
    }

    SectionCard(title = tr("Voz de las respuestas"), icon = ZIcons.Wave) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            listOf(
                TtsEngine.SYSTEM to tr("Voz del teléfono"),
                TtsEngine.GEMINI to "Gemini",
                TtsEngine.ELEVENLABS to "ElevenLabs",
                TtsEngine.LOCAL to tr("Voz local claude"),
            ).forEach { (option, label) ->
                VoiceRow(label, source == option) {
                    speaker.stop()
                    sampleFailed = false
                    source = option
                    voice.engine = option
                }
            }
            if (source == TtsEngine.LOCAL) {
                MutedText(tr("Funciona sin conexión y el texto no sale del teléfono. Solo habla español."))
                if (!container.voiceAddon.installed()) MutedText(tr("Falta el complemento: instálalo en Mods → Mods recomendados."))
                MutedText(tr("Ajustes de la voz del teléfono, que se usa si la local falla:"))
            }
            if (source.cloud) {
                val provider = if (source == TtsEngine.GEMINI) "Google (Gemini)" else "ElevenLabs"
                MutedText(tr("El texto que se lee se envía a {0} y puede gastar cuota o costar dinero. Si falla, tarda o el texto es largo, se usa la voz del teléfono.", provider))
                if (source == TtsEngine.GEMINI) {
                    MutedText(tr("Usa tu clave de Gemini. En el plan gratuito, Google puede usar ese texto para mejorar sus productos."))
                    if (!hasKey) MutedText(tr("Falta la clave de Gemini: añádela en Ajustes → IA y claves → Otras IA."))
                } else {
                    OutlinedTextField(
                        value = elevenKey,
                        onValueChange = { elevenKey = it },
                        label = { Text(if (hasElevenKey) tr("Clave de ElevenLabs (guardada)") else tr("Clave de ElevenLabs")) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedButton(
                        onClick = {
                            container.voiceKeys.elevenLabsKey = elevenKey
                            hasElevenKey = elevenKey.isNotBlank()
                            elevenKey = ""
                        },
                        enabled = elevenKey.isNotBlank() || hasElevenKey,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Text(if (elevenKey.isBlank() && hasElevenKey) tr("Borrar clave") else tr("Guardar clave"))
                    }
                }
                OutlinedButton(onClick = { choosingCloud = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(tr("Voz: {0}", cloudLabel(source, cloudVoice)))
                }
                SwitchRow(
                    title = tr("Contenido privado en la nube"),
                    subtitle = tr("Envía también mensajes, notificaciones, confirmaciones, recordatorios y la lectura del chat. Apagado, eso lo lee la voz del teléfono."),
                    checked = cloudPrivate,
                    onCheckedChange = {
                        cloudPrivate = it
                        voice.cloudPrivate = it
                    },
                )
                MutedText(tr("Ajustes de la voz del teléfono, para lo que no va a la nube:"))
            }
            SwitchRow(
                title = tr("Texto al ritmo de la voz"),
                subtitle = tr("En el panel, la respuesta aparece mientras se dice. Si la voz falla o está apagada, sale entera."),
                checked = syncText,
                onCheckedChange = {
                    syncText = it
                    voice.syncText = it
                },
            )
            SwitchRow(
                title = tr("Medir tiempos de la voz"),
                subtitle = tr("Para depurar: anota en el registro del sistema (logcat) cuánto tarda cada paso. No guarda lo que dices."),
                checked = timingLogs,
                onCheckedChange = {
                    timingLogs = it
                    voice.timingLogs = it
                },
            )
            MutedText(tr("Las voces «en línea» envían el texto que se lee al proveedor del motor de voz (Google)."))
            SwitchRow(
                title = tr("Solo voces sin conexión"),
                subtitle = tr("La voz del teléfono no envía el texto fuera."),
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
            val tone = tr("Tono: {0}", String.format(Locale.getDefault(), "%.1f", pitch))
            Text(tone, style = MaterialTheme.typography.bodyMedium)
            Slider(
                value = pitch,
                onValueChange = { pitch = (it * 10).roundToInt() / 10f },
                onValueChangeFinished = { voice.pitch = pitch },
                valueRange = VoiceSelection.MIN_PITCH..VoiceSelection.MAX_PITCH,
                modifier = Modifier.semantics { contentDescription = tone },
            )
            OutlinedButton(onClick = ::playSample, enabled = engine != null, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(tr("Escuchar muestra"))
            }
            if (sampleFailed) {
                MutedText(
                    if (source == TtsEngine.LOCAL) tr("No se pudo usar la voz local. Suena la del teléfono.")
                    else tr("No se pudo usar la voz en la nube (revisa la clave, la cuota y la conexión). Suena la del teléfono."),
                )
            }
        }
    }

    if (choosingCloud) {
        AlertDialog(
            onDismissRequest = { choosingCloud = false },
            title = { Text(tr("Elige una voz")) },
            text = {
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(CloudTts.provider(source)?.voices.orEmpty()) { id ->
                        VoiceRow(cloudLabel(source, id), cloudVoice == id) {
                            cloudVoice = id
                            voice.setCloudVoice(source, id)
                            playSample()
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { choosingCloud = false }, modifier = Modifier.heightIn(min = 48.dp)) { Text(tr("Cerrar")) }
            },
        )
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

private fun cloudLabel(engine: TtsEngine, id: String): String {
    if (engine == TtsEngine.ELEVENLABS) return ElevenLabsTts.names[id] ?: id
    val style = when (id) {
        "Sulafat" -> tr("cálida")
        "Achird" -> tr("amable")
        "Vindemiatrix" -> tr("suave")
        "Achernar" -> tr("delicada")
        "Aoede" -> tr("ligera")
        "Puck" -> tr("animada")
        "Charon" -> tr("informativa")
        "Kore" -> tr("firme")
        else -> return id
    }
    return "$id · $style"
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
