package com.dremarc.zafiro.data.freeai

import com.dremarc.zafiro.domain.model.ChatProvider
import java.util.concurrent.ConcurrentHashMap

/** Orden de prueba de las claves de cada proveedor: empieza por la última que funcionó. Solo en memoria. */
class KeyRotation {
    private val lastGood = ConcurrentHashMap<ChatProvider, String>()

    /** Las claves rotadas para empezar por la última buena; si no hay o ya no existe, el orden original. */
    fun order(provider: ChatProvider, keys: List<String>): List<String> {
        val start = lastGood[provider]?.let { keys.indexOf(it) } ?: -1
        return if (start <= 0) keys else keys.drop(start) + keys.take(start)
    }

    fun markGood(provider: ChatProvider, key: String) {
        lastGood[provider] = key
    }

    companion object {
        /** Errores que se arreglan con otra clave: no autorizada, sin saldo, prohibida o con límite. */
        fun shouldRotate(httpCode: Int): Boolean = httpCode == 401 || httpCode == 402 || httpCode == 403 || httpCode == 429
    }
}
