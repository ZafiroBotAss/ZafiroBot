package com.dremarc.zafiro.system

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class NotificationInfo(
    val app: String,
    val title: String,
    val text: String,
    val timeMillis: Long,
    val packageName: String = "",
    val category: String? = null,
)

/** Anillo en memoria de las últimas notificaciones; la misma clave sustituye a la anterior. Nunca se guarda en disco. */
class NotificationBuffer(private val capacity: Int = 50) {
    private class Entry(val key: String, val info: NotificationInfo)

    private val entries = ArrayDeque<Entry>()

    @Synchronized
    fun add(key: String, info: NotificationInfo) {
        entries.removeAll { it.key == key }
        entries.addLast(Entry(key, info))
        while (entries.size > capacity) entries.removeFirst()
    }

    @Synchronized
    fun remove(key: String) {
        entries.removeAll { it.key == key }
    }

    /** Las más recientes primero. */
    @Synchronized
    fun snapshot(limit: Int = capacity): List<NotificationInfo> =
        entries.asReversed().take(limit).map { it.info }

    @Synchronized
    fun clear() = entries.clear()
}

/** Criterio de qué notificaciones se guardan. Las de apps sensibles (lista del usuario) nunca. */
object NotificationFilter {
    private val IGNORED_CATEGORIES = setOf("service", "sys", "progress", "transport", "call", "alarm")

    fun accept(
        packageName: String,
        ownPackage: String,
        ongoing: Boolean,
        groupSummary: Boolean,
        category: String?,
        sensitive: Set<String> = emptySet(),
        sensitiveSeeded: Boolean = true,
    ): Boolean = !SensitiveAppsPolicy.shouldIgnoreNotification(packageName, sensitive, sensitiveSeeded) &&
        packageName != ownPackage &&
        packageName != "android" &&
        !ongoing && !groupSummary &&
        category !in IGNORED_CATEGORIES
}

/** Estado compartido entre el servicio de notificaciones y el resto de la app. */
object NotificationStore {
    val buffer = NotificationBuffer()
    private val _connected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _connected.asStateFlow()

    internal fun setConnected(value: Boolean) {
        _connected.value = value
        if (!value) buffer.clear()
    }
}
