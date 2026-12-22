package com.dremarc.zafiro.data.voice

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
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
    /** Tras un ERROR_CLIENT del predeterminado, pedir uno real (ver [SpeechRecognizers]). */
    val forceExplicitSystem: Boolean = false,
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
        val order = SpeechEnginePlan.order(choice, Build.VERSION.SDK_INT, onDeviceAvailable(context), vosk)
        // Sin servicio del sistema no tiene sentido dejarlo de respaldo.
        return if (SpeechRecognizer.isRecognitionAvailable(context) || order.size == 1) order else order - SpeechEngine.SYSTEM
    }

    /** Empieza a escuchar. Debe llamarse desde el hilo principal. */
    fun start(context: Context, request: SpeechRequest, callbacks: SpeechCallbacks): SpeechSession =
        FallbackSession(context.applicationContext, request, plan(context, request), callbacks).also { it.begin() }
}

/** Prueba los motores en orden: si uno sin conexión falla antes de oír nada, pasa al siguiente. */
private class FallbackSession(
    private val context: Context,
    private val request: SpeechRequest,
    private val order: List<SpeechEngine>,
    private val callbacks: SpeechCallbacks,
) : SpeechSession {
    private var index = 0
    private var current: SpeechSession? = null
    private var heard = false
    private var closed = false

    override val engine: SpeechEngine get() = current?.engine ?: order.getOrElse(index) { SpeechEngine.SYSTEM }
    override val explicit: Boolean get() = current?.explicit ?: false

    fun begin() = startAt(0)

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
                if (!closed) callbacks.onFinal(text)
            }
            override fun onError(code: Int) {
                if (closed) return
                if (!last && SpeechEnginePlan.shouldFallBack(code, heard)) {
                    current?.release()
                    startAt(i + 1)
                } else {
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
                callbacks.onFinal(results.first())
            }
            override fun onError(error: Int) {
                release()
                callbacks.onError(error)
            }
        })
        recognizer = created
        created.startListening(intent(request, onDevice))
        return this
    }

    override fun stop() {
        recognizer?.stopListening()
    }

    override fun release() {
        recognizer?.destroy()
        recognizer = null
    }

    private fun Bundle?.first(): String? =
        this?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.takeIf { it.isNotBlank() }
}

internal fun intent(request: SpeechRequest, offline: Boolean): Intent =
    Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, request.languageTag)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        if (offline) putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        request.completeSilenceMs?.let { putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, it) }
    }

/**
 * Vosk dentro de la app. Cargar el modelo tarda unos segundos la primera vez; luego queda en
 * memoria un rato ([VoskRuntime]). Entrega el texto en cuanto detecta el final de la frase.
 */
private class VoskSession(
    private val context: Context,
    private val callbacks: SpeechCallbacks,
) : SpeechSession {
    override val engine = SpeechEngine.VOSK
    override val explicit = false
    private val main = Handler(Looper.getMainLooper())
    private var service: org.vosk.android.SpeechService? = null
    private var recognizer: org.vosk.Recognizer? = null
    private var done = false
    private var released = false
    private var lastPartial: String? = null

    fun begin(): VoskSession {
        LOADER.execute {
            val result = runCatching {
                val model = VoskRuntime.model(context)
                val rec = org.vosk.Recognizer(model, SAMPLE_RATE)
                rec to org.vosk.android.SpeechService(rec, SAMPLE_RATE)
            }
            main.post {
                val (rec, svc) = result.getOrNull() ?: return@post deliverError(SpeechEnginePlan.ERROR_CLIENT)
                if (released) {
                    svc.shutdown()
                    rec.close()
                    VoskRuntime.idle()
                    return@post
                }
                recognizer = rec
                service = svc
                if (!svc.startListening(listener, NO_SPEECH_TIMEOUT_MS)) deliverError(SpeechEnginePlan.ERROR_CLIENT)
            }
        }
        return this
    }

    private val listener = object : org.vosk.android.RecognitionListener {
        override fun onPartialResult(hypothesis: String?) {
            val text = VoskText.partial(hypothesis) ?: return
            if (text == lastPartial) return
            lastPartial = text
            // Vosk no da el volumen: un pulso al cambiar el texto anima la esfera.
            callbacks.onLevel(8f)
            callbacks.onPartial(text)
        }

        override fun onResult(hypothesis: String?) {
            val text = VoskText.final(hypothesis) ?: return
            deliverFinal(text)
        }

        override fun onFinalResult(hypothesis: String?) {
            deliverFinal(VoskText.final(hypothesis) ?: lastPartial)
        }

        override fun onError(exception: Exception?) = deliverError(SpeechEnginePlan.ERROR_CLIENT)

        override fun onTimeout() {
            if (lastPartial != null) deliverFinal(lastPartial) else deliverError(SpeechEnginePlan.ERROR_SPEECH_TIMEOUT)
        }
    }

    private fun deliverFinal(text: String?) {
        if (done || released) return
        done = true
        release()
        if (text.isNullOrBlank()) callbacks.onError(SpeechEnginePlan.ERROR_NO_MATCH) else callbacks.onFinal(text)
    }

    private fun deliverError(code: Int) {
        if (done || released) return
        done = true
        release()
        callbacks.onError(code)
    }

    override fun stop() {
        // stop() de Vosk entrega lo oído por onFinalResult.
        val svc = service
        if (svc == null) deliverFinal(lastPartial) else svc.stop()
    }

    override fun release() {
        released = true
        service?.shutdown()
        service = null
        runCatching { recognizer?.close() }
        recognizer = null
        VoskRuntime.idle()
    }

    private companion object {
        const val SAMPLE_RATE = 16_000f
        const val NO_SPEECH_TIMEOUT_MS = 10_000
        val LOADER = Executors.newSingleThreadExecutor()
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
