package com.dremarc.zafiro.data.voice

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.dremarc.zafiro.data.net.OnlineState
import com.dremarc.zafiro.wake.WakeWord
import java.io.IOException
import java.util.concurrent.Executors

/**
 * Lo que oye un reconocedor, sea el del sistema, el del teléfono sin conexión o Vosk.
 * Los errores usan los códigos de [SpeechRecognizer] para que el resto de la app no cambie.
 * Todo llega en el hilo principal.
 */
interface SpeechCallbacks {
    /** Volumen en dB como onRmsChanged de Android (Vosk no lo da). */
    fun onLevel(rmsdB: Float) {}
    fun onPartial(text: String) {}
    fun onFinal(text: String?)
    fun onError(code: Int)
}

/** Una escucha en marcha. */
interface SpeechSession {
    val engine: SpeechEngine

    /** Se pidió un reconocedor del sistema explícito (para el arreglo del asistente predeterminado). */
    val explicit: Boolean

    /** Termina de escuchar y entrega lo oído. */
    fun stop()

    /** Corta y suelta el micrófono sin entregar nada. */
    fun release()
}

data class SpeechRequest(
    val languageTag: String,
    /** Silencio que cierra la frase; null = el del motor. */
    val completeSilenceMs: Long? = null,
    /** Silencio tras el que la frase quizá terminó, y duración mínima: evitan cortes tempranos. */
    val possiblyCompleteMs: Long? = null,
    val minimumLengthMs: Long? = null,
    /** Tras un ERROR_CLIENT del predeterminado, pedir uno real (ver [SpeechRecognizers]). */
    val forceExplicitSystem: Boolean = false,
    /** Palabras hacia las que inclinar el reconocedor de Android 13+ ([SpeechVocabulary]). */
    val biasing: List<String> = emptyList(),
)

/** Punto único para escuchar: elige el motor según Ajustes y cae al del sistema si el elegido falla. */
object SpeechEngines {

    fun onDeviceAvailable(context: Context): Boolean =
        Build.VERSION.SDK_INT >= SpeechEnginePlan.ON_DEVICE_MIN_SDK &&
            runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)

    /** Hay al menos un motor con el que escuchar. */
    fun available(context: Context): Boolean =
        SpeechRecognizer.isRecognitionAvailable(context) || onDeviceAvailable(context) || VoskFiles.ready(context)

    fun plan(context: Context, request: SpeechRequest): List<SpeechEngine> {
        val choice = SpeechChoiceStore(context).choice
        val vosk = VoskFiles.ready(context) && SpeechEnginePlan.voskSpeaks(request.languageTag)
        val online = OnlineState.get(context).isOnline()
        val order = SpeechEnginePlan.order(choice, Build.VERSION.SDK_INT, onDeviceAvailable(context), vosk, online)
        // Sin servicio del sistema no tiene sentido dejarlo de respaldo.
        return if (SpeechRecognizer.isRecognitionAvailable(context) || order.size == 1) order else order - SpeechEngine.SYSTEM
    }

    /** Empieza a escuchar. Debe llamarse desde el hilo principal. */
    fun start(context: Context, request: SpeechRequest, callbacks: SpeechCallbacks): SpeechSession {
        val withWords = if (Build.VERSION.SDK_INT >= BIASING_MIN_SDK) request.copy(biasing = SpeechVocabulary.current(context)) else request
        return FallbackSession(context.applicationContext, withWords, plan(context, withWords), callbacks).also { it.begin() }
    }

    /** Primer Android con EXTRA_BIASING_STRINGS. */
    const val BIASING_MIN_SDK = 33
}

/**
 * Prueba los motores en orden: si uno sin conexión falla antes de oír nada, pasa al siguiente.
 * Mientras dura, la escucha de «Zafiro» suelta el micrófono (panel, dictado del chat y mensajes).
 */
