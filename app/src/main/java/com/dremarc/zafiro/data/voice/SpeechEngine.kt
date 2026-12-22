package com.dremarc.zafiro.data.voice

import android.content.Context
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/** Qué reconocedor de voz eligió el usuario en Ajustes. */
enum class SpeechChoice {
    /** El de siempre: el servicio de voz del sistema (suele usar internet). */
    SYSTEM,

    /** El del propio teléfono, sin internet (Android 12+ con el paquete de idioma bajado). */
    PHONE_OFFLINE,

    /** Vosk dentro de Zafiro, con su modelo bajado aparte. */
    VOSK,
}

/** Motor concreto que se intenta, en orden. El del sistema siempre queda al final como respaldo. */
enum class SpeechEngine { VOSK, PHONE_OFFLINE, SYSTEM }

/** Decisiones puras (sin Android) para poder probarlas. */
object SpeechEnginePlan {
    /** Primer Android con reconocedor del teléfono sin conexión (createOnDeviceSpeechRecognizer). */
    const val ON_DEVICE_MIN_SDK = 31

    /** Primer Android que deja consultar y bajar el paquete de idioma (checkRecognitionSupport). */
    const val MODEL_DOWNLOAD_MIN_SDK = 33

    /**
     * Orden de motores a probar. Si el elegido no está listo se salta, y el del sistema queda
     * siempre al final para que la voz nunca se quede muda.
     */
    fun order(choice: SpeechChoice, sdkInt: Int, onDeviceAvailable: Boolean, voskReady: Boolean): List<SpeechEngine> {
        val phoneOk = sdkInt >= ON_DEVICE_MIN_SDK && onDeviceAvailable
        val first = when (choice) {
            SpeechChoice.SYSTEM -> emptyList()
            SpeechChoice.PHONE_OFFLINE -> listOfNotNull(SpeechEngine.PHONE_OFFLINE.takeIf { phoneOk }, SpeechEngine.VOSK.takeIf { voskReady })
            SpeechChoice.VOSK -> listOfNotNull(SpeechEngine.VOSK.takeIf { voskReady }, SpeechEngine.PHONE_OFFLINE.takeIf { phoneOk })
        }
        return first + SpeechEngine.SYSTEM
    }

    /**
     * Tras un error de un motor sin conexión: ¿se prueba el siguiente? Sí si falló el motor
     * (idioma no soportado, cliente, servidor…); no si solo no oyó nada o falta el permiso,
     * porque el siguiente tampoco oiría ni tendría permiso.
     */
    fun shouldFallBack(errorCode: Int, heardSomething: Boolean): Boolean =
        !heardSomething && errorCode !in setOf(ERROR_NO_MATCH, ERROR_SPEECH_TIMEOUT, ERROR_INSUFFICIENT_PERMISSIONS)

    /** ¿El paquete de idioma del teléfono sirve para [languageTag]? Compara solo el idioma (es-PE ≈ es-US). */
    fun languageMatches(languages: List<String>, languageTag: String): Boolean {
        val wanted = languageTag.substringBefore('-').substringBefore('_').lowercase()
        return languages.any { it.substringBefore('-').substringBefore('_').lowercase() == wanted }
    }

    /** El modelo de Vosk que se baja es solo de español. */
    fun voskSpeaks(languageTag: String): Boolean = languageMatches(listOf("es"), languageTag)

    // Mismos valores que SpeechRecognizer.ERROR_*, copiados para probar sin Android.
    const val ERROR_NETWORK_TIMEOUT = 1
    const val ERROR_NETWORK = 2
    const val ERROR_CLIENT = 5
    const val ERROR_SPEECH_TIMEOUT = 6
    const val ERROR_NO_MATCH = 7
    const val ERROR_INSUFFICIENT_PERMISSIONS = 9
}

/** Lee lo que devuelve Vosk: {"partial": "..."} mientras hablas y {"text": "..."} al terminar. */
object VoskText {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun partial(raw: String?): String? = field(raw, "partial")

    fun final(raw: String?): String? = field(raw, "text")

    private fun field(raw: String?, key: String): String? {
        if (raw.isNullOrBlank()) return null
        val obj = runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return null
        return runCatching { obj[key]?.jsonPrimitive?.contentOrNull }.getOrNull()
            ?.trim()?.takeIf { it.isNotEmpty() }
    }
}

/** Guarda la elección del usuario. Es un ajuste del teléfono: no viaja en copias de seguridad de chats. */
class SpeechChoiceStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var choice: SpeechChoice
        get() = prefs.getString(KEY, null)?.let { name -> SpeechChoice.entries.firstOrNull { it.name == name } } ?: SpeechChoice.SYSTEM
        set(value) {
            prefs.edit().putString(KEY, value.name).apply()
        }

    private companion object {
        const val PREFS = "zafiro_speech"
        const val KEY = "engine"
    }
}
