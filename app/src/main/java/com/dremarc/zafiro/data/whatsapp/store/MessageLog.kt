package com.dremarc.zafiro.data.whatsapp.store

/**
 * Mensaje entrante guardado en el teléfono. Solo lo mínimo: chat, quién, texto y hora.
 * Sin números, sin medios, sin fotos de perfil.
 */
data class StoredMessage(
    val chat: String,
    val sender: String,
    val text: String,
    val at: Long,
    val group: Boolean = false,
)

/** Resumen de un chat guardado: cuántos mensajes, cuándo fue el último y los últimos. */
data class ChatSummary(
    val chat: String,
    val group: Boolean,
    val count: Int,
    val lastAt: Long,
    val last: List<StoredMessage>,
)

/** Cuántos mensajes hay y desde cuándo (el más antiguo). */
data class StoreInfo(val count: Int, val oldestAt: Long?)

/** Texto comparable: sin espacios de más y en minúsculas. */
internal fun normKey(text: String): String = text.trim().replace(WHITESPACE, " ").lowercase()

private val WHITESPACE = Regex("\\s+")

/** Margen en el que dos avisos con el mismo texto cuentan como el mismo mensaje (la hora puede cambiar al republicar). */
internal const val NEAR_MS = 3_000L

/** True si [a] y [b] son el mismo mensaje visto dos veces. */
internal fun sameMessage(a: StoredMessage, b: StoredMessage): Boolean =
    normKey(a.chat) == normKey(b.chat) && normKey(a.sender) == normKey(b.sender) &&
        normKey(a.text) == normKey(b.text) && kotlin.math.abs(a.at - b.at) <= NEAR_MS

/**
 * Registro puro (sin Android) de mensajes guardados. Seguro entre hilos.
 * Reglas: sin repetidos, se borra lo más viejo que [maxAgeMs] y lo que pase de [maxCount].
 */
class MessageLog(
    val maxAgeMs: Long = DEFAULT_MAX_AGE_MS,
    val maxCount: Int = DEFAULT_MAX_COUNT,
) {
    private val lock = Any()
    private val items = ArrayList<Entry>() // ordenado por hora, el más viejo primero

    /** Mensaje guardado con sus claves normalizadas calculadas una sola vez (y solo si hacen falta). */
    private class Entry(val msg: StoredMessage) {
        val at: Long get() = msg.at
        val chatKey: String by lazy(LazyThreadSafetyMode.NONE) { normKey(msg.chat) }
        val senderKey: String by lazy(LazyThreadSafetyMode.NONE) { normKey(msg.sender) }
        val textKey: String by lazy(LazyThreadSafetyMode.NONE) { normKey(msg.text) }
    }

    /** True si el registro cambió (mensaje nuevo o mensaje editado). */
    fun add(message: StoredMessage, now: Long): Boolean = synchronized(lock) {
        val clean = tidy(message, now) ?: return false
        if (clean.at < now - maxAgeMs) return false
        val entry = Entry(clean)
        // Primero la comparación de hora (barata); las claves solo se miran si la hora encaja.
        if (items.any { kotlin.math.abs(it.at - clean.at) <= NEAR_MS && it.chatKey == entry.chatKey && it.senderKey == entry.senderKey && it.textKey == entry.textKey }) return false
        // Mensaje editado: mismo chat, autor y hora exacta, otro texto.
        val edited = items.indexOfFirst { it.at == clean.at && it.chatKey == entry.chatKey && it.senderKey == entry.senderKey }
        if (edited >= 0) {
            items[edited] = entry
            return true
        }
        var index = items.size
        while (index > 0 && items[index - 1].at > clean.at) index--
        items.add(index, entry)
        prune(now)
        true
    }

    /** Quita lo viejo y lo que sobre. Devuelve cuántos quitó. */
    fun prune(now: Long): Int = synchronized(lock) {
        val before = items.size
        items.removeAll { it.at < now - maxAgeMs }
        while (items.size > maxCount) items.removeAt(0)
        before - items.size
    }

    /** Lo último de [chat] (o de todos) desde [sinceMs], en orden de llegada; como mucho [limit]. */
    fun query(chat: String?, sinceMs: Long?, limit: Int, now: Long): List<StoredMessage> = synchronized(lock) {
        prune(now)
        val wanted = chat?.let(::normKey)
        items.filter { (wanted == null || it.chatKey == wanted) && (sinceMs == null || it.at >= sinceMs) }
            .takeLast(limit.coerceAtLeast(0)).map { it.msg }
    }

    /** Un resumen por chat, el más reciente primero. */
    fun chats(now: Long, lastN: Int = 3): List<ChatSummary> = synchronized(lock) {
        prune(now)
        items.groupBy { it.chatKey }.values.map { entries ->
            val list = entries.map { it.msg }
            val last = list.last()
            ChatSummary(last.chat, last.group, list.size, last.at, list.takeLast(lastN.coerceAtLeast(0)))
        }.sortedByDescending { it.lastAt }
    }

    fun snapshot(now: Long): List<StoredMessage> = synchronized(lock) {
        prune(now)
        items.map { it.msg }
    }

    fun info(now: Long): StoreInfo = synchronized(lock) {
        prune(now)
        StoreInfo(items.size, items.firstOrNull()?.at)
    }

    /** Sustituye todo (al cargar del disco). */
    fun replaceAll(list: List<StoredMessage>, now: Long) = synchronized(lock) {
        items.clear()
        list.sortedBy { it.at }.mapTo(items) { Entry(it) }
        prune(now)
    }

    fun clearAll() = synchronized(lock) { items.clear() }

    private fun tidy(m: StoredMessage, now: Long): StoredMessage? {
        val text = m.text.replace(WHITESPACE, " ").trim().take(MAX_TEXT)
        val sender = m.sender.replace(WHITESPACE, " ").trim().take(MAX_NAME)
        val chat = m.chat.replace(WHITESPACE, " ").trim().take(MAX_NAME)
        if (text.isEmpty() || chat.isEmpty()) return null
        return m.copy(chat = chat, sender = sender.ifEmpty { chat }, text = text, at = if (m.at <= 0) now else m.at)
    }

    companion object {
        const val DEFAULT_MAX_AGE_MS = 7L * 24 * 60 * 60 * 1000
        const val DEFAULT_MAX_COUNT = 500
        const val MAX_TEXT = 400
        const val MAX_NAME = 80
    }
}