private class FallbackSession(
    private val context: Context,
    private val request: SpeechRequest,
    initialOrder: List<SpeechEngine>,
    private val callbacks: SpeechCallbacks,
) : SpeechSession {
    private var order = initialOrder
    private var index = 0
    private var current: SpeechSession? = null
    private var heard = false
    private var closed = false
    private val main = Handler(Looper.getMainLooper())

    /** Por si un reconocedor nunca responde: «Zafiro» no se queda sin escuchar para siempre. */
    private val giveBackMic = Runnable { WakeWord.resume(this) }

    override val engine: SpeechEngine get() = current?.engine ?: order.getOrElse(index) { SpeechEngine.SYSTEM }
    override val explicit: Boolean get() = current?.explicit ?: false

    fun begin() {
        WakeWord.pause(this)
        main.postDelayed(giveBackMic, MAX_PAUSE_MS)
        startAt(0)
    }

    private fun ended() {
        main.removeCallbacks(giveBackMic)
        WakeWord.resume(this)
    }

    private fun startAt(i: Int) {
        index = i
        val engine = order.getOrElse(i) { SpeechEngine.SYSTEM }
        val last = i >= order.lastIndex
        val relay = object : SpeechCallbacks {
            override fun onLevel(rmsdB: Float) = callbacks.onLevel(rmsdB)
            override fun onPartial(text: String) {
                heard = true
                callbacks.onPartial(text)
            }
            override fun onFinal(text: String?) {
                if (closed) return
                ended()
                // Correcciones aprendidas y limpieza antes de que lo lea nadie (orden o dictado).
                callbacks.onFinal(text?.let { TranscriptStore.get(context).command(it) }?.takeIf { it.isNotBlank() } ?: text)
            }
            override fun onError(code: Int) {
                if (closed) return
                // Del sistema sin red y sin haber oído nada: prueba los de sin conexión aunque no estén en el orden.
                val rescue = if (last) {
                    SpeechEnginePlan.rescueAfterNetworkError(
                        order, engine, code, heard, Build.VERSION.SDK_INT,
                        SpeechEngines.onDeviceAvailable(context),
                        VoskFiles.ready(context) && SpeechEnginePlan.voskSpeaks(request.languageTag),
                    )
                } else {
                    emptyList()
                }
                if (rescue.isNotEmpty()) {
                    current?.release()
                    order = order + rescue
                    startAt(i + 1)
                } else if (!last && SpeechEnginePlan.shouldFallBack(code, heard)) {
                    current?.release()
                    startAt(i + 1)
                } else {
                    ended()
                    callbacks.onError(code)
                }
            }
        }
        current = try {
            when (engine) {
                SpeechEngine.VOSK -> VoskSession(context, relay).begin()
                SpeechEngine.PHONE_OFFLINE -> AndroidSession(context, request, relay, onDevice = true).begin()
                SpeechEngine.SYSTEM -> AndroidSession(context, request, relay, onDevice = false).begin()
            }
        } catch (e: Exception) {
            if (!last) return startAt(i + 1)
            ended()
            null.also { callbacks.onError(SpeechEnginePlan.ERROR_CLIENT) }
        }
    }

    override fun stop() {
        current?.stop()
    }

    override fun release() {
        closed = true
        current?.release()
        current = null
        ended()
    }

    private companion object {
        const val MAX_PAUSE_MS = 3 * 60_000L
    }
}

