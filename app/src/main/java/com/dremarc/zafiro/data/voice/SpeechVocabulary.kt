package com.dremarc.zafiro.data.voice

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.SystemClock
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import com.dremarc.zafiro.ZafiroApplication
import com.dremarc.zafiro.system.InstalledApps
import kotlinx.coroutines.runBlocking
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicBoolean

/** Arma la lista de palabras hacia las que se inclina el reconocedor. Pura. */
object VocabularyBuilder {
    const val MAX = 100
    private const val MAX_LEN = 40

    /** Huecos que solo usan los artistas favoritos; el resto de la lista nunca los ocupa. */
    const val RESERVED_FAVOURITES = FavouriteArtists.MAX

    /**
     * Por prioridad: artistas favoritos (con huecos reservados), lo que el usuario corrigió, nombres
     * de la memoria, contactos y apps. Sin repetidos y como mucho [cap].
     */
    fun build(
        corrected: List<String>,
        memoryNames: List<String>,
        contacts: List<String>,
        apps: List<String>,
        cap: Int = MAX,
        favourites: List<String> = emptyList(),
    ): List<String> {
        val seen = HashSet<String>()
        val out = ArrayList<String>(cap)
        fun add(word: String, limit: Int) {
            val clean = word.trim().replace(SPACES, " ")
            if (out.size >= limit || clean.length !in 2..MAX_LEN || !clean.any(Char::isLetter)) return
            if (seen.add(clean.lowercase())) out += clean
        }
        val reserved = minOf(RESERVED_FAVOURITES, cap)
        for (word in favourites) add(word, reserved)
        // Los huecos que los favoritos no usan los aprovecha el resto.
        for (word in corrected + memoryNames + contacts + apps) add(word, cap)
        return out
    }

    /** Nombres propios en los recuerdos: palabras con mayúscula que no empiezan la frase. */
    fun names(texts: List<String>): List<String> = texts.flatMap { text ->
        NAME.findAll(text).map { it.groupValues[1] }.filter { it.lowercase() !in COMMON }.toList()
    }.distinct()

    private val SPACES = Regex("\\s+")
    private val NAME = Regex("""(?<=[\p{L},;] )(\p{Lu}\p{Ll}{2,})""")
    private val COMMON = setOf("google", "android", "zafiro")
}

/**
 * Vocabulario del teléfono, en caché. Se rehace en un hilo aparte como mucho cada media hora, o
 * en cuanto cambian los artistas favoritos o las correcciones ([invalidate]), y solo cuando se va a
 * escuchar: nada corre en segundo plano por su cuenta. La primera vez se espera un momento a que
 * termine, para que la primera escucha ya lo lleve (antes volvía vacío). Los contactos solo si el
 * permiso ya está dado; nunca se pide aquí.
 */
object SpeechVocabulary {
    private const val TTL_MS = 30 * 60_000L
    private const val FIRST_WAIT_MS = 1500L
    private const val MAX_CONTACTS = 60
    private const val MAX_APPS = 40

    @Volatile private var cached: List<String> = emptyList()
    @Volatile private var builtAt = 0L
    @Volatile private var builtVersion = -1
    @Volatile private var inflight: Future<*>? = null
    private val version = AtomicInteger(0)
    private val building = AtomicBoolean(false)
    private val worker by lazy { Executors.newSingleThreadExecutor { r -> Thread(r, "zafiro-vocab").apply { isDaemon = true } } }

    /** Algo cambió (favoritos o correcciones): la próxima escucha rehace la lista. */
    fun invalidate() {
        version.incrementAndGet()
    }

    /** La lista de ahora; si está vieja o cambió algo, se rehace para la próxima. Si es la primera vez o algo cambió, espera un poco a la nueva. */
    fun current(context: Context): List<String> {
        val now = SystemClock.elapsedRealtime()
        val changed = builtAt == 0L || builtVersion != version.get()
        if (changed || now - builtAt > TTL_MS) {
            val job = start(context.applicationContext)
            // Primera vez o cambio de favoritos/correcciones: esta escucha ya debe llevar la lista nueva.
            if (changed && job != null) runCatching { job.get(FIRST_WAIT_MS, TimeUnit.MILLISECONDS) }
        }
        return cached
    }

    private fun start(app: Context): Future<*>? {
        if (!building.compareAndSet(false, true)) return inflight
        val job = worker.submit(Runnable {
            try {
                val seen = version.get()
                cached = load(app)
                builtVersion = seen
                builtAt = SystemClock.elapsedRealtime()
            } finally {
                building.set(false)
            }
        })
        inflight = job
        return job
    }

    private fun load(context: Context): List<String> {
        val store = TranscriptStore.get(context)
        val corrected = store.corrections.value.map { it.meant }
        val memory = runCatching {
            val service = (context as? ZafiroApplication)?.container?.memoryService
            if (service != null && service.enabled()) runBlocking { VocabularyBuilder.names(service.list().map { it.text }) } else emptyList()
        }.getOrDefault(emptyList())
        val apps = runCatching { InstalledApps(context).list().map { it.label }.take(MAX_APPS) }.getOrDefault(emptyList())
        return VocabularyBuilder.build(corrected, memory, contacts(context), apps, favourites = store.artists.value)
    }

    private fun contacts(context: Context): List<String> {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        if (!granted) return emptyList()
        return runCatching {
            context.contentResolver.query(
                ContactsContract.Contacts.CONTENT_URI,
                arrayOf(ContactsContract.Contacts.DISPLAY_NAME_PRIMARY),
                null,
                null,
                ContactsContract.Contacts.STARRED + " DESC",
            )?.use { cursor ->
                val out = ArrayList<String>(MAX_CONTACTS)
                while (cursor.moveToNext() && out.size < MAX_CONTACTS) cursor.getString(0)?.let { out += it }
                out
            }.orEmpty()
        }.getOrDefault(emptyList())
    }
}
