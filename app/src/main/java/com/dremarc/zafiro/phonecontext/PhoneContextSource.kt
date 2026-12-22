package com.dremarc.zafiro.phonecontext

/** Lo que el chat y la voz necesitan saber del teléfono. */
interface PhoneContextSource {
    suspend fun snapshot(request: String, previous: String = "", toolsActive: Boolean = false): PhoneSnapshot

    /** Respuesta local a "qué pendientes tengo", sin IA. */
    suspend fun pendingAnswer(): String

    /** Nombre que el usuario dio de sí mismo en la memoria; null si no hay o la memoria está apagada. */
    suspend fun userName(): String? = null
}