/** Reconocedor de Android: el del sistema o, con [onDevice], el del teléfono sin internet. */
private class AndroidSession(
    private val context: Context,
    private val request: SpeechRequest,
    private val callbacks: SpeechCallbacks,
    private val onDevice: Boolean,
) : SpeechSession {
    override val engine = if (onDevice) SpeechEngine.PHONE_OFFLINE else SpeechEngine.SYSTEM
    override var explicit = false
        private set
    private var recognizer: SpeechRecognizer? = null

    fun begin(): AndroidSession {
        val created = if (onDevice && Build.VERSION.SDK_INT >= SpeechEnginePlan.ON_DEVICE_MIN_SDK) {
            SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        } else {
            SpeechRecognizers.create(context, request.forceExplicitSystem).also { explicit = it.second }.first
        }
        created.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
            override fun onRmsChanged(rmsdB: Float) = callbacks.onLevel(rmsdB)
            override fun onPartialResults(partialResults: Bundle?) {
                partialResults.first()?.let(callbacks::onPartial)
            }
            override fun onResults(results: Bundle?) {
                release()
                callbacks.onFinal(results.best(context))
            }
            override fun onError(error: Int) {
                release()
                callbacks.onError(error)
            }
        })
        recognizer = created
        if (onDevice && Build.VERSION.SDK_INT >= SpeechEnginePlan.MODEL_DOWNLOAD_MIN_SDK) {
            listenWithInstalledTag(created)
        } else {
            created.startListening(intent(request, onDevice))
        }
        return this
    }

    /**
     * Pide al teléfono el español que tiene instalado (es-ES, es-US…) en vez de una etiqueta fija.
     * Si no se puede consultar, se usa la etiqueta de siempre.
     */
    @Suppress("NewApi")
    private fun listenWithInstalledTag(target: SpeechRecognizer) {
        val main = Handler(Looper.getMainLooper())
        val start = { tag: String ->
            main.post { if (recognizer === target) target.startListening(intent(request.copy(languageTag = tag), true)) }
            Unit
        }
        val asked = runCatching {
            target.checkRecognitionSupport(
                intent(request, offline = true),
                java.util.concurrent.Executor { it.run() },
                object : android.speech.RecognitionSupportCallback {
                    override fun onSupportResult(support: android.speech.RecognitionSupport) {
                        start(SpeechEnginePlan.installedTag(support.installedOnDeviceLanguages, request.languageTag) ?: request.languageTag)
                    }

                    override fun onError(error: Int) = start(request.languageTag)
                },
            )
        }
        if (asked.isFailure) start(request.languageTag)
    }

    override fun stop() {
        recognizer?.stopListening()
    }

    override fun release() {
        recognizer?.destroy()
        recognizer = null
    }

    /**
     * Con varias alternativas del reconocedor (hasta 5; muchos motores solo dan una), en una orden de
     * música se prefiere la que suena a un artista favorito. Si no, la primera. Nunca se registran.
     */
    private fun Bundle?.best(context: Context): String? {
        val all = this?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty().filter { it.isNotBlank() }
        val favourites = if (all.size > 1) TranscriptStore.get(context).artists.value else emptyList()
        return ArtistPreference.pick(all, favourites)
    }

    private fun Bundle?.first(): String? =
        this?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.takeIf { it.isNotBlank() }
}

internal fun intent(request: SpeechRequest, offline: Boolean): Intent =
    Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, request.languageTag)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
        if (offline) putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        request.completeSilenceMs?.let { putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, it) }
        request.possiblyCompleteMs?.let { putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, it) }
        request.minimumLengthMs?.let { putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, it) }
        if (request.biasing.isNotEmpty() && Build.VERSION.SDK_INT >= SpeechEngines.BIASING_MIN_SDK) {
            putStringArrayListExtra(RecognizerIntent.EXTRA_BIASING_STRINGS, ArrayList(request.biasing))
        }
    }

/**
 * Vosk dentro de la app. Cargar el modelo tarda unos segundos la primera vez; luego queda en
 * memoria un rato ([VoskRuntime]). Entrega el texto en cuanto detecta el final de la frase.
 * No usa el SpeechService de Vosk: al soltarlo con su hilo leyendo, o con el micrófono ocupado, ese
 * hilo lanza una excepción que cierra la app. Aquí un solo hilo abre, usa y cierra todo.
 */
