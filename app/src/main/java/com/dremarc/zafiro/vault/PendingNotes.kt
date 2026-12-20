package com.dremarc.zafiro.vault

import com.dremarc.zafiro.reminders.Repeat
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@kotlinx.serialization.Serializable
data class TaskFields(
    val title: String,
    val dueAt: Long?,
    val repeat: Repeat,
    val done: Boolean,
)

sealed interface PendingLine {
    val raw: String

    data class Other(override val raw: String) : PendingLine

    data class Task(
        override val raw: String,
        val indent: String,
        val id: String?,
        val fields: TaskFields,
    ) : PendingLine
}

object PendingNotes {
    const val HEADER = "# Pendientes\n\nZafiro mantiene estas líneas. Puedes editarlas o añadir las tuyas con el formato `- [ ] texto ⏰ AAAA-MM-DD HH:mm`.\n"

    private val dateTime = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
    private val taskLine = Regex("^(\\s*)- \\[([ xX])\\]\\s?(.*)$")
    private val idComment = Regex("\\s*<!--\\s*zid:([A-Za-z0-9\\-_]+)\\s*-->")
    private val due = Regex("\\s*⏰\\s*(\\d{4}-\\d{2}-\\d{2})(?:[ T](\\d{2}:\\d{2}))?")
    private val repeatMark = Regex("\\s*🔁\\s*every\\s+(day|week|weekday)\\b", RegexOption.IGNORE_CASE)
    private val fence = Regex("^\\s*(```|~~~)")

    fun parse(text: String, zone: ZoneId): List<PendingLine> {
        if (text.isEmpty()) return emptyList()
        var inFence = false
        val lines = text.split("\n").let { if (it.last().isEmpty()) it.dropLast(1) else it }
        return lines.map { line ->
            if (fence.containsMatchIn(line)) inFence = !inFence
            if (inFence) PendingLine.Other(line) else parseLine(line, zone)
        }
    }

    fun parseLine(line: String, zone: ZoneId): PendingLine {
        val match = taskLine.find(line.trimEnd('\r')) ?: return PendingLine.Other(line)
        val (indent, mark, rest) = match.destructured
        val id = idComment.find(rest)?.groupValues?.get(1)
        var body = idComment.replace(rest, "")
        var dueAt: Long? = null
        due.find(body)?.let { m ->
            val date = m.groupValues[1]
            val time = m.groupValues[2].ifEmpty { "09:00" }
            dueAt = runCatching { LocalDateTime.parse("$date $time", dateTime).atZone(zone).toInstant().toEpochMilli() }.getOrNull()
            if (dueAt != null) body = body.removeRange(m.range)
        }
        var repeat = Repeat.NONE
        repeatMark.find(body)?.let { m ->
            repeat = when (m.groupValues[1].lowercase()) {
                "day" -> Repeat.DAILY
                "week" -> Repeat.WEEKLY
                else -> Repeat.WEEKDAYS
            }
            body = body.removeRange(m.range)
        }
        val title = body.trim()
        return PendingLine.Task(line, indent, id, TaskFields(title, dueAt, if (dueAt == null) Repeat.NONE else repeat, mark != " "))
    }

    fun render(indent: String, id: String?, fields: TaskFields, zone: ZoneId): String {
        val out = StringBuilder(indent).append("- [").append(if (fields.done) 'x' else ' ').append("] ").append(fields.title)
        if (fields.dueAt != null) {
            if (fields.repeat != Repeat.NONE) out.append(" 🔁 every ").append(repeatWord(fields.repeat))
            out.append(" ⏰ ").append(dateTime.format(Instant.ofEpochMilli(fields.dueAt).atZone(zone)))
        }
        if (id != null) out.append(" <!--zid:").append(id).append("-->")
        return out.toString()
    }

    fun serialize(lines: List<PendingLine>): String =
        if (lines.isEmpty()) "" else lines.joinToString("\n") { it.raw } + "\n"

    fun minute(at: Long?): Long? = at?.let { it / 60_000 * 60_000 }

    private fun repeatWord(repeat: Repeat): String = when (repeat) {
        Repeat.DAILY -> "day"
        Repeat.WEEKLY -> "week"
        else -> "weekday"
    }
}
