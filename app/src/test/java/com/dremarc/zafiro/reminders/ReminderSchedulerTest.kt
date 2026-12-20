package com.dremarc.zafiro.reminders

import com.dremarc.zafiro.reminders.ReminderTestClock.at
import com.dremarc.zafiro.reminders.ReminderTestClock.sunday
import com.dremarc.zafiro.reminders.ReminderTestClock.task
import com.dremarc.zafiro.reminders.ReminderTestClock.zone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class ReminderSchedulerTest {
    private var now = sunday
    private var quiet = QuietHours()
    private fun scheduler(max: Int = 6) = ReminderScheduler({ now }, { zone }, { quiet }, max)

    @Test fun dailyNextOccurrence() =
        assertEquals(at(2026, 12, 21, 8), scheduler().nextAfter(at(2026, 12, 20, 8), Repeat.DAILY))

    @Test fun weeklyNextOccurrence() =
        assertEquals(at(2026, 12, 27, 8), scheduler().nextAfter(at(2026, 12, 20, 8), Repeat.WEEKLY))

    @Test fun weekdaysSkipWeekend() =
        assertEquals(at(2026, 12, 28, 9), scheduler().nextAfter(at(2026, 12, 25, 9), Repeat.WEEKDAYS, after = at(2026, 12, 25, 9)))

    @Test fun missedOccurrencesAreSkipped() =
        assertEquals(at(2026, 12, 21, 8), scheduler().nextAfter(at(2026, 12, 1, 8), Repeat.DAILY))

    @Test fun noRepeatHasNoNext() = assertNull(scheduler().nextAfter(sunday, Repeat.NONE))

    @Test fun keepsWallClockAcrossDaylightSaving() =
        assertEquals(at(2027, 3, 29, 8), scheduler().nextAfter(at(2027, 3, 28, 8), Repeat.DAILY, after = at(2027, 3, 28, 9)))

    @Test fun snoozeMovesTenMinutes() {
        val snoozed = scheduler().snooze(task("a", sunday - 1000))
        assertEquals(TaskStatus.SNOOZED, snoozed.status)
        assertEquals(sunday + 600_000L, snoozed.dueAt)
        assertNull(snoozed.notifiedAt)
    }

    @Test fun completeOneShotIsDone() = assertEquals(TaskStatus.DONE, scheduler().complete(task("a", sunday)).status)

    @Test fun completeRepeatAdvances() {
        val next = scheduler().complete(task("a", at(2026, 12, 20, 9), Repeat.DAILY))
        assertEquals(TaskStatus.OPEN, next.status)
        assertEquals(at(2026, 12, 21, 9), next.dueAt)
    }

    @Test fun firingCapPerTickDefersTheRest() {
        val tasks = (1..9).map { task("$it", sunday - it * 1000L) }
        val batch = scheduler(max = 6).due(tasks)
        assertEquals(6, batch.fire.size)
        assertEquals(3, batch.deferred.size)
        assertEquals("9", batch.fire.first().id)
    }

    @Test fun futureDoneAndNotifiedAreNotDue() {
        val tasks = listOf(
            task("future", sunday + 1000),
            task("done", sunday - 1000, status = TaskStatus.DONE),
            task("fired", sunday - 1000).copy(notifiedAt = sunday - 500),
            task("undated", null),
            task("due", sunday - 1000),
        )
        assertEquals(listOf("due"), scheduler().due(tasks).fire.map { it.id })
    }

    @Test fun quietHoursHoldBackEverything() {
        quiet = QuietHours(true, 9 * 60, 11 * 60)
        val batch = scheduler().due(listOf(task("a", sunday - 1000)))
        assertTrue(batch.fire.isEmpty())
        assertEquals(1, batch.deferred.size)
    }

    @Test fun quietHoursWrapAroundMidnight() {
        val rules = QuietHours(true, 22 * 60, 7 * 60)
        assertTrue(rules.contains(LocalTime.of(23, 30)))
        assertTrue(rules.contains(LocalTime.of(6, 59)))
        assertFalse(rules.contains(LocalTime.of(7, 0)))
        assertFalse(rules.contains(LocalTime.of(12, 0)))
        assertFalse(QuietHours(false, 22 * 60, 7 * 60).contains(LocalTime.of(23, 30)))
    }

    @Test fun nextWakeMovesOutOfQuietHours() {
        quiet = QuietHours(true, 22 * 60, 7 * 60)
        val wake = scheduler().nextWake(listOf(task("a", at(2026, 12, 20, 23, 30))))
        assertEquals(at(2026, 12, 21, 7), wake)
    }

    @Test fun nextWakeEarlyMorningSameDay() {
        quiet = QuietHours(true, 22 * 60, 7 * 60)
        assertEquals(at(2026, 12, 21, 7), scheduler().nextWake(listOf(task("a", at(2026, 12, 21, 3)))))
    }

    @Test fun nextWakeUsesEarliestAndHonoursMinDelay() {
        val tasks = listOf(task("a", at(2026, 12, 20, 12)), task("b", sunday - 5000))
        assertEquals(sunday + 5000, scheduler().nextWake(tasks, 5000))
        assertNull(scheduler().nextWake(listOf(task("x", null))))
    }

    @Test fun briefingTimeIsTodayOrTomorrow() {
        assertEquals(at(2026, 12, 21, 8), scheduler().nextBriefing(8 * 60))
        assertEquals(at(2026, 12, 20, 18), scheduler().nextBriefing(18 * 60))
    }

    @Test fun refusesWithoutDeliveryChannel() {
        assertFalse(scheduler().canCreate(DeliveryChannel(notificationsEnabled = false)))
        assertFalse(scheduler().canCreate(DeliveryChannel(notificationsEnabled = true, channelEnabled = false)))
        assertTrue(scheduler().canCreate(DeliveryChannel(notificationsEnabled = true)))
    }
}