private class VoskSession(
    private val context: Context,
    private val callbacks: SpeechCallbacks,
) : SpeechSession {
    override val engine = SpeechEngine.VOSK
    override val explicit = false
    private val main = Handler(Looper.getMainLooper())
    private var done = false
    private var lastPartial: String? = null
    private var effects: MicEffects? = null
    @Volatile private var released = false
    @Volatile private var stopping = false

    fun begin(): VoskSession {
        Thread(::run, "zafiro-vosk").start()
        return this
    }

    private fun run() {
        var held = false
        var model: org.vosk.Model? = null
        var recognizer: org.vosk.Recognizer? = null
        var record: AudioRecord? = null
        try {
            model = VoskRuntime.hold(context).also { held = true }
            if (released) return
            recognizer = synchronized(VoskRuntime) { org.vosk.Recognizer(model, SAMPLE_RATE.toFloat()) }
            record = openMic() ?: throw IOException("mic")
            listen(model, recognizer, record)
        } catch (e: Throwable) {
            main.post { deliverError(SpeechEnginePlan.ERROR_CLIENT) }
        } finally {
            effects?.release()
            effects = null
            record?.let { runCatching { it.stop() }; it.release() }
            synchronized(VoskRuntime) { if (VoskRuntime.isCurrent(model)) runCatching { recognizer?.close() } }
            if (held) VoskRuntime.release()
        }
    }

    /**
     * Solo pasa a Vosk la voz cercana ([NearFieldGate]), con lo justo de antes para no perder la
     * primera sílaba. Las pausas cortas no cortan: termina tras el silencio de la puerta.
     */
    private fun listen(model: org.vosk.Model, recognizer: org.vosk.Recognizer, record: AudioRecord) {
        val buffer = ShortArray(FRAME_SAMPLES)
        val gate = ListenPrefs(context).gate()
        val preroll = Array(PREROLL_FRAMES) { ShortArray(FRAME_SAMPLES) }
        val prerollCount = IntArray(PREROLL_FRAMES)
        var prerollNext = 0
        val heard = StringBuilder()
        var waiting = SAMPLE_RATE * NO_SPEECH_TIMEOUT_S
        var budget = SAMPLE_RATE * MAX_SPEECH_S
        while (!released && !stopping) {
            val read = record.read(buffer, 0, buffer.size)
            if (read < 0) throw IOException("read $read")
            if (read == 0) continue
            val event = gate.offer(BargeInGate.levelDb(buffer, read), read * 1000 / SAMPLE_RATE)
            if (event == NearFieldGate.Event.NONE && !gate.speaking) {
                waiting -= read
                if (waiting <= 0) break
                buffer.copyInto(preroll[prerollNext], 0, 0, read)
                prerollCount[prerollNext] = read
                prerollNext = (prerollNext + 1) % PREROLL_FRAMES
                continue
            }
            synchronized(VoskRuntime) {
                if (!VoskRuntime.isCurrent(model)) throw IOException("model")
                if (event == NearFieldGate.Event.START) {
                    for (k in 0 until PREROLL_FRAMES) {
                        val i = (prerollNext + k) % PREROLL_FRAMES
                        if (prerollCount[i] > 0) feed(recognizer, preroll[i], prerollCount[i], heard)
                        prerollCount[i] = 0
                    }
                }
                feed(recognizer, buffer, read, heard)
            }
            budget -= read
            if (event == NearFieldGate.Event.END || budget <= 0) break
        }
        if (released) return
        val text = synchronized(VoskRuntime) {
            if (VoskRuntime.isCurrent(model)) VoskText.final(recognizer.finalResult) else null
        }
        text?.let { heard.append(' ').append(it) }
        val whole = heard.toString().trim().ifEmpty { null }
        val asked = stopping
        main.post {
            val said = whole ?: lastPartial
            if (said == null && !asked) deliverError(SpeechEnginePlan.ERROR_SPEECH_TIMEOUT) else deliverFinal(said)
        }
    }

    /** Un trozo a Vosk: sus frases ya cerradas se juntan y lo parcial se muestra detrás. */
    private fun feed(recognizer: org.vosk.Recognizer, data: ShortArray, count: Int, heard: StringBuilder) {
        if (recognizer.acceptWaveForm(data, count)) {
            VoskText.final(recognizer.result)?.let { heard.append(' ').append(it) }
        } else {
            VoskText.partial(recognizer.partialResult)?.let { text ->
                val shown = (heard.toString() + " " + text).trim()
                main.post { partial(shown) }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun openMic(): AudioRecord? {
        val minBuffer = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minBuffer <= 0) return null
        val record = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            maxOf(minBuffer, FRAME_SAMPLES * 2 * 8),
        )
        if (record.state == AudioRecord.STATE_INITIALIZED) effects = MicEffects.attach(record.audioSessionId, echoCancel = false)
        val ready = record.state == AudioRecord.STATE_INITIALIZED && runCatching { record.startRecording() }.isSuccess &&
            record.recordingState == AudioRecord.RECORDSTATE_RECORDING
        if (!ready) {
            effects?.release()
            effects = null
            record.release()
        }
        return record.takeIf { ready }
    }

    private fun partial(text: String) {
        if (done || released || text == lastPartial) return
        lastPartial = text
        // Vosk no da el volumen: un pulso al cambiar el texto anima la esfera.
        callbacks.onLevel(8f)
        callbacks.onPartial(text)
    }

    private fun deliverFinal(text: String?) {
        if (done || released) return
        done = true
        released = true
        if (text.isNullOrBlank()) callbacks.onError(SpeechEnginePlan.ERROR_NO_MATCH) else callbacks.onFinal(text)
    }

    private fun deliverError(code: Int) {
        if (done || released) return
        done = true
        released = true
        callbacks.onError(code)
    }

    /** Entrega lo oído hasta ahora; el hilo termina solo en menos de una décima de segundo. */
    override fun stop() {
        stopping = true
    }

    override fun release() {
        released = true
    }

    private companion object {
        const val SAMPLE_RATE = 16_000
        const val FRAME_SAMPLES = SAMPLE_RATE / 10
        const val NO_SPEECH_TIMEOUT_S = AudioTuning.Listen.NO_SPEECH_TIMEOUT_S
        const val MAX_SPEECH_S = AudioTuning.Listen.MAX_SPEECH_S
        const val PREROLL_FRAMES = AudioTuning.Listen.PREROLL_FRAMES
    }
}

/** Paquete de idioma del reconocedor del teléfono (Android 13+). */
object OnDeviceLanguage {
    private val CHECKER = Executors.newSingleThreadExecutor()

    enum class Status { INSTALLED, DOWNLOADING, DOWNLOADABLE, UNSUPPORTED, UNKNOWN }

    /** Consulta si el idioma está bajado. Llama a [onResult] en el hilo principal. */
    fun check(context: Context, languageTag: String, onResult: (Status) -> Unit) {
        val main = Handler(Looper.getMainLooper())
        if (Build.VERSION.SDK_INT < SpeechEnginePlan.MODEL_DOWNLOAD_MIN_SDK || !SpeechEngines.onDeviceAvailable(context)) {
            onResult(if (SpeechEngines.onDeviceAvailable(context)) Status.UNKNOWN else Status.UNSUPPORTED)
            return
        }
        val recognizer = runCatching { SpeechRecognizer.createOnDeviceSpeechRecognizer(context) }.getOrNull()
            ?: return onResult(Status.UNSUPPORTED)
        val finish = { status: Status -> main.post { recognizer.destroy(); onResult(status) } }
        runCatching {
            recognizer.checkRecognitionSupport(
                intent(SpeechRequest(languageTag), offline = true),
                CHECKER,
                object : android.speech.RecognitionSupportCallback {
                    override fun onSupportResult(support: android.speech.RecognitionSupport) {
                        finish(
                            when {
                                SpeechEnginePlan.languageMatches(support.installedOnDeviceLanguages, languageTag) -> Status.INSTALLED
                                SpeechEnginePlan.languageMatches(support.pendingOnDeviceLanguages, languageTag) -> Status.DOWNLOADING
                                SpeechEnginePlan.languageMatches(support.supportedOnDeviceLanguages, languageTag) -> Status.DOWNLOADABLE
                                else -> Status.UNSUPPORTED
                            },
                        )
                    }

                    override fun onError(error: Int) {
                        finish(Status.UNKNOWN)
                    }
                },
            )
        }.onFailure { finish(Status.UNKNOWN) }
    }

    /** Pide al sistema bajar el paquete de idioma; el teléfono lo hace por su cuenta. */
    fun download(context: Context, languageTag: String): Boolean {
        if (Build.VERSION.SDK_INT < SpeechEnginePlan.MODEL_DOWNLOAD_MIN_SDK) return false
        val recognizer = runCatching { SpeechRecognizer.createOnDeviceSpeechRecognizer(context) }.getOrNull() ?: return false
        return runCatching { recognizer.triggerModelDownload(intent(SpeechRequest(languageTag), offline = true)) }
            .also { recognizer.destroy() }
            .isSuccess
    }
}
