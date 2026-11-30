package com.dremarc.zafiro.data.backup

import com.dremarc.zafiro.i18n.tr
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Copia de seguridad en JSON. No incluye claves, sesión de Claude, imágenes ni Linux. */
@Serializable
data class BackupFile(
    val format: String = FORMAT,
    val version: Int = VERSION,
    val conversations: List<BackupConversation> = emptyList(),
    val settings: BackupSettings? = null,
    val city: String? = null,
    val reminders: List<BackupReminder> = emptyList(),
    val dailyEnabled: Boolean = false,
    val dailyHour: Int = 7,
) {
    companion object {
        const val FORMAT = "zafiro-backup"
        const val VERSION = 1
    }
}

@Serializable
data class BackupConversation(val title: String, val messages: List<BackupMessage>)

@Serializable
data class BackupMessage(
    val role: String,
    val text: String,
    val createdAt: Long,
    val sources: List<BackupSource> = emptyList(),
)

@Serializable
data class BackupSource(val title: String, val url: String)

@Serializable
data class BackupSettings(
    val model: String,
    val systemPrompt: String,
    val darkTheme: Boolean,
    val webSearchEnabled: Boolean,
    val freeAiEnabled: Boolean,
)

@Serializable
data class BackupReminder(val text: String, val at: Long)

private val backupJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

internal fun encodeBackup(backup: BackupFile): String = backupJson.encodeToString(backup)

/** Lanza [IllegalArgumentException] con un mensaje en español si el archivo no sirve. */
internal fun decodeBackup(text: String): BackupFile {
    val backup = runCatching { backupJson.decodeFromString<BackupFile>(text) }.getOrNull()
    // `format` tiene valor por defecto, así que además se exige que aparezca en el texto.
    require(backup != null && backup.format == BackupFile.FORMAT && "\"${BackupFile.FORMAT}\"" in text) {
        tr("El archivo no es una copia de Zafiro")
    }
    require(backup.version <= BackupFile.VERSION) { tr("La copia es de una versión más nueva de la app") }
    return backup
}
