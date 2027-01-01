package com.dremarc.zafiro.data.voice

import com.dremarc.zafiro.i18n.tr

/** Qué voz y qué idioma produjeron un audio: el mismo texto suena distinto con otra. */
data class ClipKey(val engine: TtsEngine, val voice: String, val language: String)

/**
 * Guarda en memoria el audio de la única frase fija «Listo.» para no pedirla a la nube cada vez.
 * Nada va a disco y ningún otro texto se guarda jamás: lo que el usuario oye de mensajes,
 * correos o respuestas pasa siempre por la nube como antes. Se vacía al cerrar la app.
 */
class FixedClipCache(
    private val fixedText: () -> String = { tr("Listo.") },
    private val maxEntries: Int = MAX_ENTRIES,
) {
    private val clips = LinkedHashMap<ClipKey, ByteArray>()

    fun isCacheable(text: String): Boolean = text == fixedText()

    @Synchronized
    fun get(key: ClipKey, text: String): ByteArray? = if (isCacheable(text)) clips[key] else null

    @Synchronized
    fun put(key: ClipKey, text: String, audio: ByteArray) {
        if (!isCacheable(text) || audio.isEmpty()) return
        if (!clips.containsKey(key) && clips.size >= maxEntries) clips.remove(clips.keys.first())
        clips[key] = audio
    }

    @Synchronized
    fun size(): Int = clips.size

    private companion object {
        const val MAX_ENTRIES = 8
    }
}
