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
import java.util.concurrent.atomic.AtomicBoolean

/** Arma la lista de palabras hacia las que se inclina el reconocedor. Pura. */
object VocabularyBuilder {
    const val MAX = 100
    private const val MAX_LEN = 40

    /** Por prioridad: lo que el usuario corrigió, nombres de la memoria, contactos y apps. Sin repetidos. */
    fun build(corrected: List<String>, memoryNames: List<String>, contacts: List<String>, apps: List<String>, cap: Int = MAX): List<String> {
        val seen = HashSet<String>()
        val out = ArrayList<String>(cap)
        for (word in corrected + memoryNames + contacts + apps) {
            val clean = word.trim().replace(SPACES, " ")
            if (clean.length !in 2..MAX_LEN || !clean.any(Char::isLetter)) continue
            if (seen.add(clean.lowercase())) out += clean
            if (out.size >= cap) break
        }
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
 * Vocabulario del teléfono, en caché. Se rehace en un hilo aparte como mucho cada media hora y solo
 * cuando se va a escuchar: nada corre en segundo plano por su cuenta. Los contactos solo si el
 * permiso ya está dado; nunca se pide aquí.
 */
object SpeechVocabulary {
    private const val TTL_MS = 30 * 60_000L
    private const val MAX_CONTACTS = 60
    private const val MAX_APPS = 40

    @Volatile private var cached: List<String> = emptyList()
    @Volatile private var builtAt = 0L
    private val building = AtomicBoolean(false)
    private val worker by lazy { Executors.newSingleThreadExecutor { r -> Thread(r, "zafiro-vocab").apply { isDaemon = true } } }

    /** Lo que haya ahora (puede ir vacío la primera vez); si está viejo, se rehace para la próxima. */
    fun current(context: Context): List<String> {
        val now = SystemClock.elapsedRealtime()
        if ((builtAt == 0L || now - builtAt > TTL_MS) && building.compareAndSet(false, true)) {
            val app = context.applicationContext
            worker.execute {
                try {
                    cached = load(app)
                    builtAt = SystemClock.elapsedRealtime()
                } finally {
                    building.set(false)
                }
            }
        }
        return cached
    }

    private fun load(context: Context): List<String> {
        val corrected = TranscriptStore.get(context).corrections.value.map { it.meant }
        val memory = runCatching {
            val service = (context as? ZafiroApplication)?.container?.memoryService
            if (service != null && service.enabled()) runBlocking { VocabularyBuilder.names(service.list().map { it.text }) } else emptyList()
        }.getOrDefault(emptyList())
        val apps = runCatching { InstalledApps(context).list().map { it.label }.take(MAX_APPS) }.getOrDefault(emptyList())
        return VocabularyBuilder.build(corrected, memory, contacts(context), apps)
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
