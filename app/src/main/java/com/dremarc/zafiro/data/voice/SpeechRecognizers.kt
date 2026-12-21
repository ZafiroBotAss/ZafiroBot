package com.dremarc.zafiro.data.voice

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.speech.RecognitionService
import android.speech.SpeechRecognizer

/** Elige el reconocedor de voz evitando el stub de Zafiro. Lo comparten el dictado y el modo voz. */
object SpeechRecognizers {
    private val PREFERRED = listOf("com.google.android.googlequicksearchbox", "com.google.android.tts", "com.google.android.as")

    /**
     * Si Zafiro es el asistente predeterminado, Android puede usar su stub como reconocedor y fallar
     * con ERROR_CLIENT; en ese caso hay que pedir un reconocedor real de forma explícita.
     */
    private fun defaultIsOurs(context: Context): Boolean = isOurs(
        runCatching { Settings.Secure.getString(context.contentResolver, "voice_recognition_service") }.getOrNull(),
        context.packageName,
    )

    /** [value] es un componente "paquete/clase"; vacío cuenta como propio y uno mal formado no. */
    internal fun isOurs(value: String?, ownPackage: String): Boolean =
        value.isNullOrBlank() || ('/' in value && value.substringBefore('/') == ownPackage)

    /** Primer servicio de reconocimiento de otra app, prefiriendo los de Google si están instalados. */
    fun real(context: Context): ComponentName? {
        val services = runCatching {
            context.packageManager.queryIntentServices(Intent(RecognitionService.SERVICE_INTERFACE), 0)
        }.getOrDefault(emptyList()).mapNotNull { it.serviceInfo }
        return pick(services.map { it.packageName to it.name }, context.packageName)
            ?.let { (pkg, name) -> ComponentName(pkg, name) }
    }

    internal fun pick(services: List<Pair<String, String>>, ownPackage: String): Pair<String, String>? {
        val others = services.filter { it.first != ownPackage }
        return PREFERRED.firstNotNullOfOrNull { pkg -> others.firstOrNull { it.first == pkg } } ?: others.firstOrNull()
    }

    /** El reconocedor y si se pidió un componente explícito. [forceExplicit] tras un fallo del predeterminado. */
    fun create(context: Context, forceExplicit: Boolean = false): Pair<SpeechRecognizer, Boolean> {
        val component = if (forceExplicit || defaultIsOurs(context)) real(context) else null
        val explicit = component?.let { runCatching { SpeechRecognizer.createSpeechRecognizer(context, it) }.getOrNull() }
        return explicit?.let { it to true } ?: (SpeechRecognizer.createSpeechRecognizer(context) to false)
    }
}
