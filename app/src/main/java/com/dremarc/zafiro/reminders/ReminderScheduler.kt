package com.dremarc.zafiro.reminders

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

data class QuietHours(
    val enabled: Boolean = false,
    val startMinute: Int = 22 * 60,
    val endMinute: Int = 7 * 60,
) {
    fun contains(time: LocalTime): Boolean {
        if (!enabled || startMinute == endMinute) return false
        val minute = time.hour * 60 + time.minute
        return if (startMinute < endMinute) minute in startMinute until endMinute
        else minute >= startMinute || minute < endMinute
    }

    fun endAfter(at: ZonedDateTime): ZonedDateTime {
        val minute = at.hour * 60 + at.minute
        val wraps = startMinute > endMinute
        val day = if (wraps && minute >= startMinute) at.toLocalDate().plusDays(1) else at.toLocalDate()
        return day.atTime(endMinute / 60, endMinute % 60).atZone(at.zone)
    }
}

data class DeliveryChannel(val notificationsEnabled: Boolean, val channelEnabled: Boolean = true) {
    val available: Boolean get() = notificationsEnabled && channelEnabled
}

data class DueBatch(val fire: List<PendingTask>, val deferred: List<PendingTask>)

class ReminderScheduler(
    private val clock: () -> Long = System::currentTimeMillis,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    private val quiet: () -> QuietHours = { QuietHours() },
    val maxFiringsPerTick: Int = 6,
) {
    fun now(): Long = clock()

    fun zoneId(): ZoneId = zone()

    fun canCreate(channel: DeliveryChannel): Boolean = channel.available

    fun nextAfter(dueAt: Long, repeat: Repeat, after: Long = clock()): Long? {
        if (repeat == Repeat.NONE) return null
        val z = zone()
        var local = Instant.ofEpochMilli(dueAt).atZone(z).toLocalDateTime()
        for (i in 0 until MAX_STEPS) {
            local = step(local, repeat)
            val millis = local.atZone(z).toInstant().toEpochMilli()
            if (millis > after) return millis
        }
        return null
    }

    fun snooze(task: PendingTask, minutes: Int = SNOOZE_MINUTES): PendingTask =
        task.copy(status = TaskStatus.SNOOZED, dueAt = clock() + minutes * 60_000L, notifiedAt = null)

    fun complete(task: PendingTask): PendingTask {
        if (task.repeat == Repeat.NONE) return task.copy(status = TaskStatus.DONE, notifiedAt = null)
        val base = task.dueAt ?: clock()
        val next = nextAfter(base, task.repeat)
        return if (next == null) task.copy(status = TaskStatus.DONE, notifiedAt = null)
        else task.copy(status = TaskStatus.OPEN, dueAt = next, notifiedAt = null)
    }

    fun afterFiring(task: PendingTask): PendingTask {
        if (task.repeat == Repeat.NONE) return task.copy(notifiedAt = clock())
        val next = task.dueAt?.let { nextAfter(it, task.repeat) }
        return if (next == null) task.copy(notifiedAt = clock())
        else task.copy(status = TaskStatus.OPEN, dueAt = next, notifiedAt = null)
    }

    fun due(tasks: List<PendingTask>): DueBatch {
        val now = clock()
        val pending = tasks
            .filter { isWaiting(it) && it.dueAt!! <= now }
            .sortedBy { it.dueAt }
        if (quiet().contains(Instant.ofEpochMilli(now).atZone(zone()).toLocalTime())) {
            return DueBatch(emptyList(), pending)
        }
        val cap = maxFiringsPerTick.coerceAtLeast(1)
        return DueBatch(pending.take(cap), pending.drop(cap))
    }

    fun nextWake(tasks: List<PendingTask>, minDelayMillis: Long = 0): Long? {
        val earliest = tasks.filter(::isWaiting).minOfOrNull { it.dueAt!! } ?: return null
        val now = clock()
        return deferForQuiet(maxOf(earliest, now + minDelayMillis))
    }

    fun nextBriefing(minuteOfDay: Int): Long {
        val z = zone()
        val now = ZonedDateTime.ofInstant(Instant.ofEpochMilli(clock()), z)
        var target = now.toLocalDate().atTime(minuteOfDay / 60, minuteOfDay % 60).atZone(z)
        if (!target.toInstant().isAfter(now.toInstant())) {
            target = now.toLocalDate().plusDays(1).atTime(minuteOfDay / 60, minuteOfDay % 60).atZone(z)
        }
        return deferForQuiet(target.toInstant().toEpochMilli())
    }

    fun deferForQuiet(millis: Long): Long {
        val at = Instant.ofEpochMilli(millis).atZone(zone())
        val rules = quiet()
        return if (rules.contains(at.toLocalTime())) rules.endAfter(at).toInstant().toEpochMilli() else millis
    }

    private fun isWaiting(task: PendingTask): Boolean {
        val due = task.dueAt ?: return false
        return task.isActive && (task.notifiedAt == null || task.notifiedAt < due)
    }

    private fun step(from: LocalDateTime, repeat: Repeat): LocalDateTime = when (repeat) {
        Repeat.DAILY -> from.plusDays(1)
        Repeat.WEEKLY -> from.plusWeeks(1)
        Repeat.WEEKDAYS -> {
            var next = from.plusDays(1)
            while (next.dayOfWeek == DayOfWeek.SATURDAY || next.dayOfWeek == DayOfWeek.SUNDAY) next = next.plusDays(1)
            next
        }
        Repeat.NONE -> from
    }

    companion object {
        const val SNOOZE_MINUTES = 10
        private const val MAX_STEPS = 5000
    }
}
