package com.dremarc.zafiro.voice

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.speech.RecognitionService
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.content.ContextCompat
import com.dremarc.zafiro.domain.model.ChatException
import com.dremarc.zafiro.domain.model.StreamEvent
import com.dremarc.zafiro.domain.repository.AssistantRepository
import com.dremarc.zafiro.domain.repository.SettingsRepository
import com.dremarc.zafiro.i18n.I18n
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.mods.VoiceMods
import com.dremarc.zafiro.reminders.ReminderService
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

enum class VoiceStatus { Idle, Listening, Thinking, Speaking, Error }

data class HistoryEntry(val heard: String, val outcome: String, val ok: Boolean)

/** Orden a la espera de confirmación, con el texto que se muestra y se lee. */
data class PendingConfirmation(val command: VoiceCommand, val prompt: String)

data class VoiceUiState(
    val status: VoiceStatus = VoiceStatus.Idle,
    val transcript: String = "",
    /** Volumen de la voz entre 0 y 1, para animar el orbe. */
    val amplitude: Float = 0f,
    val reply: String = "",
    val error: String? = null,
    val pending: PendingConfirmation? = null,
    val history: List<HistoryEntry> = emptyList(),
)

/**
 * Asistente de voz de Zafiro: escucha, interpreta (reglas locales y, si no basta, la IA elegida),
 * pide confirmación para llamadas y mensajes, ejecuta y responde hablando.
 * Debe crearse y usarse desde el hilo principal. El permiso RECORD_AUDIO lo pide la pantalla.
 */
