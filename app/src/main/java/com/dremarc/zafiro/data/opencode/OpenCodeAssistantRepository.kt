package com.dremarc.zafiro.data.opencode

import com.dremarc.zafiro.data.linux.AiTool
import com.dremarc.zafiro.data.linux.ProotLinuxEnvironment
import com.dremarc.zafiro.data.linux.SetupState
import com.dremarc.zafiro.domain.model.AppError
import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.domain.model.Attachment
import com.dremarc.zafiro.domain.model.ChatException
import com.dremarc.zafiro.domain.model.ChatMessage
import com.dremarc.zafiro.domain.model.StreamEvent
import com.dremarc.zafiro.domain.repository.AssistantRepository
import com.dremarc.zafiro.i18n.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.io.IOException

/**
 * Chat a través del OpenCode instalado en la Terminal, con las claves de Ajustes → IA y claves → Otras IA.
 * Las claves viajan solo por el entorno del proceso.
 */
class OpenCodeAssistantRepository(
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
        if (!linux.isInstalled(AiTool.OPENCODE)) {
            throw ChatException(
                AppError.Unavailable(tr("OpenCode no está instalado. Instálalo en Terminal → Herramientas de IA.")),
            )
        }
        val model = openCodeModel(settings) ?: throw ChatException(
            AppError.Unavailable(tr("OpenCode necesita una clave. Añade tu clave en Ajustes → IA y claves → Otras IA.")),
        )
        val args = openCodeArgs(model, openCodePrompt(settings, history, userText, attachments))
        val process = try {
            linux.guestProcess(args, secrets = openCodeEnv(settings)).redirectErrorStream(true).start()
        } catch (e: IOException) {
            throw ChatException(AppError.Unknown(e.javaClass.simpleName))
        }
        // Botón de parar: matar el proceso desbloquea la lectura.
        val cancelHandle = currentCoroutineContext()[Job]
            ?.invokeOnCompletion(onCancelling = true) { process.destroy() }
        var lastNoise = ""
        var gotText = false
        try {
            process.outputStream.close()
            process.inputStream.bufferedReader().use { reader ->
                while (true) {
                    val line = reader.readLine() ?: break
                    if (!line.startsWith("{") && line.isNotBlank()) lastNoise = line.take(200)
                    when (val parsed = parseOpenCodeLine(line)) {
                        is OpenCodeLine.Text -> {
                            gotText = true
                            emit(StreamEvent.TextDelta(parsed.text))
                        }
                        is OpenCodeLine.Error -> throw ChatException(AppError.Unknown(parsed.message))
                        OpenCodeLine.Ignored -> Unit
                    }
                }
            }
            if (!gotText) {
                currentCoroutineContext().ensureActive()
                throw ChatException(AppError.Unknown(lastNoise.ifBlank { "OpenCode se cerró sin responder" }))
            }
        } catch (e: IOException) {
            currentCoroutineContext().ensureActive()
            throw ChatException(AppError.Unknown(lastNoise.ifBlank { e.message ?: "error al ejecutar OpenCode" }))
        } finally {
            cancelHandle?.dispose()
            process.destroy()
        }
    }.flowOn(Dispatchers.IO)
}
