package com.dremarc.zafiro.data.backup

import com.dremarc.zafiro.i18n.tr
import android.content.Context
import android.net.Uri
import com.dremarc.zafiro.data.radar.RadarController
import com.dremarc.zafiro.domain.model.NewMessage
import com.dremarc.zafiro.domain.model.Role
import com.dremarc.zafiro.domain.model.WebSource
import com.dremarc.zafiro.domain.repository.ConversationRepository
import com.dremarc.zafiro.domain.repository.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException

class BackupManager(
    private val context: Context,
    private val conversations: ConversationRepository,
    private val settings: SettingsRepository,
    private val radar: RadarController,
) {

    suspend fun export(uri: Uri): String = withContext(Dispatchers.IO) {
        val saved = readConversations()
        val current = settings.settings.value
        val data = radar.data.value
        val backup = BackupFile(
            conversations = saved,
            settings = BackupSettings(
                current.model,
                current.systemPrompt,
                current.darkTheme,
                current.webSearchEnabled,
                current.freeAiEnabled,
            ),
            city = data.city,
            reminders = data.reminders.map { BackupReminder(it.text, it.at) },
            dailyEnabled = data.dailyEnabled,
            dailyHour = data.dailyHour,
        )
        // "wt" trunca si el usuario elige sobrescribir un archivo.
        val stream = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException(tr("no se pudo escribir"))
        stream.use { it.write(encodeBackup(backup).toByteArray()) }
        tr("Copia guardada: {0} conversaciones", saved.size)
    }

    /** Añade lo que falta; no borra nada ni toca las claves. */
    suspend fun import(uri: Uri): String = withContext(Dispatchers.IO) {
        val backup = decodeBackup(readText(uri))
        val existing = readConversations().map { it.signature() }.toMutableSet()
        var added = 0
        for (conversation in backup.conversations) {
            if (conversation.messages.isEmpty() || !existing.add(conversation.signature())) continue
            val id = conversations.createConversation(conversation.title)
            for (message in conversation.messages) {
                conversations.addMessage(
                    NewMessage(
                        conversationId = id,
                        role = if (message.role == Role.USER.name) Role.USER else Role.ASSISTANT,
                        text = message.text,
                        createdAt = message.createdAt,
                        sources = message.sources.map { WebSource(it.title, it.url) },
                    ),
                )
            }
            added++
        }

        backup.settings?.let { saved ->
            settings.save(
                settings.settings.value.copy(
                    model = saved.model,
                    systemPrompt = saved.systemPrompt,
                    darkTheme = saved.darkTheme,
                    webSearchEnabled = saved.webSearchEnabled,
                    freeAiEnabled = saved.freeAiEnabled,
                ),
            )
        }

        backup.city?.let { if (it != radar.data.value.city) radar.setCity(it) }
        val known = radar.data.value.reminders.map { it.text to it.at }.toSet()
        val now = System.currentTimeMillis()
        backup.reminders.filter { it.at > now && (it.text to it.at) !in known }
            .forEach { radar.addReminder(it.text, it.at) }
        if (backup.dailyEnabled) radar.setDaily(true, backup.dailyHour.coerceIn(0, 23))
        tr("Copia restaurada: {0} conversaciones nuevas", added)
    }

    private suspend fun readConversations(): List<BackupConversation> =
        conversations.observeConversations().first().map { conversation ->
            BackupConversation(
                conversation.title,
                conversations.getHistory(conversation.id).map { message ->
                    BackupMessage(
                        message.role.name,
                        message.text,
                        message.createdAt,
                        message.sources.map { BackupSource(it.title, it.url) },
                    )
                },
            )
        }

    private fun BackupConversation.signature() = "${messages.firstOrNull()?.createdAt}|${messages.firstOrNull()?.text}"

    private fun readText(uri: Uri): String {
        val stream = context.contentResolver.openInputStream(uri) ?: throw IOException(tr("no se pudo leer"))
        return stream.use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                output.write(buffer, 0, read)
                require(output.size() <= MAX_BYTES) { tr("El archivo es demasiado grande") }
            }
            output.toString(Charsets.UTF_8.name())
        }
    }

    private companion object {
        const val MAX_BYTES = 20 * 1024 * 1024
    }
}
