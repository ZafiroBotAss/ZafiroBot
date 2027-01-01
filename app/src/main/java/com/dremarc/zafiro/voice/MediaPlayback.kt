package com.dremarc.zafiro.voice

import com.dremarc.zafiro.i18n.tr
import kotlinx.coroutines.delay

enum class PlaybackRoute { YOUTUBE_VIDEO, SEARCH_INTENT }

/** Decisiones sobre cómo pedir que algo suene y qué se puede afirmar después, sin tocar Android. */
object PlaybackPolicy {
    const val YOUTUBE_PACKAGE = "com.google.android.youtube"
    private const val SETTLE_MS = 1_500L
    private const val SAMPLE_MS = 400L
    private const val MAX_SAMPLES = 12
    private const val STEADY_SAMPLES = 3

    /**
     * La app de YouTube responde a "reproducir desde búsqueda" con la página de resultados, así que
     * allí se abre un video concreto. [targetPackage] es la app que recibiría la orden.
     */
    fun route(query: String, requestedApp: String, targetPackage: String?): PlaybackRoute {
        val youtube = targetPackage == YOUTUBE_PACKAGE || (targetPackage == null && fold(requestedApp).trim() == "youtube")
        return if (youtube && query.isNotBlank()) PlaybackRoute.YOUTUBE_VIDEO else PlaybackRoute.SEARCH_INTENT
    }

    /**
     * Solo da por hecho que suena si antes no sonaba nada y después hay audio varias muestras seguidas
     * (un pitido suelto no cuenta).
     */
    suspend fun confirm(
        wasActive: Boolean,
        isActive: () -> Boolean,
        pause: suspend (Long) -> Unit = { delay(it) },
    ): Boolean {
        if (wasActive) return false
        pause(SETTLE_MS)
        var steady = 0
        repeat(MAX_SAMPLES) {
            steady = if (isActive()) steady + 1 else 0
            if (steady == STEADY_SAMPLES) return true
            pause(SAMPLE_MS)
        }
        return false
    }

    fun searchIntentMessage(query: String, appName: String?, confirmed: Boolean): String {
        val what = query.ifBlank { tr("música") }
        return when {
            confirmed -> tr("Reproduciendo {0}.", what)
            appName == null -> tr("Pedí que suene {0}, pero no puedo confirmar que esté sonando.", what)
            else -> tr("Le pedí a {0} que reproduzca {1}, pero no puedo confirmar que esté sonando.", appName, what)
        }
    }

    fun videoMessage(title: String, channel: String, confirmed: Boolean): String {
        val name = title.ifBlank { tr("el video") }
        return when {
            confirmed && channel.isBlank() -> tr("Reproduciendo {0}.", name)
            confirmed -> tr("Reproduciendo {0} de {1}.", name, channel)
            channel.isBlank() -> tr("Abriendo {0}.", name)
            else -> tr("Abriendo {0} de {1}.", name, channel)
        }
    }

    fun resultsMessage(query: String): String = tr("Te muestro los resultados de {0}.", query)

    /** Lo que se responde nada más lanzar la orden: nunca afirma que suena; la voz dice solo «Listo.». */
    fun searchIntentResult(query: String, appName: String?): ActionResult =
        ActionResult(true, searchIntentMessage(query, appName, confirmed = false), detail = "")

    fun videoResult(title: String, channel: String): ActionResult =
        ActionResult(true, videoMessage(title, channel, confirmed = false), detail = "")

    fun resultsResult(query: String): ActionResult =
        ActionResult(true, resultsMessage(query), detail = SpokenDetail.youTubeResults())
}
