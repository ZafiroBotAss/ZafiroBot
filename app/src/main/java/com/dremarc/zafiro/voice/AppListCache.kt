package com.dremarc.zafiro.voice

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Lista que cuesta calcular (las apps instaladas: PackageManager + una etiqueta por app puede tardar segundos):
 * se guarda [ttlMs] milisegundos, se puede invalidar (app instalada o quitada) y SIEMPRE se calcula en el
 * despachador que se le da, nunca en el hilo de quien la pide. Sin Android, para probarla.
 */
internal class AppListCache<T>(
    private val ttlMs: Long,
    private val now: () -> Long,
) {
    private val lock = Any()
    private val loading = Mutex()
    private var value: List<T>? = null
    private var stamp = 0L
    private var generation = 0

    /** La lista guardada si sigue fresca; null si no hay o caducó. No calcula nada. */
    fun fresh(): List<T>? = synchronized(lock) {
        val current = value ?: return null
        val age = now() - stamp
        if (age in 0 until ttlMs) current else null
    }

    fun invalidate() {
        synchronized(lock) {
            value = null
            generation++
        }
    }

    /** Fresca si la hay; si no, la calcula con [load] en [dispatcher] (una sola vez aunque la pidan varios a la vez). */
    suspend fun get(dispatcher: CoroutineDispatcher, load: () -> List<T>): List<T> {
        fresh()?.let { return it }
        return loading.withLock {
            fresh()?.let { return it }
            val started = synchronized(lock) { generation }
            val loaded = withContext(dispatcher) { load() }
            // Si se invalidó mientras se calculaba, este resultado ya puede estar viejo: se usa pero no se guarda.
            synchronized(lock) {
                if (generation == started) {
                    value = loaded
                    stamp = now()
                }
            }
            loaded
        }
    }
}
