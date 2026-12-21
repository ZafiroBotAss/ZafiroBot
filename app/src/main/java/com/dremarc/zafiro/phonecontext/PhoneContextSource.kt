package com.dremarc.zafiro.phonecontext

/** Lo que el chat y la voz necesitan saber del teléfono. */
interface PhoneContextSource {
    suspend fun snapshot(request: String, previous: String = "", toolsActive: Boolean = false): PhoneSnapshot

    /** Respuesta local a "qué pendientes tengo", sin IA. */
    suspend fun pendingAnswer(): String
}
