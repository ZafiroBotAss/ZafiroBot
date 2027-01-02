package com.dremarc.zafiro.voice

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.content.ContextCompat
import com.dremarc.zafiro.data.voice.AudioTuning
import com.dremarc.zafiro.data.welcome.WelcomeHooks
import com.dremarc.zafiro.domain.welcome.AnswerAction
import com.dremarc.zafiro.domain.welcome.WelcomeAnswers
import com.dremarc.zafiro.domain.welcome.WelcomeProgress
import com.dremarc.zafiro.domain.welcome.WelcomeStep
import com.dremarc.zafiro.data.voice.BargeInDetector
import com.dremarc.zafiro.data.voice.BargeInPrefs
import com.dremarc.zafiro.data.voice.ListenTimeouts
import com.dremarc.zafiro.data.voice.VoiceSpeaker
import com.dremarc.zafiro.data.voice.SpeechCallbacks
import com.dremarc.zafiro.data.voice.SpeechEngines
import com.dremarc.zafiro.data.voice.SpeechFocus
import com.dremarc.zafiro.data.voice.SpeechRecognizers
import com.dremarc.zafiro.data.voice.SpeechRequest
import com.dremarc.zafiro.data.voice.SpeechSession
import com.dremarc.zafiro.data.voice.SpeechText
import com.dremarc.zafiro.system.AllowedAppsStore
import com.dremarc.zafiro.data.voice.SpeechVoice
import com.dremarc.zafiro.data.voice.TtsEngine
import com.dremarc.zafiro.data.voice.Headphones
import com.dremarc.zafiro.data.voice.VoiceTiming
import com.dremarc.zafiro.data.voice.RoleStore
import com.dremarc.zafiro.data.voice.TranscriptStore
import com.dremarc.zafiro.domain.model.FreeProvider
import com.dremarc.zafiro.domain.model.NativeLocal
import com.dremarc.zafiro.domain.routing.ResponseMarks
import com.dremarc.zafiro.domain.model.ChatException
import com.dremarc.zafiro.domain.model.Role
import com.dremarc.zafiro.phonecontext.PhoneContextSource
import com.dremarc.zafiro.phonecontext.PhoneSnapshot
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

/** Reglas sobre el micrófono cuando el panel se cierra, sin Android para poder probarlas. */
internal object VoiceSession {
    fun canListen(panelClosed: Boolean): Boolean = !panelClosed

    fun canArmBargeIn(listenAfter: Boolean, panelClosed: Boolean, available: Boolean): Boolean =
        !listenAfter && !panelClosed && available

