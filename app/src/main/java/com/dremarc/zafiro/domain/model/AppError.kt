package com.dremarc.zafiro.domain.model

import com.dremarc.zafiro.i18n.tr

/** Errors the UI can show as a snackbar. Each carries a Spanish user-facing message. */
sealed class AppError(private val template: String, private vararg val args: Any) {
    val userMessage: String get() = tr(template, *args)

    data object MissingApiKey : AppError("Falta la API key. Añádela en Ajustes.")
    data object LinuxMissing : AppError("Instala Linux desde el menú Terminal, o añade una API key en Ajustes.")
    data object ClaudeLogin : AppError("Inicia sesión: abre Terminal y escribe claude.")
    data object InvalidApiKey : AppError("API key no válida. Revísala en Ajustes.")
    data object RateLimited : AppError("Límite de peticiones alcanzado. Espera un momento e inténtalo de nuevo.")
    data object Network : AppError("Sin conexión o la petición ha caducado.")
    /** La IA elegida no se puede usar; [message] ya viene traducido y dice qué hacer. */
    class Unavailable(message: String) : AppError("{0}", message)
    class Server(detail: String) : AppError("Error del servidor: {0}", detail)
    class Unknown(detail: String) : AppError("Error inesperado: {0}", detail)
}

/** Thrown across layer boundaries carrying a typed [AppError]. */
class ChatException(
    val error: AppError,
    /** Código HTTP del fallo, si lo hubo. */
    val httpStatus: Int? = null,
    /** Cabecera Retry-After en segundos, si el servidor la envió. */
    val retryAfterSeconds: Long? = null,
) : Exception(error.userMessage)
