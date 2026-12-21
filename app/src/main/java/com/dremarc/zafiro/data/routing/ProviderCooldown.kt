package com.dremarc.zafiro.data.routing

import com.dremarc.zafiro.domain.model.AppError
import com.dremarc.zafiro.domain.model.ChatException
import com.dremarc.zafiro.domain.model.FreeProvider
import com.dremarc.zafiro.domain.model.FreeProviderSettings
import java.util.concurrent.ConcurrentHashMap

/** Descanso de los proveedores que acaban de fallar, para no esperarlos en cada mensaje. Solo en memoria. */
class ProviderCooldown(private val clock: () -> Long) {
    /** [config] son las claves y el modelo que fallaron: si cambian, el descanso deja de valer. */
    private data class Entry(val until: Long, val config: FreeProviderSettings)

    private val entries = ConcurrentHashMap<FreeProvider, Entry>()

    fun isCooling(provider: FreeProvider, config: FreeProviderSettings): Boolean {
        val entry = entries[provider] ?: return false
        return entry.config == config && clock() < entry.until
    }

    fun failed(provider: FreeProvider, config: FreeProviderSettings, error: ChatException) {
        val duration = durationMs(error) ?: return
        entries[provider] = Entry(clock() + duration, config)
    }

    fun succeeded(provider: FreeProvider) {
        entries.remove(provider)
    }

    /** null: el fallo depende del mensaje (petición no válida, respuesta vacía) y no merece descanso. */
    private fun durationMs(error: ChatException): Long? {
        val status = error.httpStatus
        return when {
            error.error === AppError.InvalidApiKey || status == 401 || status == 402 || status == 403 -> AUTH_MS
            error.error === AppError.RateLimited || status == 429 ->
                error.retryAfterSeconds?.coerceIn(1, MAX_RETRY_AFTER_S)?.times(1000) ?: DEFAULT_MS
            status != null && (status == 408 || status >= 500) -> DEFAULT_MS
            // Corto: sin conexión fallan todos a la vez y deben volver enseguida.
            error.error === AppError.Network -> NETWORK_MS
            else -> null
        }
    }

    internal companion object {
        const val NETWORK_MS = 15_000L
        const val DEFAULT_MS = 60_000L
        const val AUTH_MS = 300_000L
        const val MAX_RETRY_AFTER_S = 3_600L
    }
}
