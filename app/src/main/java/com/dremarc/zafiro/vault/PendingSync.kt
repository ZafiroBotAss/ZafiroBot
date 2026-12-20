package com.dremarc.zafiro.vault

import java.time.ZoneId

data class AppTask(val id: String, val fields: TaskFields)

interface PendingPort {
    fun all(): List<AppTask>
    fun get(id: String): AppTask?
    suspend fun create(fields: TaskFields): String?
    fun edit(id: String, fields: TaskFields): Boolean
    fun delete(id: String)
}

data class PendingSyncOutcome(
    val text: String,
    val changed: Boolean,
    val snapshots: Map<String, TaskFields>,
    val created: Int,
    val updatedInApp: Int,
    val deletedInApp: Int,
)

object PendingSync {
    fun normalize(fields: TaskFields): TaskFields =
        fields.copy(title = fields.title.trim(), dueAt = PendingNotes.minute(fields.dueAt))

    suspend fun sync(
        fileText: String?,
        fileModifiedAt: Long,
        appChangedAt: Long,
        port: PendingPort,
        snapshots: Map<String, TaskFields>,
        zone: ZoneId,
    ): PendingSyncOutcome {
        val lines = PendingNotes.parse(fileText.orEmpty(), zone)
        val app = port.all().associateBy { it.id }
        val fileHasContent = !fileText.isNullOrBlank()
        val result = ArrayList<PendingLine>()
        val newSnapshots = LinkedHashMap<String, TaskFields>()
        val seen = HashSet<String>()
        var created = 0
        var updated = 0
        var deleted = 0

        fun adopt(line: PendingLine.Task, id: String): PendingLine {
            val current = port.get(id) ?: return line
            val fields = normalize(current.fields)
            newSnapshots[id] = fields
            seen += id
            return PendingLine.Task(PendingNotes.render(line.indent, id, fields, zone), line.indent, id, fields)
        }

        suspend fun adoptNew(line: PendingLine.Task, fields: TaskFields) {
            val newId = if (fields.done) null else port.create(fields)
            if (newId == null) {
                result += line
            } else {
                created++
                result += adopt(line, newId)
            }
        }

        for (line in lines) {
            if (line !is PendingLine.Task || line.fields.title.isEmpty()) {
                result += line
                continue
            }
            val fields = normalize(line.fields)
            val id = line.id
            val appTask = id?.let { app[it] }
            when {
                id == null -> adoptNew(line, fields)
                appTask == null -> if (snapshots[id] == fields) deleted++ else adoptNew(line, fields)
                else -> {
                    val current = normalize(appTask.fields)
                    val snapshot = snapshots[id]
                    val fileWins = when {
                        fields == current -> null
                        snapshot == null -> fileModifiedAt > appChangedAt
                        fields != snapshot && current == snapshot -> true
                        fields == snapshot && current != snapshot -> false
                        else -> fileModifiedAt >= appChangedAt
                    }
                    when (fileWins) {
                        null -> {
                            newSnapshots[id] = current
                            seen += id
                            result += line
                        }
                        true -> {
                            port.edit(id, fields)
                            updated++
                            result += adopt(line, id)
                        }
                        false -> {
                            newSnapshots[id] = current
                            seen += id
                            result += PendingLine.Task(PendingNotes.render(line.indent, id, current, zone), line.indent, id, current)
                        }
                    }
                }
            }
        }

        for ((id, task) in app) {
            if (id in seen) continue
            val fields = normalize(task.fields)
            if (snapshots[id] == fields && fileHasContent) {
                port.delete(id)
                deleted++
                continue
            }
            if (fields.done) continue
            newSnapshots[id] = fields
            result += PendingLine.Task(PendingNotes.render("", id, fields, zone), "", id, fields)
        }

        val body = PendingNotes.serialize(result)
        val text = when {
            result.isEmpty() -> PendingNotes.HEADER
            fileHasContent -> body
            else -> PendingNotes.HEADER + "\n" + body
        }
        return PendingSyncOutcome(text, text != fileText, newSnapshots, created, updated, deleted)
    }
}
