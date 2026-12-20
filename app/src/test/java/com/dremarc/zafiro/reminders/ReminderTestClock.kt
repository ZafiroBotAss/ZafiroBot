package com.dremarc.zafiro.reminders

import java.time.LocalDateTime
import java.time.ZoneId

object ReminderTestClock {
    val zone: ZoneId = ZoneId.of("Europe/Madrid")
    val sunday: Long = at(2026, 12, 20, 10, 0)

    fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int = 0): Long =
        LocalDateTime.of(year, month, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    fun task(id: String, dueAt: Long?, repeat: Repeat = Repeat.NONE, status: TaskStatus = TaskStatus.OPEN, createdAt: Long = sunday) =
        PendingTask(id = id, title = "t$id", dueAt = dueAt, repeat = repeat, status = status, createdAt = createdAt)
}
