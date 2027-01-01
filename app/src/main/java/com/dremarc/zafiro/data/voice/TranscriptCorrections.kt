package com.dremarc.zafiro.data.voice

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Una corrección aprendida: lo que el reconocedor oyó y lo que el usuario quería decir. */
@Serializable
data class Correction(val heard: String, val meant: String)

/**
 * Mapa pequeño «oído → querido», el más usado al final (LRU). Puro y sin Android. Se aplica por
 * palabras completas sin distinguir mayúsculas, la frase más larga primero.
 */
class CorrectionMap(entries: List<Correction> = emptyList(), private val cap: Int = MAX) {
    private val map = LinkedHashMap<String, Correction>(16, 0.75f, true)
    private var pattern: Regex? = null

    init {
        entries.forEach { put(it) }
    }

    val size: Int get() = map.size

    fun entries(): List<Correction> = map.values.toList()

    fun put(correction: Correction) {
        val key = key(correction.heard)
        if (key.isEmpty() || key == key(correction.meant)) return
        map.remove(key)
        map[key] = Correction(correction.heard.trim(), correction.meant.trim())
        while (map.size > cap) map.remove(map.keys.first())
        pattern = null
    }

    fun remove(heard: String) {
        if (map.remove(key(heard)) != null) pattern = null
    }

    fun clear() {
        map.clear()
        pattern = null
    }

    fun apply(text: String): String {
        if (map.isEmpty() || text.isBlank()) return text
        val regex = pattern ?: build().also { pattern = it }
        return regex.replace(text) { m -> map[key(m.value)]?.meant ?: m.value }
    }

    // La expresión se arma una vez por cambio, no en cada frase.
    private fun build(): Regex {
        val alternatives = map.keys.sortedByDescending { it.length }.joinToString("|") { k ->
            k.split(' ').joinToString("\\s+") { Regex.escape(it) }
        }
        return Regex("""(?<![\p{L}\p{N}])(?:$alternatives)(?![\p{L}\p{N}])""", setOf(RegexOption.IGNORE_CASE))
    }

    companion object {
        const val MAX = 200

        fun key(text: String): String = text.trim().lowercase().replace(SPACES, " ")

        private val SPACES = Regex("\\s+")
    }
}

/** Saca una corrección de lo que el usuario editó en un dictado. Pura. */
object CorrectionLearner {
    const val MAX_WORDS = 3

    /**
     * Compara lo dictado con lo enviado: si solo cambió un trozo corto (1 a 3 palabras) y se parece
     * a lo oído (no es reescribir la frase), devuelve ese cambio. Si no, null. Si lo querido es un
     * artista favorito se acepta aunque no suene parecido. Siempre se guarda la frase entera del
     * cambio, nunca una sola palabra suelta de ella.
     */
    fun learn(dictated: String, edited: String, favourites: List<String> = emptyList()): Correction? {
        val a = words(dictated)
        val b = words(edited)
        if (a.isEmpty() || b.isEmpty() || (a.size == b.size && a.indices.all { same(a[it], b[it]) })) return null
        var start = 0
        while (start < a.size && start < b.size && same(a[start], b[start])) start++
        var endA = a.size
        var endB = b.size
        while (endA > start && endB > start && same(a[endA - 1], b[endB - 1])) { endA--; endB-- }
        val heard = a.subList(start, endA)
        val meant = b.subList(start, endB)
        if (heard.isEmpty() || meant.isEmpty() || heard.size > MAX_WORDS || meant.size > MAX_WORDS) return null
        val h = heard.joinToString(" ")
        val m = meant.joinToString(" ")
        val favourite = FavouriteArtists.contains(favourites, m)
        // Que quede algo de la frase igual: si cambió todo, es otra frase, no una corrección.
        if (!favourite && a.size > 1 && start == 0 && endA == a.size) return null
        if (h.any(Char::isDigit) || m.any(Char::isDigit)) return null
        return Correction(h, m).takeIf { favourite || similar(h, m) }
    }

    /** Par escrito a mano: se guarda la frase entera tal cual, sin cortarla. Null si no sirve. */
    fun manual(heard: String, meant: String): Correction? {
        val h = heard.trim().replace(SPACES, " ")
        val m = meant.trim().replace(SPACES, " ")
        if (h.length !in 1..MAX_MANUAL || m.length !in 1..MAX_MANUAL) return null
        if (!h.any(Char::isLetter) || !m.any(Char::isLetter) || CorrectionMap.key(h) == CorrectionMap.key(m)) return null
        return Correction(h, m)
    }

    private const val MAX_MANUAL = 60

