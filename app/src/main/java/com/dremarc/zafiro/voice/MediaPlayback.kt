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
        maxSamples: Int = MAX_SAMPLES,
        settleMs: Long = SETTLE_MS,
    ): Boolean {
        if (wasActive) return false
        pause(settleMs)
        var steady = 0
        repeat(maxSamples) {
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

    /**
     * Una sola pulsación de «play» cuando la app de música se abrió pero no suena nada. Solo si antes no sonaba
     * nada (si sonaba otra cosa, «play» podría pausarla o cambiarla) y aún no se mandó una: nunca se repite.
     */
    fun shouldNudge(wasActive: Boolean, confirmed: Boolean, alreadyNudged: Boolean): Boolean =
        !wasActive && !confirmed && !alreadyNudged
}

/** Lo que se le pide a la app de música: texto libre más, si se reconoce, canción y artista por separado. */
data class MusicRequest(
    val query: String,
    val title: String? = null,
    val artist: String? = null,
    /** Texto original hasta el artista incluido el «de »: [artistPrefix] + [artist] reconstruye la orden. */
    val artistPrefix: String = "",
) {
    val focus: String
        get() = when {
            title != null && artist != null -> FOCUS_AUDIO
            artist != null -> FOCUS_ARTIST
            else -> FOCUS_ANY
        }

    /** Extras de MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH (claves de Android, sin tocar Android aquí). */
    fun extras(): Map<String, String> = buildMap {
        put(EXTRA_FOCUS, focus)
        put(EXTRA_QUERY, query)
        title?.let { put(EXTRA_TITLE, it) }
        artist?.let { put(EXTRA_ARTIST, it) }
    }

    companion object {
        const val FOCUS_ANY = "vnd.android.cursor.item/*"
        const val FOCUS_AUDIO = "vnd.android.cursor.item/audio"
        const val FOCUS_ARTIST = "vnd.android.cursor.item/artist"
        const val EXTRA_FOCUS = "android.intent.extra.focus"
        const val EXTRA_TITLE = "android.intent.extra.title"
        const val EXTRA_ARTIST = "android.intent.extra.artist"
        const val EXTRA_QUERY = "query"
    }
}

object MusicQuery {
    private const val MAX_ARTIST_WORDS = 4
    private val CONNECTOR = Regex("""\s(?:de|del|by|of|da|do)\s""", RegexOption.IGNORE_CASE)
    private val WHITESPACE = Regex("""\s+""")
    private val ARTICLES = setOf("el", "la", "los", "las", "un", "una", "unos", "unas", "the", "a", "my", "mi", "tu", "su")

    /**
     * «Luciérnagas de Milo J» -> canción «Luciérnagas», artista «Milo J». Separa por el último «de»; si el resto
     * empieza por artículo («lo mejor de la vida») no es un artista, salvo que sea uno de los favoritos.
     */
    private class KnownCache(val snapshot: List<String>, val map: Map<String, String>)

    @Volatile private var knownCache: KnownCache? = null

    private fun knownFor(known: List<String>): Map<String, String> {
        knownCache?.let { if (it.snapshot == known) return it.map }
        val map = known.associateBy { fold(it) }
        knownCache = KnownCache(ArrayList(known), map)
        return map
    }

    fun split(query: String, known: List<String> = emptyList()): MusicRequest {
        val q = query.trim()
        if (q.isEmpty()) return MusicRequest(q)
        val knownByFold = knownFor(known)
        knownByFold[fold(q)]?.let { return MusicRequest(q, artist = it) }
        class Cut(val head: String, val title: String, val artist: String)
        val cuts = CONNECTOR.findAll(q).mapNotNull { m ->
            val title = q.substring(0, m.range.first).trim()
            val artist = q.substring(m.range.last + 1).trim()
            val words = artist.split(WHITESPACE)
            val isKnown = fold(artist) in knownByFold
            when {
                title.isEmpty() || artist.isEmpty() -> null
                !isKnown && (words.size > MAX_ARTIST_WORDS || fold(words[0]) in ARTICLES) -> null
                else -> Cut(q.substring(0, m.range.last + 1), title, knownByFold[fold(artist)] ?: artist)
            }
        }.toList()
        val cut = cuts.lastOrNull { fold(it.artist) in knownByFold } ?: cuts.lastOrNull() ?: return MusicRequest(q)
        return MusicRequest(q, title = cut.title, artist = cut.artist, artistPrefix = cut.head)
    }
}

/** Qué app de música usar sin que el sistema pregunte «¿con qué app?» cada vez. */
object MusicAppChoice {
    /**
     * [handlers]: paquetes que entienden «reproducir desde búsqueda», en el orden del sistema.
     * [systemDefault]: el que el usuario dejó como predeterminado en Android (no el selector). [remembered]: el último
     * elegido a propósito («en Spotify»). YouTube solo si no hay otra, porque responde con resultados, no con música.
     */
    fun pick(handlers: List<String>, systemDefault: String?, remembered: String?): String? {
        if (handlers.isEmpty()) return null
        systemDefault?.takeIf { it in handlers }?.let { return it }
        remembered?.takeIf { it in handlers }?.let { return it }
        return handlers.firstOrNull { it != PlaybackPolicy.YOUTUBE_PACKAGE } ?: handlers.first()
    }
}

/** Enlace de búsqueda propio de algunas apps, para cuando no entienden «reproducir desde búsqueda». */
object MusicDeepLinks {
    private const val SPOTIFY = "com.spotify.music"
    private const val YOUTUBE_MUSIC = "com.google.android.apps.youtube.music"

    fun search(packageName: String?, query: String): String? {
        if (query.isBlank()) return null
        val enc = java.net.URLEncoder.encode(query.trim(), "UTF-8").replace("+", "%20")
        return when (packageName) {
            SPOTIFY -> "spotify:search:$enc"
            YOUTUBE_MUSIC -> "https://music.youtube.com/search?q=$enc"
            else -> null
        }
    }
}