class VoiceController(
    context: Context,
    private val assistant: AssistantRepository,
    private val settings: SettingsRepository,
    private val phone: () -> PhoneControl = { NoOpPhoneControl },
    private val languageTag: () -> String = { I18n.language },
    private val mods: VoiceMods = VoiceMods.None,
    reminders: ReminderService? = null,
) {
    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val actions = PhoneActions(app, phone = phone, reminders = reminders)
    private val contacts = ContactResolver(app)
    private val gate = ConfirmationGate()

    private val _state = MutableStateFlow(VoiceUiState())
    val state: StateFlow<VoiceUiState> = _state.asStateFlow()

    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var work: Job? = null
    private var awaitingBodyFor: VoiceCommand.SendMessage? = null
    private var listenAfterSpeech = false
    private var lastRequest = ""
    private var usingExplicitRecognizer = false
    private var forceExplicitRecognizer = false
    private var macroJob: Job? = null
    private var macroAnswer: CompletableDeferred<Boolean>? = null

    fun hasAudioPermission(): Boolean =
        ContextCompat.checkSelfPermission(app, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun hasContactsPermission(): Boolean = contacts.hasPermission()

    fun isRecognitionAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(app)

    /**
     * Si Zafiro es el asistente predeterminado, Android puede usar su stub como reconocedor y fallar
     * con ERROR_CLIENT; en ese caso hay que pedir un reconocedor real de forma explícita.
     */
    private fun defaultRecognizerIsOurs(): Boolean {
        val value = runCatching { Settings.Secure.getString(app.contentResolver, "voice_recognition_service") }.getOrNull()
        val component = value?.let(ComponentName::unflattenFromString) ?: return value.isNullOrBlank()
        return component.packageName == app.packageName
    }

    /** Primer servicio de reconocimiento de otra app, prefiriendo los de Google si están instalados. */
    private fun realRecognizer(): ComponentName? {
        val services = runCatching {
            app.packageManager.queryIntentServices(Intent(RecognitionService.SERVICE_INTERFACE), 0)
        }.getOrDefault(emptyList()).mapNotNull { it.serviceInfo }.filter { it.packageName != app.packageName }
        val pick = PREFERRED_RECOGNIZERS.firstNotNullOfOrNull { pkg -> services.firstOrNull { it.packageName == pkg } }
            ?: services.firstOrNull()
        return pick?.let { ComponentName(it.packageName, it.name) }
    }

    private fun locale(): Locale = Locale.forLanguageTag(languageTag().ifBlank { "es" })

    fun startListening() {
        if (!hasAudioPermission()) return fail(tr("Permiso de micrófono denegado"))
        if (!isRecognitionAvailable()) return fail(tr("Reconocimiento de voz no disponible en este dispositivo"))
        stopSpeaking()
        releaseRecognizer()
        val component = if (forceExplicitRecognizer || defaultRecognizerIsOurs()) realRecognizer() else null
        usingExplicitRecognizer = component != null
        val created = component?.let { runCatching { SpeechRecognizer.createSpeechRecognizer(app, it) }.getOrNull() }
            ?: SpeechRecognizer.createSpeechRecognizer(app).also { usingExplicitRecognizer = false }
        created.setRecognitionListener(listener)
        recognizer = created
        _state.update { it.copy(status = VoiceStatus.Listening, transcript = "", amplitude = 0f, error = null) }
        created.startListening(
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale().toLanguageTag())
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
            },
        )
    }

    fun stopListening() {
        releaseRecognizer()
        stopSpeaking()
        work?.cancel()
        macroJob?.cancel()
        _state.update { it.copy(status = VoiceStatus.Idle, amplitude = 0f) }
    }

    /** Procesa texto escrito como si se hubiera dicho. */
    fun submitText(text: String) {
        if (text.isBlank()) return
        process(text.trim())
    }

    /** Botón Confirmar: ejecuta la orden pendiente. */
    fun confirm() {
        macroAnswer?.let { it.complete(true); return }
        handle(gate.confirm())
    }

    /** Botón Cancelar. */
    fun cancel() {
        macroAnswer?.let { it.complete(false); return }
        awaitingBodyFor = null
        handle(gate.cancel())
        _state.update { it.copy(pending = null) }
    }

    fun shutdown() {
        releaseRecognizer()
        tts?.shutdown()
        tts = null
        ttsReady = false
        scope.cancel()
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onEvent(eventType: Int, params: Bundle?) {}

        override fun onRmsChanged(rmsdB: Float) {
            val level = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
            _state.update { it.copy(amplitude = level) }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            partialResults.first()?.let { text -> _state.update { it.copy(transcript = text) } }
        }

        override fun onResults(results: Bundle?) {
            releaseRecognizer()
            val text = results.first()
            if (text == null) _state.update { it.copy(status = VoiceStatus.Idle, amplitude = 0f) } else process(text)
        }

        override fun onError(error: Int) {
            releaseRecognizer()
            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                    _state.update { it.copy(status = VoiceStatus.Idle, amplitude = 0f, error = tr("No se detectó voz")) }
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                    fail(tr("Sin conexión para el reconocimiento de voz"))
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> fail(tr("Permiso de micrófono denegado"))
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> fail(tr("El reconocedor de voz está ocupado"))
                SpeechRecognizer.ERROR_CLIENT -> {
                    if (!usingExplicitRecognizer && !forceExplicitRecognizer && realRecognizer() != null) {
                        forceExplicitRecognizer = true
                        main.post { startListening() }
                    } else {
                        val message = tr("El reconocimiento de voz del sistema no respondió. Instala o activa la app de Google o Speech Services de Google y vuelve a intentarlo.")
                        fail(message)
                        explain(message)
                    }
                }
                else -> fail(tr("Error de reconocimiento de voz ({0})", error))
            }
        }
    }

    private fun Bundle?.first(): String? =
        this?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.takeIf { it.isNotBlank() }

    private fun releaseRecognizer() {
        recognizer?.destroy()
        recognizer = null
    }

    private fun fail(message: String) {
        _state.update { it.copy(status = VoiceStatus.Error, error = message, amplitude = 0f) }
    }

    /** Lee el error en voz alta sin volver a escuchar, para no entrar en bucle. */
    private fun explain(message: String) {
        say(message, listenAfter = false)
        _state.update { it.copy(status = VoiceStatus.Error, error = message) }
    }

    private fun process(heard: String) {
        _state.update { it.copy(status = VoiceStatus.Thinking, transcript = heard, amplitude = 0f, error = null) }
        work?.cancel()
        if (macroAnswer == null) macroJob?.cancel()
        work = scope.launch {
            try {
                route(heard)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                finish(heard, tr("Algo falló. Inténtalo otra vez."), ok = false, speak = true)
            }
        }
    }

    private suspend fun route(heard: String) {
        macroAnswer?.let { answer ->
            when (CommandParser.affirmation(heard)) {
                true -> answer.complete(true)
                false -> answer.complete(false)
                null -> say(tr("¿Confirmas? Di sí o no."), listenAfter = true)
            }
            return
        }
        if (gate.pending == null && awaitingBodyFor == null) lastRequest = heard
        if (gate.pending != null) {
            val outcome = gate.answer(heard)
            if (outcome is GateOutcome.Unclear) {
                say(tr("¿Confirmas? Di sí o no."), listenAfter = true)
                return
            }
            handle(outcome, heard)
            return
        }
        awaitingBodyFor?.let { partial ->
            awaitingBodyFor = null
            if (CommandParser.affirmation(heard) == false) {
                finish(heard, tr("Cancelado."), ok = true, speak = true)
                return
            }
            propose(heard, partial.copy(text = heard))
            return
        }
        val command = CommandParser.parse(heard) ?: mods.match(heard) ?: askAi(heard)
        if (command is VoiceCommand.ModMacro) {
            runMacro(heard, command)
            return
        }
        if (command is VoiceCommand.SendMessage && command.text.isBlank()) {
            val resolved = resolve(command) as VoiceCommand.SendMessage
            awaitingBodyFor = resolved
            say(tr("¿Qué le digo a {0}?", resolved.displayName ?: resolved.contact), listenAfter = true)
            return
        }
        propose(heard, command)
    }

    private suspend fun propose(heard: String, raw: VoiceCommand) {
        val command = resolve(raw)
        if (command is VoiceCommand.Call && command.number == null) {
            finish(heard, tr("No encuentro el número de {0}. Dame permiso de contactos o dime el número.", command.target), ok = false, speak = true)
            return
        }
        when (val outcome = gate.submit(command)) {
            is GateOutcome.AskConfirmation -> {
                val prompt = confirmationPrompt(outcome.command)
                _state.update { it.copy(pending = PendingConfirmation(outcome.command, prompt), reply = prompt) }
                say(prompt, listenAfter = true)
            }
            else -> handle(outcome, heard)
        }
    }

    private fun runMacro(heard: String, macro: VoiceCommand.ModMacro) {
        macroJob?.cancel()
        macroJob = scope.launch {
            try {
                val result = actions.runMacro(macro, gate, prepare = ::resolve, confirm = ::askDuringMacro)
                finish(heard, result.message, result.ok, speak = true)
            } catch (e: CancellationException) {
                gate.cancel()
                throw e
            } catch (e: Exception) {
                gate.cancel()
                finish(heard, tr("Algo falló. Inténtalo otra vez."), ok = false, speak = true)
            }
        }
    }

    private suspend fun askDuringMacro(command: VoiceCommand): Boolean {
        if (command is VoiceCommand.Call && command.number == null) return false
        val prompt = confirmationPrompt(command)
        val answer = CompletableDeferred<Boolean>()
        macroAnswer = answer
        _state.update { it.copy(pending = PendingConfirmation(command, prompt), reply = prompt) }
        say(prompt, listenAfter = true)
        return try {
            answer.await()
        } finally {
            macroAnswer = null
            _state.update { it.copy(pending = null, status = VoiceStatus.Thinking) }
        }
    }

    private suspend fun resolve(command: VoiceCommand): VoiceCommand = when (command) {
        is VoiceCommand.Call -> if (command.number != null) command else {
            val digits = command.target.takeIf { t -> t.any(Char::isDigit) && t.all { it.isDigit() || it in "+ -()" } }
            if (digits != null) command.copy(number = digits)
            else contacts.find(command.target)?.let { command.copy(number = it.number, displayName = it.name) } ?: command
        }
        is VoiceCommand.SendMessage -> contacts.find(command.contact)
            ?.let { command.copy(number = it.number, displayName = it.name) } ?: command
        else -> command
    }

    private fun handle(outcome: GateOutcome, heard: String = lastRequest) {
        when (outcome) {
            is GateOutcome.Execute -> {
                _state.update { it.copy(pending = null, status = VoiceStatus.Thinking) }
                work = scope.launch {
                    val result = actions.execute(outcome)
                    finish(heard, result.message, result.ok, speak = true)
                }
            }
            is GateOutcome.Cancelled -> {
                _state.update { it.copy(pending = null) }
                finish(heard, tr("Cancelado."), ok = true, speak = true)
            }
            is GateOutcome.Unclear, is GateOutcome.AskConfirmation, GateOutcome.Nothing -> Unit
        }
    }

    private fun finish(heard: String, message: String, ok: Boolean, speak: Boolean) {
        _state.update {
            it.copy(
                reply = message,
                pending = null,
                history = (listOf(HistoryEntry(heard, message, ok)) + it.history).take(MAX_HISTORY),
                status = if (speak) VoiceStatus.Speaking else VoiceStatus.Idle,
            )
        }
        if (speak) say(message, listenAfter = false) else _state.update { it.copy(status = VoiceStatus.Idle) }
    }

    private fun confirmationPrompt(command: VoiceCommand): String = when (command) {
        is VoiceCommand.Call -> tr("¿Llamo a {0}?", command.displayName ?: command.target) +
            (command.number?.let { " ($it)" } ?: "")
        is VoiceCommand.SendMessage -> {
            val via = if (command.channel == MessageChannel.SMS) "SMS" else "WhatsApp"
            tr("¿Envío por {0} a {1}: «{2}»?", via, command.displayName ?: command.contact, command.text)
        }
        else -> tr("¿Confirmas?")
    }

    private suspend fun askAi(heard: String): VoiceCommand {
        AiActionParser.plannerProblem(settings.settings.value)?.let { return VoiceCommand.Reply(it) }
        val planner = AiActionParser.plannerSettings(settings.settings.value, mods.plannerTools())
        val raw = try {
            withTimeoutOrNull(AI_TIMEOUT_MS) {
                withContext(Dispatchers.IO) {
                    val out = StringBuilder()
                    assistant.streamReply(planner, emptyList(), heard, emptyList()).collect { event ->
                        if (event is StreamEvent.TextDelta) out.append(event.text)
                    }
                    out.toString()
                }
            } ?: return VoiceCommand.Reply(tr("La IA tardó demasiado en responder. Inténtalo otra vez."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: ChatException) {
            return VoiceCommand.Reply(tr("No pude consultar la IA: {0}", e.error.userMessage))
        } catch (e: Exception) {
            return VoiceCommand.Reply(tr("No pude consultar la IA. Revisa la conexión y tu clave en Ajustes → Integración API's."))
        }
        return AiActionParser.parse(raw, mods::resolveTool) ?: VoiceCommand.Unknown(heard)
    }

    private fun say(text: String, listenAfter: Boolean) {
        listenAfterSpeech = listenAfter
        _state.update { it.copy(status = VoiceStatus.Speaking, reply = text) }
        val engine = tts
        if (engine == null) {
            tts = TextToSpeech(app) { code ->
                ttsReady = code == TextToSpeech.SUCCESS
                if (ttsReady) {
                    tts?.language = locale()
                    tts?.setOnUtteranceProgressListener(utteranceListener)
                    speakNow(text)
                } else {
                    spokenDone()
                }
            }
        } else if (ttsReady) {
            engine.language = locale()
            speakNow(text)
        } else {
            spokenDone()
        }
    }

    private fun speakNow(text: String) {
        val result = tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "zafiro-voice")
        if (result != TextToSpeech.SUCCESS) spokenDone()
    }

    private fun stopSpeaking() {
        tts?.stop()
        listenAfterSpeech = false
    }

    private val utteranceListener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) {}
        override fun onDone(utteranceId: String?) { main.post { spokenDone() } }
        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String?) { main.post { spokenDone() } }
    }

    private fun spokenDone() {
        if (_state.value.status != VoiceStatus.Speaking) return
        if (listenAfterSpeech) {
            listenAfterSpeech = false
            startListening()
        } else {
            _state.update { it.copy(status = VoiceStatus.Idle) }
        }
    }

    private companion object {
        const val AI_TIMEOUT_MS = 45_000L
        const val MAX_HISTORY = 30
        val PREFERRED_RECOGNIZERS = listOf("com.google.android.googlequicksearchbox", "com.google.android.tts", "com.google.android.as")
    }
}
