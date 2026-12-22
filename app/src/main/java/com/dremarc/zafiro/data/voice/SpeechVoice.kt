package com.dremarc.zafiro.data.voice

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import java.util.Locale

/** Voz y velocidad elegidas, compartidas por todo lo que lee en voz alta. */
class SpeechVoice(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("voice_output", Context.MODE_PRIVATE)

    var offlineOnly: Boolean
        get() = prefs.getBoolean(KEY_OFFLINE, false)
        set(value) = prefs.edit().putBoolean(KEY_OFFLINE, value).apply()

    var rate: Float
        get() = VoiceSelection.clampRate(prefs.getFloat(KEY_RATE, VoiceSelection.DEFAULT_RATE))
        set(value) = prefs.edit().putFloat(KEY_RATE, VoiceSelection.clampRate(value)).apply()

    /** Tono de la voz del teléfono y de la voz local (1 = normal). */
    var pitch: Float
        get() = VoiceSelection.clampPitch(prefs.getFloat(KEY_PITCH, VoiceSelection.DEFAULT_PITCH))
        set(value) = prefs.edit().putFloat(KEY_PITCH, VoiceSelection.clampPitch(value)).apply()

    var engine: TtsEngine
        get() = TtsEngine.values().firstOrNull { it.name == prefs.getString(KEY_ENGINE, null) } ?: TtsEngine.SYSTEM
        set(value) = prefs.edit().putString(KEY_ENGINE, value.name).apply()

    /** Permite enviar a la voz en la nube mensajes, notificaciones y confirmaciones. */
    var cloudPrivate: Boolean
        get() = prefs.getBoolean(KEY_CLOUD_PRIVATE, false)
        set(value) = prefs.edit().putBoolean(KEY_CLOUD_PRIVATE, value).apply()

    /** Mostrar la respuesta al ritmo de la voz en el panel. */
    var syncText: Boolean
        get() = prefs.getBoolean(KEY_SYNC_TEXT, true)
        set(value) = prefs.edit().putBoolean(KEY_SYNC_TEXT, value).apply()

    /** Registro de tiempos en logcat ([VoiceTiming]); encendido solo en debug salvo que se active. */
    var timingLogs: Boolean
        get() = prefs.getBoolean(KEY_TIMING, com.dremarc.zafiro.BuildConfig.DEBUG)
        set(value) = prefs.edit().putBoolean(KEY_TIMING, value).apply()

    fun cloudVoice(engine: TtsEngine): String {
        val voices = CloudTts.provider(engine)?.voices ?: return ""
        return prefs.getString(KEY_CLOUD_VOICE + engine.name, null)?.takeIf { it in voices } ?: voices.first()
    }

    fun setCloudVoice(engine: TtsEngine, voice: String) =
        prefs.edit().putString(KEY_CLOUD_VOICE + engine.name, voice).apply()

    /** Nombre de la voz elegida para el idioma; vacío = automática. */
    fun voiceName(language: String): String = prefs.getString(KEY_VOICE + language, null).orEmpty()

    fun setVoiceName(language: String, name: String) = prefs.edit().putString(KEY_VOICE + language, name).apply()

    /** Voces del motor que se pueden ofrecer en Ajustes. */
    fun choices(tts: TextToSpeech, language: String): List<VoiceOption> = VoiceSelection.rank(
        installed(tts).map(::option),
        language,
        Locale.getDefault().country,
        offlineOnly,
        networkAvailable = true,
    )

    /**
     * Pone en [tts] el idioma, la voz y la velocidad. Ante cualquier fallo queda la voz del motor.
     * Devuelve si la voz necesita red, o null si exige red y solo se permite leer sin conexión.
     */
    fun apply(tts: TextToSpeech, languageTag: String, forceOffline: Boolean = false): Boolean? {
        val locale = Locale.forLanguageTag(languageTag.ifBlank { "es" })
        val offline = offlineOnly || forceOffline
        runCatching { tts.language = locale }
        runCatching { tts.setAudioAttributes(SpeechFocus.ATTRIBUTES) }
        runCatching { tts.setSpeechRate(rate) }
        runCatching { tts.setPitch(pitch) }
        runCatching {
            val voices = installed(tts)
            val picked = VoiceSelection.pick(
                voices.map(::option),
                locale.language,
                Locale.getDefault().country,
                voiceName(locale.language),
                offline,
                networkAvailable(),
            )
            voices.firstOrNull { it.name == picked?.name }?.let {
                if (tts.setVoice(it) != TextToSpeech.SUCCESS) tts.language = locale
            }
        }
        val online = runCatching { tts.voice?.isNetworkConnectionRequired == true }.getOrDefault(false)
        return if (offline && online) null else online
    }

    private fun installed(tts: TextToSpeech): List<Voice> =
        runCatching { tts.voices?.filterNotNull() }.getOrNull().orEmpty()

    private fun option(voice: Voice) = VoiceOption(
        name = voice.name,
        locale = voice.locale,
        quality = voice.quality,
        latency = voice.latency,
        online = voice.isNetworkConnectionRequired,
        installed = voice.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) != true,
    )

    internal fun networkAvailable(): Boolean = runCatching {
        val manager = app.getSystemService(ConnectivityManager::class.java)
        manager.getNetworkCapabilities(manager.activeNetwork)
            ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }.getOrDefault(false)

    private companion object {
        const val KEY_OFFLINE = "offline_only"
        const val KEY_RATE = "speech_rate"
        const val KEY_PITCH = "speech_pitch"
        const val KEY_VOICE = "voice_"
        const val KEY_ENGINE = "engine"
        const val KEY_CLOUD_PRIVATE = "cloud_private"
        const val KEY_SYNC_TEXT = "sync_text"
        const val KEY_TIMING = "timing_logs"
        const val KEY_CLOUD_VOICE = "cloud_voice_"
    }
}
