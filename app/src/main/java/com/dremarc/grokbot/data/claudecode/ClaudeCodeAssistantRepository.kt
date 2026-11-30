package com.dremarc.grokbot.data.claudecode

import com.dremarc.grokbot.data.linux.ProotLinuxEnvironment
import com.dremarc.grokbot.data.linux.SetupState
import com.dremarc.grokbot.domain.model.AppError
import com.dremarc.grokbot.domain.model.AppSettings
import com.dremarc.grokbot.domain.model.Attachment
import com.dremarc.grokbot.domain.model.ChatException
import com.dremarc.grokbot.domain.model.ChatMessage
import com.dremarc.grokbot.domain.model.StreamEvent
import com.dremarc.grokbot.domain.repository.AssistantRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.io.IOException
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Chat a través del Claude Code instalado en la Terminal, con la sesión que inició el usuario.
 * La app solo ejecuta el programa; no lee sus credenciales.
 */
class ClaudeCodeAssistantRepository(
    private val linux: ProotLinuxEnvironment,
) : AssistantRepository {

    @OptIn(kotlinx.coroutines.InternalCoroutinesApi::class)
    override fun streamReply(
        settings: AppSettings,
        history: List<ChatMessage>,
        userText: String,
        attachments: List<Attachment>,
    ): Flow<StreamEvent> = flow {
        if (linux.state.value != SetupState.Ready) throw ChatException(AppError.LinuxMissing)

        val input = claudeInput(settings, history, userText, attachments)
        val process = linux.guestProcess(claudeArgs(settings, now())).redirectErrorStream(true).start()
        // Botón de parar: matar el proceso desbloquea la lectura.
        val cancelHandle = currentCoroutineContext()[Job]
            ?.invokeOnCompletion(onCancelling = true) { process.destroy() }
        val parser = ClaudeStreamParser()
        var lastNoise = ""
        try {
            process.outputStream.bufferedWriter().use { it.write(input + "\n") }
            process.inputStream.bufferedReader().use { reader ->
                while (!parser.finished) {
                    val line = reader.readLine() ?: break
                    if (!line.startsWith("{") && line.isNotBlank()) lastNoise = line.take(200)
                    parser.parse(line).forEach { emit(it) }
                }
            }
            if (!parser.finished) {
                currentCoroutineContext().ensureActive()
                throw ChatException(AppError.Unknown(lastNoise.ifBlank { "Claude Code se cerró sin responder" }))
            }
        } catch (e: IOException) {
            currentCoroutineContext().ensureActive()
            throw ChatException(AppError.Unknown(lastNoise.ifBlank { e.message ?: "error al ejecutar Claude Code" }))
        } finally {
            cancelHandle?.dispose()
            process.destroy()
        }
    }.flowOn(Dispatchers.IO)
}

private fun now(): String =
    ZonedDateTime.now().format(DateTimeFormatter.ofPattern("EEEE yyyy-MM-dd HH:mm VV", Locale("es")))

/** Con API key se usa la API; sin ella, o para leer Google, Claude Code. */
class SwitchingAssistantRepository(
    private val api: AssistantRepository,
    private val claudeCode: AssistantRepository,
) : AssistantRepository {
    override fun streamReply(
        settings: AppSettings,
        history: List<ChatMessage>,
        userText: String,
        attachments: List<Attachment>,
    ): Flow<StreamEvent> = (if (settings.apiKey.isBlank() || settings.googleEnabled) claudeCode else api)
        .streamReply(settings, history, userText, attachments)
}
