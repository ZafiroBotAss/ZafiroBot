package com.dremarc.zafiro.voice

/**
 * Decide si una respuesta hablada es privada. Una respuesta privada no va a la voz en la nube
 * salvo que el usuario encienda «Contenido privado en la nube».
 *
 * Una respuesta normal de la IA no es privada por su tipo, pero sí lo es si se armó con datos del
 * teléfono, con notas de Zafiro-Memoria o con un turno anterior que ya los llevaba.
 */
object VoicePrivacy {
    fun speakPrivately(
        commandIsPrivate: Boolean,
        usedPhoneData: Boolean,
        usedLocalNotes: Boolean,
        privateTurnInContext: Boolean,
    ): Boolean = commandIsPrivate || usedPhoneData || usedLocalNotes || privateTurnInContext
}
