package com.dremarc.zafiro.data.whatsapp.store

import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Mensajes entrantes de WhatsApp guardados SOLO en este teléfono, cifrados ([MessageVault]).
 * Nunca se suben, no entran en copias de seguridad ni en ningún registro. Hilo-seguro.
 * La carga del disco es perezosa: no cuesta nada mientras nadie lo use.
 */
class WhatsAppMessageStore(
    private val vault: MessageVault,
    private val clock: () -> Long = System::currentTimeMillis,
    private val schedule: (() -> Unit) -> Unit = DEFAULT_SCHEDULE,
    maxAgeMs: Long = MessageLog.DEFAULT_MAX_AGE_MS,
    maxCount: Int = MessageLog.DEFAULT_MAX_COUNT,
) {
    private val lock = Any()
    private val log = MessageLog(maxAgeMs, maxCount)
    private var loaded = false
    private var dirty = false
    private var savePending = false

    fun add(message: StoredMessage): Boolean = synchronized(lock) {
        load()
        val changed = log.add(message, clock())
        if (changed) touched()
        changed
    }

    /** Cuántos cambiaron el registro. */
    fun addAll(messages: List<StoredMessage>): Int = messages.count { add(it) }

    fun query(chatTitle: String?, sinceMs: Long?, limit: Int): List<StoredMessage> = synchronized(lock) {
        loadAndPrune()
        log.query(chatTitle, sinceMs, limit, clock())
    }

    fun chats(lastN: Int = 3): List<ChatSummary> = synchronized(lock) {
        loadAndPrune()
        log.chats(clock(), lastN)
    }

    fun snapshot(): List<StoredMessage> = synchronized(lock) {
        loadAndPrune()
        log.snapshot(clock())
    }

    fun info(): StoreInfo = synchronized(lock) {
        loadAndPrune()
        log.info(clock())
    }

    /** Borra todo, también del disco, y anula cualquier guardado pendiente. */
    fun clearAll() = synchronized(lock) {
        log.clearAll()
        loaded = true
        dirty = false
        runCatching { vault.delete() }
        Unit
    }

    /** Escribe ya lo pendiente (las pruebas y el cierre de la app). */
    fun flush() = synchronized(lock) {
        savePending = false
        if (!dirty) return@synchronized
        dirty = false
        // Sin registro: ni el error ni el contenido se escriben en ningún sitio.
        runCatching { vault.write(MessageCodec.encode(log.snapshot(clock()))) }
        Unit
    }

    private fun load() {
        if (loaded) return
        loaded = true
        val text = runCatching { vault.read() }.getOrNull() ?: return
        log.replaceAll(MessageCodec.decode(text), clock())
    }

    /** Si al leer se borra algo viejo, el disco también debe olvidarlo. */
    private fun loadAndPrune() {
        load()
        if (log.prune(clock()) > 0) touched()
    }

    private fun touched() {
        dirty = true
        if (!savePending) {
            savePending = true
            schedule { flush() }
        }
    }

    companion object {
        private val saver by lazy {
            Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "wa-store").apply { isDaemon = true } }
        }
        private val DEFAULT_SCHEDULE: (() -> Unit) -> Unit = { task -> saver.schedule(task, 1, TimeUnit.SECONDS) }

        @Volatile
        private var shared: WhatsAppMessageStore? = null

        /** Un único almacén por app, sobre el archivo cifrado. */
        fun forContext(context: android.content.Context): WhatsAppMessageStore =
            shared ?: synchronized(this) {
                shared ?: WhatsAppMessageStore(EncryptedFileVault(context.applicationContext)).also { shared = it }
            }
    }
}