    /** Parecido de sonido aproximado: distancia de edición sin tildes de como mucho la mitad. */
    internal fun similar(a: String, b: String): Boolean {
        val x = fold(a)
        val y = fold(b)
        if (x == y) return a != b
        return distance(x, y) * 2 <= maxOf(x.length, y.length)
    }

    internal fun distance(a: String, b: String): Int {
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1)
            cur[0] = i
            for (j in 1..b.length) {
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            }
            prev = cur
        }
        return prev[b.length]
    }

    private fun words(text: String): List<String> =
        text.split(SPACES).map { it.trim(*PUNCT) }.filter { it.isNotEmpty() }

    private fun same(a: String, b: String) = a.equals(b, ignoreCase = true)

    private fun fold(text: String) = java.text.Normalizer.normalize(text.lowercase(), java.text.Normalizer.Form.NFD)
        .replace(MARKS, "").replace(" ", "")

    private val SPACES = Regex("\\s+")
    private val MARKS = Regex("\\p{Mn}+")
    private val PUNCT = charArrayOf('.', ',', ';', ':', '!', '?', '¡', '¿', '"', '«', '»')
}

/**
 * Correcciones y ajustes de transcripción guardados en el teléfono (la app no hace copias de
 * seguridad, así que nunca salen). Una sola instancia para toda la app.
 */
class TranscriptStore private constructor(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val map = CorrectionMap(read())
    private val _corrections = MutableStateFlow(map.entries())
    val corrections: StateFlow<List<Correction>> = _corrections.asStateFlow()

    /** Artistas favoritos: solo en el teléfono. */
    private val _artists = MutableStateFlow(
        FavouriteArtists.clean(prefs.getString(KEY_ARTISTS, null)?.let { runCatching { json.decodeFromString<List<String>>(it) }.getOrNull() }.orEmpty()),
    )
    val artists: StateFlow<List<String>> = _artists.asStateFlow()

    /** Sin limpieza: el texto llega tal cual lo dio el reconocedor (las correcciones sí se aplican). */
    var raw: Boolean
        get() = prefs.getBoolean(KEY_RAW, false)
        set(value) {
            prefs.edit().putBoolean(KEY_RAW, value).apply()
        }

    @Synchronized
    fun correct(text: String): String = map.apply(text)

    /** Solo se llama con ediciones del propio usuario. */
    @Synchronized
    fun learn(dictated: String, edited: String, favourites: List<String> = emptyList()): Correction? {
        val found = CorrectionLearner.learn(dictated, edited, _artists.value + favourites) ?: return null
        map.put(found)
        save()
        return found
    }

    /** Pareja «lo que oye → lo que querías decir» escrita a mano. Guarda la frase entera. */
    @Synchronized
    fun addPair(heard: String, meant: String): Boolean {
        val found = CorrectionLearner.manual(heard, meant) ?: return false
        map.put(found)
        save()
        return true
    }

    @Synchronized
    fun addArtist(name: String) {
        setArtists(_artists.value + name)
    }

    @Synchronized
    fun removeArtist(name: String) {
        setArtists(_artists.value.filterNot { it.equals(name, ignoreCase = true) })
    }

    private fun setArtists(list: List<String>) {
        val clean = FavouriteArtists.clean(list)
        prefs.edit().putString(KEY_ARTISTS, json.encodeToString(clean)).apply()
        _artists.value = clean
        SpeechVocabulary.invalidate()
    }

    @Synchronized
    fun remove(heard: String) {
        map.remove(heard)
        save()
    }

    @Synchronized
    fun clear() {
        map.clear()
        save()
    }

    /** Remate de un dictado ya pasado por [command]: mayúscula y punto si no se pidió tal cual. */
    fun dictation(text: String): String = if (raw) text else TranscriptCleaner.punctuate(text)

    /** Texto de una orden: correcciones y limpieza sin cambiar mayúsculas ni puntuación. */
    fun command(text: String): String = correct(text).let { if (raw) it else TranscriptCleaner.clean(it) }

    private fun save() {
        val list = map.entries()
        prefs.edit().putString(KEY_MAP, json.encodeToString(list)).apply()
        _corrections.value = list
        SpeechVocabulary.invalidate()
    }

    private fun read(): List<Correction> =
        prefs.getString(KEY_MAP, null)?.let { runCatching { json.decodeFromString<List<Correction>>(it) }.getOrNull() }.orEmpty()

    companion object {
        private const val PREFS = "zafiro_transcript"
        private const val KEY_MAP = "corrections"
        private const val KEY_RAW = "raw"
        private const val KEY_ARTISTS = "artists"
        private val json = Json { ignoreUnknownKeys = true }

        @Volatile private var instance: TranscriptStore? = null

        fun get(context: Context): TranscriptStore =
            instance ?: synchronized(this) { instance ?: TranscriptStore(context.applicationContext).also { instance = it } }
    }
}