    /** Escuchando o en error no queda nada en marcha: debe quedar libre para la palabra «Zafiro». */
    fun statusOnClose(status: VoiceStatus): VoiceStatus =
        if (status == VoiceStatus.Listening || status == VoiceStatus.Error) VoiceStatus.Idle else status
}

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
    /** Letras de [reply] ya dichas mientras habla (texto al ritmo de la voz). */
    val shown: Int = Int.MAX_VALUE,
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
    private val phoneContext: PhoneContextSource? = null,
    speaker: ((SpeechVoice) -> VoiceSpeaker)? = null,
    /** Paso de la guía de bienvenida hecho de verdad (una orden que terminó bien, ver [finish]). */
    private val onStep: (WelcomeStep) -> Unit = {},
    /** Guía de bienvenida: solo para las respuestas fijas (antes de elegir IA). */
    private val welcome: WelcomeProgress? = null,
    /** Lo que funciona sin IA ni internet: comprobación de red, respuestas locales, WhatsApp por voz, Radar guardado. */
    private val offline: com.dremarc.zafiro.voice.offline.OfflineServices? = null,
) {
    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val actions = PhoneActions(app, phone = phone, reminders = reminders, pendingAnswer = phoneContext?.let { it::pendingAnswer }, offline = offline)

    private fun isOnline(): Boolean = offline?.online?.invoke() ?: true
    private val contacts = ContactResolver(app)
    private val gate = ConfirmationGate()

    private val _state = MutableStateFlow(VoiceUiState())
    val state: StateFlow<VoiceUiState> = _state.asStateFlow()

    private var recognizer: SpeechSession? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private val voice = SpeechVoice(app)
    private val extraVoice = speaker?.invoke(voice)
    /** Una parte hablada y el trozo de la respuesta en pantalla que le corresponde. */
    private class Part(val text: String, val span: RevealSpan?)

    /** Frases puestas en la voz del teléfono y aún no terminadas, por id: lo único que se repite si falla. */
    private val queuedParts = LinkedHashMap<String, Part>()
    private val focus = SpeechFocus(app)
    /** La voz del teléfono avisa palabra a palabra (onRangeStart). */
    private var rangesSeen = false
    /** Hasta dónde llega en pantalla lo ya puesto en cola de una respuesta leída mientras llega. */
    private var streamCut = 0
    private var spokenOnline = false
    /** Esta respuesta ya empezó a sonar por partes: nunca se vuelve a decir entera. */
    private var streamSpoke = false
    /** Cola de la voz del teléfono: id de la última frase puesta y de la última terminada. */
    private var utterance = 0
    private var lastQueued = ""
    private var lastDone = ""
    /** La respuesta de la IA aún llega por frases: terminar una no es terminar de hablar. */
    private var moreComing = false
    /** Frases que esperan a que la voz del teléfono arranque. */
    private val waitingParts = ArrayList<Part>()
    /** Lo que falta decir de una respuesta leída mientras llegaba; lo usa finish(). */
    private var streamTail: List<String>? = null
    private var work: Job? = null
    private var awaitingBodyFor: VoiceCommand.SendMessage? = null

    /** Duda entre nombres parecidos: la próxima frase elige uno. */
    private var awaitingName: SlotOutcome.Ask? = null

    private val slotFixer = SlotFixer(
        artists = { TranscriptStore.get(app).artists.value },
        pairs = { TranscriptStore.get(app).corrections.value },
        roles = { RoleStore.get(app).resolve(it) },
        contactNames = { contacts.names() },
        appList = { actions.launcherApps() },
    )
    private var listenAfterSpeech = false
    private var lastRequest = ""
    private var usingExplicitRecognizer = false
    private var forceExplicitRecognizer = false
    private var macroJob: Job? = null
    private val memory = VoiceMemory()
    private var usedNotes = false
    /** La última respuesta de la IA se armó con datos del teléfono o notas: no va a la voz en la nube. */
    private var replyUsedPrivateData = false
    /** El contexto corto de voz guarda un turno que llevaba datos del teléfono. */
    private var privateTurnInMemory = false
    /** Hay una orden ejecutándose o su resultado sonando: abrir otra app no debe cortarlo. */
    private var finishing = false
    private var panelClosed = false
    private var macroAnswer: CompletableDeferred<Boolean>? = null
    /** Escucha si hablas mientras Zafiro habla, para callarse (se activa en Ajustes). */
    private val bargeIn = BargeInDetector(app)
    private val bargeInPrefs = BargeInPrefs(app)
    private val styleStore = VoiceStyleStore(app)

    fun hasAudioPermission(): Boolean =
        ContextCompat.checkSelfPermission(app, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun hasContactsPermission(): Boolean = contacts.hasPermission()

    /** Sistema, teléfono sin conexión o Vosk: basta con uno (ver Ajustes → Reconocimiento de voz). */
    fun isRecognitionAvailable(): Boolean = SpeechEngines.available(app)

    private fun locale(): Locale = Locale.forLanguageTag(languageTag().ifBlank { "es" })

    fun startListening() {
        // Lista de apps lista de antemano (fuera del hilo principal) para que «abre X» no espere.
        actions.prefetchApps(scope)
        typed?.let { text ->
            typed = null
            panelClosed = false
            process(text, typedInput = true)
            return
        }
        panelClosed = false
        warmUp()
        listen()
    }

    /** Arranca la voz del teléfono al abrir el panel, para no esperarla en la primera respuesta. */
    private fun warmUp() {
        VoiceTiming.enabled = voice.timingLogs
        prewarmLocalAi()
        if (tts != null) return
        tts = TextToSpeech(app) { code ->
            ttsReady = code == TextToSpeech.SUCCESS
            if (ttsReady) {
                tts?.setOnUtteranceProgressListener(utteranceListener)
                if (waitingParts.isNotEmpty()) {
                    val parts = waitingParts.toList()
                    waitingParts.clear()
                    enqueue(parts, flush = true)
                }
            } else if (waitingParts.isNotEmpty() || _state.value.status == VoiceStatus.Speaking) {
                waitingParts.clear()
                moreComing = false
                spokenDone()
            }
        }
    }

    /**
     * Si la IA elegida es la del teléfono, arranca su motor al abrir el panel: abrir y soltar un uso lo deja
     * listo, y la primera respuesta no espera el arranque. Sin texto del usuario; si falla, se ignora (ya se dirá al usarla).
     */
    private fun prewarmLocalAi() {
        if (settings.settings.value.engine != FreeProvider.LOCAL.id) return
        val engine = NativeLocal.engine ?: return
        scope.launch(Dispatchers.IO) {
            runCatching { engine.open().close() }
            VoiceTiming.once("local_ready")
        }
    }

    /** Vuelve a escuchar solo si el panel sigue abierto: nunca se abre el micrófono sin él. */
    private fun listenAgain() {
        if (!VoiceSession.canListen(panelClosed)) return settle()
        listen()
    }

    private fun listen() {
        if (!hasAudioPermission()) {
            welcome?.reportFailure(WelcomeStep.SPEAK, com.dremarc.zafiro.domain.welcome.WelcomeTexts.FAIL_MIC)
            return fail(tr("Permiso de micrófono denegado"))
        }
        if (!isRecognitionAvailable()) return fail(tr("Reconocimiento de voz no disponible en este dispositivo"))
        // Si la orden anterior ya terminó, cerrar el panel debe cortar todo.
        if (work?.isActive != true && macroJob?.isActive != true) finishing = false
        stopSpeaking()
        releaseRecognizer()
        _state.update { it.copy(status = VoiceStatus.Listening, transcript = "", amplitude = 0f, error = null) }
        // Motor elegido en Ajustes (sistema, teléfono sin conexión o Vosk), con el del sistema de respaldo.
        val timeouts = ListenTimeouts.choose(confirming = gate.pending != null, dictating = awaitingBodyFor != null)
        val session = SpeechEngines.start(
            app,
            SpeechRequest(
                locale().toLanguageTag(),
                completeSilenceMs = timeouts.completeSilenceMs,
                possiblyCompleteMs = timeouts.possiblyCompleteMs,
                minimumLengthMs = timeouts.minimumLengthMs,
                forceExplicitSystem = forceExplicitRecognizer,
            ),
            listener,
        )
        recognizer = session
        usingExplicitRecognizer = session.explicit
    }

    @Volatile private var typed: String? = null

    /** Hay una orden escrita en espera: el panel solo la ejecuta si existe (no abre el micrófono por error). */
    fun hasQueuedTyped(): Boolean = typed != null

    fun queueTyped(text: String) {
        typed = text
    }

    fun stopListening() {
        releaseRecognizer()
        stopSpeaking()
        work?.cancel()
        macroJob?.cancel()
        finishing = false
        _state.update { it.copy(status = VoiceStatus.Idle, amplitude = 0f) }
    }

    /**
     * El panel desapareció: porque se cerró o porque la orden abrió otra app. Olvida el contexto y
     * nunca deja nada por confirmar; lo que ya se estaba ejecutando termina y se dice.
     */
    fun closeSession() {
        panelClosed = true
        memory.clear()
        privateTurnInMemory = false
        awaitingBodyFor = null
        awaitingName = null
        if (!finishing) {
            gate.cancel()
            stopListening()
            _state.update { it.copy(pending = null) }
            return
        }
        bargeIn.stop()
        releaseRecognizer()
        listenAfterSpeech = false
        macroAnswer?.complete(false)
        _state.update { it.copy(status = VoiceSession.statusOnClose(it.status), pending = null, amplitude = 0f) }
    }

    /** Sin panel no queda nada por escuchar ni confirmar. */
    private fun settle() {
        gate.cancel()
        awaitingBodyFor = null
        awaitingName = null
        listenAfterSpeech = false
        finishing = false
        _state.update { it.copy(status = VoiceStatus.Idle, pending = null, amplitude = 0f) }
    }

    /**
     * Botón Callar, tocar el orbe o tu voz mientras Zafiro habla: deja de hablar y te escucha.
     * Si no está hablando, no hace nada.
     */
    fun interrupt() {
        if (_state.value.status != VoiceStatus.Speaking) return
        // Si la respuesta aún llegaba, se deja de pedir: no debe volver a sonar después.
        if (moreComing) work?.cancel()
        listenAgain()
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
        awaitingName = null
        handle(gate.cancel())
        _state.update { it.copy(pending = null) }
    }

    fun shutdown() {
        bargeIn.stop()
        focus.release()
        releaseRecognizer()
        extraVoice?.shutdown()
        tts?.shutdown()
        tts = null
        ttsReady = false
        scope.cancel()
    }

    private val listener = object : SpeechCallbacks {
        override fun onLevel(rmsdB: Float) {
            val level = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
            _state.update { it.copy(amplitude = level) }
        }

        override fun onPartial(text: String) {
            _state.update { it.copy(transcript = text) }
        }

        override fun onFinal(text: String?) {
            releaseRecognizer()
            if (text == null) _state.update { it.copy(status = VoiceStatus.Idle, amplitude = 0f) } else process(text, typedInput = false)
        }

        override fun onError(code: Int) {
            val error = code
            releaseRecognizer()
            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                    _state.update { it.copy(status = VoiceStatus.Idle, amplitude = 0f, error = tr("No se detectó voz")) }
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                    fail(tr("Sin conexión para el reconocimiento de voz"))
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> fail(tr("Permiso de micrófono denegado"))
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> fail(tr("El reconocedor de voz está ocupado"))
                SpeechRecognizer.ERROR_CLIENT -> {
                    if (!usingExplicitRecognizer && !forceExplicitRecognizer && SpeechRecognizers.real(app) != null) {
                        forceExplicitRecognizer = true
                        main.post { listenAgain() }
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

    private fun releaseRecognizer() {
        recognizer?.release()
        recognizer = null
    }

    private fun fail(message: String) {
        _state.update { it.copy(status = VoiceStatus.Error, error = message, amplitude = 0f) }
    }

    /** Lee el error en voz alta sin volver a escuchar, para no entrar en bucle. */
    private fun explain(message: String) {
        say(message, listenAfter = false, private = false)
        _state.update { it.copy(status = VoiceStatus.Error, error = message) }
    }

    /** La orden en curso se escribió (no se dijo): nunca marca el paso «Háblale a Zafiro». */
    @Volatile private var inputWasTyped = false
    @Volatile private var commandTyped = false

    private fun process(heard: String, typedInput: Boolean) {
        inputWasTyped = typedInput
        VoiceTiming.start()
        _state.update { it.copy(status = VoiceStatus.Thinking, transcript = heard, amplitude = 0f, error = null) }
        work?.cancel()
        if (macroAnswer == null) macroJob?.cancel()
        work = scope.launch {
            try {
                route(heard)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                finish(heard, tr("Algo falló. Inténtalo otra vez."), ok = false, speak = true, private = false)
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
        if (gate.pending == null && awaitingBodyFor == null && awaitingName == null) {
            lastRequest = heard
            commandTyped = inputWasTyped
        }
        if (gate.pending != null) {
            val outcome = gate.answer(heard)
            if (outcome is GateOutcome.Unclear) {
                say(tr("¿Confirmas? Di sí o no."), listenAfter = true)
                return
            }
            handle(outcome, heard)
            return
        }
        awaitingName?.let { ask ->
            awaitingName = null
            if (CommandParser.affirmation(heard) == false) {
                finish(heard, tr("Cancelado."), ok = true, speak = true, private = false)
                return
            }
            when (val picked = NameAnswer.pick(heard, ask.options)) {
                is NameAnswer.Picked -> {
                    dispatch(heard, ask.rebuild(picked.name), fix = false)
                    return
                }
                NameAnswer.Again -> {
                    awaitingName = ask
                    say(tr("¿Cuál: {0}?", ask.options.joinToString(" o ")), listenAfter = true)
                    return
                }
                // No era una respuesta: se trata como una orden nueva.
                NameAnswer.NotAnAnswer -> Unit
            }
        }
        awaitingBodyFor?.let { partial ->
            awaitingBodyFor = null
            if (CommandParser.affirmation(heard) == false) {
                finish(heard, tr("Cancelado."), ok = true, speak = true, private = false)
                return
            }
            propose(heard, partial.copy(text = heard))
            return
        }
        val local = CommandParser.parse(heard) ?: mods.match(heard)
        if (local == null) {
            val fixed = welcome?.let { WelcomeAnswers.answer(heard, it.state.value) }
            if (fixed != null) {
                if (fixed.button?.action == AnswerAction.SHOW_GUIDE) welcome?.restart()
                val text = tr(fixed.text)
                finish(heard, text, ok = true, speak = true, command = VoiceCommand.Reply(text), private = false)
                return
            }
            // Sin internet: clima, dólar y feriado salen de lo último que guardó el Radar, con su hora.
            if (!isOnline()) {
                com.dremarc.zafiro.voice.offline.OfflinePolicy.savedQuestion(heard)?.let { kind ->
                    val text = com.dremarc.zafiro.voice.offline.OfflinePolicy.savedAnswer(kind, offline?.savedBriefing?.invoke(), System.currentTimeMillis())
                    finish(heard, text, ok = true, speak = true, command = VoiceCommand.Reply(text), private = false)
                    return
                }
            }
        }
        val command = when {
            local == null -> askAi(heard)
            AiActionParser.needsPlan(local, heard) && AiActionParser.plannerProblem(settings.settings.value) == null ->
                askAi(heard, fallback = local)
            else -> local
        }
        dispatch(heard, command, fix = true)
    }

    /** Última parada antes de actuar: corrige por sonido el nombre pedido (si toca), pide lo que falte y propone. */
    private suspend fun dispatch(heard: String, parsed: VoiceCommand, fix: Boolean) {
        var command = parsed
        if (command is VoiceCommand.ModMacro) {
            runMacro(heard, command)
            return
        }
        // Sin internet: lo que necesita la red se dice al instante, sin esperar a nadie.
        if (!isOnline() && com.dremarc.zafiro.voice.offline.OfflinePolicy.needsInternet(command)) {
            finish(heard, com.dremarc.zafiro.voice.offline.OfflinePolicy.needsInternetMessage(), ok = false, speak = true, private = false)
            return
        }
        // «Responde a X que …»: solo se prepara; pasa por la confirmación normal y la persona pulsa Enviar.
        if (command is VoiceCommand.WhatsAppVoice && command.command is com.dremarc.zafiro.data.whatsapp.voice.WhatsAppVoiceCommand.ReplyTo) {
            val answer = offline?.whatsApp?.invoke(command.command)
            val plan = answer?.reply
            if (plan != null) {
                dispatch(heard, VoiceCommand.SendMessage(MessageChannel.WHATSAPP, plan.chatTitle, plan.text), fix = false)
            } else {
                finish(heard, answer?.spoken?.takeIf { it.isNotBlank() } ?: tr("No pude leer WhatsApp ahora."), ok = answer != null, speak = true, command = command)
            }
            return
        }
        if (fix) {
            when (val outcome = slotFixer.fix(command)) {
                is SlotOutcome.Ready -> command = outcome.command
                is SlotOutcome.Ask -> {
                    awaitingName = outcome
                    say(outcome.question, listenAfter = true)
                    return
                }
            }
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
        finishing = true
        macroJob = scope.launch {
            try {
                val result = actions.runMacro(macro, gate, prepare = ::resolve, confirm = ::askDuringMacro)
                finish(heard, result.message, result.ok, speak = true, command = macro, result = result)
            } catch (e: CancellationException) {
                gate.cancel()
                throw e
            } catch (e: Exception) {
                gate.cancel()
                finish(heard, tr("Algo falló. Inténtalo otra vez."), ok = false, speak = true, private = false)
            }
        }
    }

    private suspend fun askDuringMacro(command: VoiceCommand): Boolean {
        // Sin panel no hay forma de confirmar: no se hace.
        if (panelClosed) return false
        if (command is VoiceCommand.Call && command.number == null) return false
        if (command is VoiceCommand.SendMessage && command.text.isBlank()) return false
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
                // Si ya habla una respuesta que llegó por partes, sigue en «hablando».
                _state.update { it.copy(pending = null, status = if (moreComing) it.status else VoiceStatus.Thinking) }
                finishing = true
                work = scope.launch {
                    val result = actions.execute(outcome)
                    finish(heard, result.message, result.ok, speak = true, command = outcome.command, result = result)
                }
            }
            is GateOutcome.Cancelled -> {
                _state.update { it.copy(pending = null) }
                finish(heard, tr("Cancelado."), ok = true, speak = true, private = false)
            }
            is GateOutcome.Unclear, is GateOutcome.AskConfirmation, GateOutcome.Nothing -> Unit
        }
    }

    private fun finish(
        heard: String,
        plain: String,
        ok: Boolean,
        speak: Boolean,
        command: VoiceCommand? = null,
        private: Boolean = command?.speaksPrivateText() ?: true,
        result: ActionResult? = null,
    ) {
        WelcomeHooks.stepFor(ok, command, commandTyped)?.let(onStep)
        WelcomeHooks.failureFor(ok, command, commandTyped)?.let { (step, reason) -> welcome?.reportFailure(step, reason) }
        val message = VoicePersona.shape(styleStore.style, plain, ok, executed = command != null && command !is VoiceCommand.Reply && command !is VoiceCommand.ModMacro, question = VoicePersona.isQuestion(command))
        // Historial, memoria de la IA y puente MCP llevan el texto completo. La voz dice solo «Listo» y su detalle,
        // y el panel muestra lo mismo que se dice (say() pone ese texto en pantalla).
        val spokenText = VoicePersona.spoken(styleStore.style, result, ok, message)
        val speakPrivately = VoicePrivacy.speakPrivately(
            commandIsPrivate = private,
            usedPhoneData = replyUsedPrivateData,
            usedLocalNotes = usedNotes,
            privateTurnInContext = false,
        )
        if (command != null && !panelClosed && !usedNotes) {
            memory.remember(heard, command, message)
            if (replyUsedPrivateData) privateTurnInMemory = true
        }
        usedNotes = false
        replyUsedPrivateData = false
        _state.update {
            it.copy(
                reply = message,
                pending = null,
                history = (listOf(HistoryEntry(heard, message, ok)) + it.history).take(MAX_HISTORY),
                status = if (speak) VoiceStatus.Speaking else VoiceStatus.Idle,
            )
        }
        val tail = streamTail
        streamTail = null
        when {
            !speak -> _state.update { it.copy(status = VoiceStatus.Idle) }
            tail != null && moreComing -> streamEnd(tail)
            // La voz falló a mitad: no se repite lo ya dicho; el texto queda en pantalla.
            tail != null -> spokenDone()
            else -> say(spokenText, listenAfter = false, private = speakPrivately)
        }
    }

    private fun confirmationPrompt(command: VoiceCommand): String = when (command) {
        is VoiceCommand.Call -> tr("¿Llamo a {0}?", command.displayName ?: command.target) +
            (command.number?.let { " ($it)" } ?: "")
        is VoiceCommand.SendMessage -> {
            val via = if (command.channel == MessageChannel.SMS) "SMS" else "WhatsApp"
            tr("¿Envío por {0} a {1}: «{2}»?", via, command.displayName ?: command.contact, command.text)
        }
        is VoiceCommand.AppControl -> AppControlPlan.summary(command.app, command.steps, AllowedAppsStore.get(app).level)
        else -> tr("¿Confirmas?")
    }

    private suspend fun askAi(heard: String, fallback: VoiceCommand? = null): VoiceCommand {
        AiActionParser.plannerProblem(settings.settings.value)?.let { return VoiceCommand.Reply(it) }
        val context = memory.history()
        // Si el contexto caducó, ya no lleva turnos con datos del teléfono.
        if (context.isEmpty()) privateTurnInMemory = false
        val previous = context.lastOrNull { it.role == Role.USER }?.text.orEmpty()
        VoiceTiming.once("ai_request")
        val data = phoneContext?.snapshot(heard, previous) ?: PhoneSnapshot.EMPTY
        // Desde ya: si la respuesta se corta y se dice a medias, tampoco va a la voz en la nube.
        replyUsedPrivateData = data.personal || privateTurnInMemory
        val persona = VoicePersona.prompt(styleStore.style, phoneContext?.userName())
        val planner = data.attach(AiActionParser.plannerSettings(settings.settings.value, mods.plannerTools(), persona))
        val stream = if (voice.engine == TtsEngine.SYSTEM) ReplyStream() else null
        streamSpoke = false
        streamCut = 0
        val raw = try {
            withTimeoutOrNull(if (planner.engine == FreeProvider.LOCAL.id) AI_LOCAL_TIMEOUT_MS else AI_TIMEOUT_MS) {
                withContext(Dispatchers.IO) {
                    val out = StringBuilder()
                    assistant.streamReply(planner, context, heard, emptyList()).collect { event ->
                        if (event !is StreamEvent.TextDelta) return@collect
                        VoiceTiming.once("first_token")
                        out.append(event.text)
                        val ready = stream?.feed(event.text).orEmpty()
                        val shown = stream?.shown.orEmpty()
                        if (shown.isNotEmpty()) _state.update { it.copy(reply = shown) }
                        if (ready.isNotEmpty()) {
                            val cut = stream?.taken ?: shown.length
                            withContext(Dispatchers.Main) { streamSay(ready, cut) }
                        }
                    }
                    out.toString()
                }
            } ?: return streamed(stream) ?: fallback ?: VoiceCommand.Reply(tr("Tardó mucho. Repítelo.")).also { VoiceTiming.once("ai_timeout") }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ChatException) {
            return streamed(stream) ?: fallback ?: VoiceCommand.Reply(tr("No pude consultar la IA: {0}", e.error.userMessage))
        } catch (e: Exception) {
            return streamed(stream) ?: fallback ?: VoiceCommand.Reply(tr("No pude consultar la IA. Revisa la conexión y tu clave en Ajustes → IA y claves → Otras IA."))
        }
        VoiceTiming.once("ai_done")
        usedNotes = ResponseMarks.usedLocalData(raw)
        replyUsedPrivateData = VoicePrivacy.speakPrivately(
            commandIsPrivate = false,
            usedPhoneData = data.personal,
            usedLocalNotes = usedNotes,
            privateTurnInContext = privateTurnInMemory,
        )
        val trusted = if (usedNotes) data.copy(personal = true) else data
        val command = AiActionParser.interpret(raw, mods::resolveTool)?.let { trusted.guard(it, heard) }
        if (stream != null && streamSpoke) {
            // Ya se dijo parte de una respuesta: nunca se cambia por una acción a mitad de frase.
            if (command is VoiceCommand.Reply) {
                streamTail = if (moreComing) stream.finish() else emptyList()
                return command
            }
            val reply = streamed(stream)!!
            if (command == null) return reply
            // La IA añadió una acción tras lo ya dicho: se avisa de que no se hizo.
            val note = tr("No hice la acción que proponía la IA; pídemela otra vez.")
            if (moreComing) streamTail = listOf(note)
            return VoiceCommand.Reply(reply.text + " " + note)
        }
        return command ?: fallback ?: VoiceCommand.Unknown(heard)
    }

    /** Respuesta ya dicha en parte y cortada: se termina con lo dicho, sin hacer nada más. */
    private fun streamed(stream: ReplyStream?): VoiceCommand.Reply? {
        if (stream == null || !streamSpoke) return null
        streamTail = emptyList()
        return VoiceCommand.Reply(stream.spokenText.toString())
    }

    /**
     * Dice frases de la respuesta mientras llega; en pantalla terminan en [cut]. La primera corta lo
     * que sonaba antes y empieza con un trozo corto.
     */
    private fun streamSay(sentences: List<String>, cut: Int) {
        val first = !moreComing
        if (first) {
            if (_state.value.status != VoiceStatus.Thinking) return
            VoiceTiming.once("first_sentence")
            extraVoice?.stop()
            listenAfterSpeech = false
            moreComing = true
            streamSpoke = true
            _state.update { it.copy(status = VoiceStatus.Speaking, shown = startShown()) }
            focus.hold()
            armBargeIn(false)
        }
        val language = locale().toLanguageTag()
        val texts = sentences.flatMap { SpeechText.chunks(SpeechText.forSpeech(it, language)) }
        enqueue(parts(if (first) SpeechText.lead(texts) else texts, streamCut, cut), flush = first)
        streamCut = maxOf(streamCut, cut)
    }

    /** Fin de la respuesta leída por partes: lo que falta y, si ya calló, terminar. */
    private fun streamEnd(rest: List<String>) {
        val language = locale().toLanguageTag()
        val texts = rest.flatMap { SpeechText.chunks(SpeechText.forSpeech(it, language)) }
        enqueue(parts(texts, streamCut, _state.value.reply.length), flush = false)
        moreComing = false
        if (waitingParts.isEmpty() && lastDone == lastQueued) spokenDone()
    }

    /** [private]: con mensajes, contactos o notificaciones; por defecto no va a la voz en la nube. */
    private fun say(text: String, listenAfter: Boolean, private: Boolean = true) {
        moreComing = false
        streamTail = null
        waitingParts.clear()
        listenAfterSpeech = listenAfter
        VoiceTiming.once("first_sentence")
        _state.update { it.copy(status = VoiceStatus.Speaking, reply = text, shown = startShown()) }
        focus.hold()
        tts?.stop()
        queuedParts.clear()
        val spoken = SpeechText.forSpeech(text, locale().toLanguageTag())
        // Voz en la nube o «claude»: una sola lectura, el texto aparece entero cuando empieza a sonar.
        val handled = extraVoice?.speak(
            spoken,
            locale().toLanguageTag(),
            private,
            onDone = ::spokenDone,
            onFallback = { sayWithSystem(spoken, text.length) },
            waitMs = FAST_CLOUD_MS,
            onStart = { VoiceTiming.once("tts_start") },
            onRest = { rest ->
                val length = _state.value.reply.length
                enqueue(parts(SpeechText.lead(SpeechText.chunks(rest)), _state.value.shown.coerceAtMost(length), length), flush = true)
            },
            onProgress = { spoken, total -> reveal(SpeechReveal.at(RevealSpan(0, text.length, total), spoken, text)) },
        ) == true
        if (!handled) sayWithSystem(spoken, text.length)
        armBargeIn(listenAfter)
    }

    /** Al empezar a hablar: nada a la vista si el texto va al ritmo de la voz, todo si no. */
    private fun startShown(): Int = if (voice.syncText) 0 else Int.MAX_VALUE

    /** Muestra la respuesta hasta [upTo]; nunca retrocede. */
    private fun reveal(upTo: Int) {
        if (upTo > _state.value.shown) _state.update { it.copy(shown = upTo) }
    }

    /** Une cada parte hablada con su trozo de pantalla entre [from] y [to]. */
    private fun parts(texts: List<String>, from: Int, to: Int): List<Part> =
        texts.zip(SpeechReveal.spans(from, to, texts)) { text, span -> Part(text, span) }

    /**
     * Abre el micrófono mientras habla para notar si le hablas encima. No se usa cuando después de
     * hablar ya va a escuchar (preguntas como "¿Confirmas?"), para no comerse tu "sí".
     */
    private fun armBargeIn(listenAfter: Boolean) {
        val available = bargeInPrefs.enabled && hasAudioPermission() && Headphones.connected(app)
        if (!VoiceSession.canArmBargeIn(listenAfter, panelClosed, available)) {
            bargeIn.stop()
            return
        }
        bargeIn.start(onVoice = ::interrupt)
    }

    /** [shownLength]: largo del texto en pantalla que acompaña a [text]. */
    private fun sayWithSystem(text: String, shownLength: Int) {
        enqueue(parts(SpeechText.lead(SpeechText.chunks(text)), 0, shownLength), flush = true)
    }

    /**
     * Pone [parts] en la voz del teléfono, con una pausa corta entre ellas. [flush] corta lo anterior.
     * Si la voz aún arranca, esperan en [waitingParts].
     */
    private fun enqueue(parts: List<Part>, flush: Boolean, forceOffline: Boolean = false) {
        if (parts.isEmpty()) return
        val engine = tts
        if (engine == null || !ttsReady) {
            if (flush) waitingParts.clear()
            waitingParts += parts
            if (engine == null) warmUp()
            return
        }
        if (flush) {
            engine.stop()
            queuedParts.clear()
            spokenOnline = voice.apply(engine, locale().toLanguageTag(), forceOffline) ?: run {
                moreComing = false
                return spokenDone()
            }
        }
        var ok = true
        parts.forEachIndexed { index, part ->
            if (!flush || index > 0) engine.playSilentUtterance(SpeechText.PAUSE_MS, TextToSpeech.QUEUE_ADD, "zafiro-gap")
            val id = "zafiro-voice-${++utterance}"
            val mode = if (flush && index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            if (engine.speak(part.text, mode, null, id) == TextToSpeech.SUCCESS) {
                lastQueued = id
                queuedParts[id] = part
            } else {
                ok = false
            }
        }
        if (!ok) {
            engine.stop()
            queuedParts.clear()
            moreComing = false
            spokenDone()
        }
    }

    /** Si falla una voz en línea (sin conexión), se repite una vez con una del teléfono. */
    private fun spokenFailed() {
        // Solo lo que aún no sonó: las frases ya dichas no se repiten.
        val rest = queuedParts.values.toList()
        if (spokenOnline && rest.isNotEmpty() && _state.value.status == VoiceStatus.Speaking) {
            enqueue(rest, flush = true, forceOffline = true)
        } else {
            // Corta la cola: si no, seguiría sonando con el estado en reposo y «Callar» no la pararía.
            tts?.stop()
            queuedParts.clear()
            moreComing = false
            spokenDone()
        }
    }

    private fun stopSpeaking() {
        bargeIn.stop()
        focus.release()
        extraVoice?.stop()
        tts?.stop()
        queuedParts.clear()
        waitingParts.clear()
        moreComing = false
        streamTail = null
        listenAfterSpeech = false
    }

    private val utteranceListener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) {
            main.post {
                val span = queuedParts[utteranceId ?: return@post]?.span ?: return@post
                VoiceTiming.once("tts_start")
                // Sin avisos por palabra, la frase entera aparece al empezar a sonar.
                reveal(if (rangesSeen) span.start else span.end)
            }
        }
        override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
            main.post {
                rangesSeen = true
                val span = queuedParts[utteranceId ?: return@post]?.span ?: return@post
                reveal(SpeechReveal.at(span, end, _state.value.reply))
            }
        }
        override fun onDone(utteranceId: String?) {
            main.post {
                if (utteranceId == null) return@post
                queuedParts[utteranceId]?.span?.let { reveal(it.end) }
                // Quita de la cola esta frase y las anteriores, que ya sonaron.
                if (utteranceId in queuedParts) {
                    val ids = queuedParts.keys.iterator()
                    while (ids.hasNext()) if (ids.next().also { ids.remove() } == utteranceId) break
                }
                if (utteranceId != lastQueued) return@post
                lastDone = utteranceId
                if (!moreComing) spokenDone()
            }
        }
        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String?) {
            // Solo cuenta un fallo de la cola actual; los de frases ya cortadas se ignoran.
            main.post { if (utteranceId != null && utteranceId in queuedParts) spokenFailed() }
        }
    }

    private fun spokenDone() {
        bargeIn.stop()
        focus.release()
        if (_state.value.status != VoiceStatus.Speaking) return
        if (listenAfterSpeech) {
            listenAfterSpeech = false
            listenAgain()
        } else {
            finishing = false
            _state.update { it.copy(status = VoiceStatus.Idle) }
        }
    }

    private companion object {
        /** Plazo de la IA en línea por voz: nadie espera más de ~20 s a que conteste. */
        const val AI_TIMEOUT_MS = 20_000L

        /** Con la IA del teléfono elegida: caben el arranque del motor (90 s) y el primer texto; igual que el plazo del router. */
        const val AI_LOCAL_TIMEOUT_MS = 90_000L
        const val MAX_HISTORY = 30
        /** Con voz en la nube: si el audio no llega en 1,5 s, habla la del teléfono. */
        const val FAST_CLOUD_MS = AudioTuning.Speech.FAST_CLOUD_MS
    }
}
