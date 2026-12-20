package com.dremarc.zafiro.vault

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class NoteTurn(val fromUser: Boolean, val text: String, val at: Long)

object ConversationNote {
    private val dateFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    private val timeFormat = DateTimeFormatter.ofPattern("HH:mm")

    fun shortId(id: String): String = id.filter { it.isLetterOrDigit() }.take(8).ifEmpty { "x" }

    fun fileName(id: String, title: String, startedAt: Long, zone: ZoneId): String =
        "${date(startedAt, zone)} - ${VaultPath.safeFileName(title)} (${shortId(id)}).md"

    fun path(id: String, title: String, startedAt: Long, zone: ZoneId): String =
        "${VaultLayout.HISTORY}/${fileName(id, title, startedAt, zone)}"

    fun matchesId(fileName: String, id: String): Boolean = fileName.endsWith(" (${shortId(id)}).md")

    fun render(id: String, title: String, turns: List<NoteTurn>, zone: ZoneId): String {
        val cleanTitle = title.replace(Regex("\\s+"), " ").trim().ifEmpty { "Sin titulo" }
        val started = turns.firstOrNull()?.at ?: 0L
        val out = StringBuilder()
        out.append("---\n")
        out.append("tags: [zafiro, historial]\n")
        out.append("fecha: ${date(started, zone)}\n")
        out.append("conversacion: ${shortId(id)}\n")
        out.append("titulo: '${cleanTitle.replace("'", "''")}'\n")
        out.append("---\n")
        out.append("# ").append(cleanTitle).append("\n\n")
        out.append("Zafiro · ${date(started, zone)} · `${shortId(id)}`\n")
        for (turn in turns) {
            out.append("\n## ${time(turn.at, zone)} · ${if (turn.fromUser) "Tú" else "Zafiro"}\n\n")
            out.append(turn.text.trim().replace(Regex("(?m)^## "), "\\\\## ")).append('\n')
        }
        return out.toString()
    }

    private fun date(at: Long, zone: ZoneId): String = dateFormat.format(Instant.ofEpochMilli(at).atZone(zone))

    private fun time(at: Long, zone: ZoneId): String = timeFormat.format(Instant.ofEpochMilli(at).atZone(zone))
}
