package com.dremarc.zafiro.data.linux

import kotlinx.coroutines.flow.StateFlow

/** Proceso que la pantalla de terminal debe lanzar en un PTY. */
data class LaunchSpec(
    val executable: String,
    /** argv completo, incluido argv[0]. */
    val args: List<String>,
    /** Entradas "CLAVE=valor". */
    val env: List<String>,
    val cwd: String,
)

sealed interface SetupState {
    data object NotInstalled : SetupState

    /** [progress] entre 0 y 1; null si no se conoce. */
    data class Working(val step: String, val progress: Float?) : SetupState

    data object Ready : SetupState

    data class Failed(val message: String) : SetupState
}

interface LinuxEnvironment {
    val state: StateFlow<SetupState>

    /** Descarga e instala lo que falte. Se puede reintentar. No lanza excepciones: publica [SetupState.Failed]. */
    suspend fun install()

    /** Shell de login dentro de Ubuntu con [secrets] como variables. Válido solo en estado [SetupState.Ready]. */
    fun launchSpec(secrets: Map<String, String> = emptyMap()): LaunchSpec

    fun isInstalled(tool: AiTool): Boolean

    /** Instala [tool] en Ubuntu. Devuelve null si quedó lista, o el mensaje de error. No cambia [state]. */
    suspend fun installTool(tool: AiTool): String?

    fun isTcodeInstalled(): Boolean

    /** Copia T-Code desde los assets a /usr/local/bin de Ubuntu, verificando su SHA-256. Devuelve null si quedó listo, o el error. */
    suspend fun installTcode(): String?
}
