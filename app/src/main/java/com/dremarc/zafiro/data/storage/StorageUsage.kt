package com.dremarc.zafiro.data.storage

import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption

/** Qué pasa si se borra: decide si la interfaz ofrece botón y qué aviso lleva. */
enum class StorageRisk {
    /** Se regenera solo (caché, temporales). */
    SAFE_CACHE,

    /** Se puede volver a bajar o generar, pero cuesta datos o tiempo. */
    REDOWNLOADABLE,

    /** Datos del usuario (chats, notas, recordatorios, WhatsApp): solo se muestra el tamaño. */
    USER_DATA,
}

/**
 * Algo que ocupa espacio. [label] y [note] ya vienen redactados (y traducidos) para la pantalla.
 * [keepRoots]: al borrar se vacía el contenido pero la carpeta se queda (otras clases la crean una sola vez).
 */
data class StorageItem(
    val id: String,
    val label: String,
    val paths: List<File>,
    val deletable: Boolean,
    val risk: StorageRisk,
    val note: String = "",
    val keepRoots: Boolean = false,
)

data class StorageEntry(val item: StorageItem, val bytes: Long)

object StorageUsage {
    /** No sigue enlaces simbólicos: Ubuntu tiene muchos y algunos apuntan fuera de la app. */
    fun sizeOf(file: File): Long {
        val path = file.toPath()
        if (Files.isSymbolicLink(path)) return 0
        if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) return 0
        if (!file.isDirectory) return file.length()
        return file.listFiles()?.sumOf(::sizeOf) ?: 0
    }

    /** Mide cada elemento una sola vez (no se repite un mismo camino) y los ordena de mayor a menor. */
    fun measure(items: List<StorageItem>): List<StorageEntry> {
        val cache = HashMap<String, Long>()
        fun cached(file: File) = cache.getOrPut(file.absolutePath) { sizeOf(file) }
        return items.map { item -> StorageEntry(item, item.paths.distinctBy { it.absolutePath }.sumOf(::cached)) }
            .sortedByDescending { it.bytes }
    }
}
