package com.dremarc.zafiro.data.claudecode

import com.dremarc.zafiro.data.linux.ProotLinuxEnvironment
import com.dremarc.zafiro.data.linux.SetupState
import com.dremarc.zafiro.domain.model.AppError
import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.domain.model.Attachment
import com.dremarc.zafiro.domain.model.ChatException
import com.dremarc.zafiro.domain.model.ChatMessage
import com.dremarc.zafiro.domain.model.StreamEvent
import com.dremarc.zafiro.domain.repository.AssistantRepository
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
import com.dremarc.zafiro.data.extensions.ExtensionsData
import com.dremarc.zafiro.data.extensions.chatExtensions
import com.dremarc.zafiro.data.extensions.skillFile
import com.dremarc.zafiro.domain.model.Role
import com.dremarc.zafiro.domain.routing.ResponseMarks

/**
 * Chat a través del Claude Code instalado en la Terminal, con la sesión que inició el usuario.
 * La app solo ejecuta el programa; no lee sus credenciales.
 */
class ClaudeCodeAssistantRepository(
    private val linux: ProotLinuxEnvironment,
    /** Solo el chat las recibe; Radar y WhatsApp nunca. */
    private val extensions: (suspend () -> ExtensionsData)? = null,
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
        // Los datos de Google no van a servidores de terceros, ni en los turnos siguientes.
        val allowed = settings.extensionsEnabled && !settings.googleEnabled &&
            history.none { it.role == Role.ASSISTANT && ResponseMarks.isGoogle(it.text) }
        val data = if (allowed) extensions?.invoke() else null
        val active = data?.let(::chatExtensions)
        val args = claudeArgs(settings, now(), active)
        val builder = if (data == null || active == null) {
            linux.guestProcess(args)
        } else {
            val folder = linux.prepareChatFolder(data.activeSkills.associate { it.name to skillFile(it) })
            linux.guestProcess(args, folder, active.secrets)
        }
        val process = builder.redirectErrorStream(true).start()
        // Botón de parar: matar el proceso desbloquea la lectura.
        val cancelHandle = currentCoroutineContext()[Job]
            ?.invokeOnCompletion(onCancelling = true) { process.destroy() }
        val parser = ClaudeStreamParser()
        // La marca va delante del texto: así queda aunque la respuesta se detenga a medias.
        var mark = active?.mcpConfig != null
        var lastNoise = ""
        try {
            process.outputStream.bufferedWriter().use { it.write(input + "\n") }
            process.inputStream.bufferedReader().use { reader ->
                while (!parser.finished) {
                    val line = reader.readLine() ?: break
                    if (!line.startsWith("{") && line.isNotBlank()) lastNoise = line.take(200)
                    parser.parse(line).forEach { event ->
                        if (mark && event is StreamEvent.TextDelta) {
                            mark = false
                            emit(StreamEvent.TextDelta(ResponseMarks.EXTENSIONS_HEADER))
                        }
                        emit(event)
                    }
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