package com.dremarc.zafiro.system

/**
 * Zafiro puede leer y dejar escrito un mensaje de WhatsApp, pero nunca pulsa Enviar allí:
 * el dueño lo envía él mismo. Esta regla la decide el código, no el modelo ni una confirmación.
 */
object WhatsAppSendPolicy {
    val PACKAGES: Set<String> = setOf("com.whatsapp", "com.whatsapp.w4b")

    fun isWhatsApp(packageName: String?): Boolean =
        packageName?.trim()?.lowercase() in PACKAGES

    /** true solo si Zafiro puede pulsar Enviar en esa app tras el sí del usuario. Nunca en WhatsApp. */
    fun mayPressSend(packageName: String?): Boolean = !isWhatsApp(packageName)
}
