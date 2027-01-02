package com.dremarc.zafiro.data.backup

import com.dremarc.zafiro.domain.model.Role
import com.dremarc.zafiro.domain.routing.ResponseMarks
import com.dremarc.zafiro.i18n.tr
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream
import java.io.ByteArrayOutputStream
import java.io.FilterInputStream
import java.io.InputStream
import java.io.OutputStream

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

@OptIn(ExperimentalSerializationApi::class)
internal fun writeBackup(backup: BackupFile, output: OutputStream) = backupJson.encodeToStream(backup, output)

internal fun encodeBackup(backup: BackupFile): String =
    ByteArrayOutputStream().also { writeBackup(backup, it) }.toString(Charsets.UTF_8.name())

/** Lanza [IllegalArgumentException] con un mensaje en español si el archivo no sirve. */
@OptIn(ExperimentalSerializationApi::class)
internal fun readBackup(input: InputStream): BackupFile {
    // `format` tiene valor por defecto, así que además se exige que aparezca en el texto.
    val marked = MarkerInputStream(input, "\"${BackupFile.FORMAT}\"".toByteArray())
    val backup = try {
        backupJson.decodeFromStream<BackupFile>(marked)
    } catch (e: SerializationException) {
        null
    } catch (e: OutOfMemoryError) {
        throw IllegalArgumentException(tr("El archivo es demasiado grande"))
    }
    require(backup != null && backup.format == BackupFile.FORMAT && marked.found) {
        tr("El archivo no es una copia de Zafiro")
    }
    require(backup.version <= BackupFile.VERSION) { tr("La copia es de una versión más nueva de la app") }
    return backup
}

/**
 * Las respuestas de la IA del teléfono que leyeron mensajes de WhatsApp guardados (marca [ResponseMarks.WHATSAPP])
 * no entran en la copia: se exportan como «…». Los mensajes guardados en sí no tienen campo en [BackupFile].
 */
internal fun withoutWhatsAppData(conversations: List<BackupConversation>): List<BackupConversation> =
    conversations.map { c ->
        c.copy(messages = c.messages.map { m ->
            if (m.role == Role.ASSISTANT.name && m.text.contains(ResponseMarks.WHATSAPP.trim())) m.copy(text = "…", sources = emptyList()) else m
        })
    }

internal fun decodeBackup(text: String): BackupFile = readBackup(text.byteInputStream())

private class MarkerInputStream(input: InputStream, private val marker: ByteArray) : FilterInputStream(input) {
    private var matched = 0
    var found = false
        private set

    override fun read(): Int = super.read().also { if (it >= 0) scan(it.toByte()) }

    override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { count ->
        for (i in off until off + count) scan(b[i])
    }

    private fun scan(byte: Byte) {
        if (found) return
        matched = if (byte == marker[matched]) matched + 1 else if (byte == marker[0]) 1 else 0
        found = matched == marker.size
    }
}
