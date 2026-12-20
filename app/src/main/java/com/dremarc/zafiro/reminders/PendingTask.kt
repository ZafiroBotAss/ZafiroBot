package com.dremarc.zafiro.reminders

import kotlinx.serialization.Serializable

@Serializable
enum class Repeat { NONE, DAILY, WEEKLY, WEEKDAYS }

@Serializable
enum class TaskStatus { OPEN, DONE, SNOOZED }

@Serializable
data class PendingTask(
    val id: String,
    val title: String,
    val notes: String = "",
    val dueAt: Long? = null,
    val repeat: Repeat = Repeat.NONE,
    val status: TaskStatus = TaskStatus.OPEN,
    val createdAt: Long,
    val notifiedAt: Long? = null,
) {
    val isActive: Boolean get() = status != TaskStatus.DONE
}
