package com.dremarc.zafiro.reminders

import com.dremarc.zafiro.reminders.ReminderTestClock.at
import com.dremarc.zafiro.reminders.ReminderTestClock.sunday
import com.dremarc.zafiro.reminders.ReminderTestClock.task
import com.dremarc.zafiro.reminders.ReminderTestClock.zone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyBriefingTest {
    @Test fun emptyBriefing() =
        assertEquals("Buenos días. No tienes pendientes.", DailyBriefing.build(emptyList(), sunday, zone))

    @Test fun doneTasksDoNotCount() =
        assertEquals(
            "Buenos días. No tienes pendientes.",
            DailyBriefing.build(listOf(task("a", sunday, status = TaskStatus.DONE)), sunday, zone),
        )

    @Test fun singularHeader() =
        assertTrue(DailyBriefing.build(listOf(task("a", null)), sunday, zone).startsWith("Buenos días. Tienes 1 pendiente."))

    @Test fun groupsOverdueTodayAndUndated() {
        val tasks = listOf(
            task("1", at(2026, 12, 18, 9)),
            task("2", at(2026, 12, 20, 18, 30)),
            task("3", null),
            task("4", at(2026, 12, 22, 9)),
        )
        val text = DailyBriefing.build(tasks, sunday, zone)
        assertEquals(
            listOf(
                "Buenos días. Tienes 3 pendientes.",
                "Vencidos:",
                "- t1 (desde el 18/12)",
                "Para hoy:",
                "- t2 a las 18:30",
                "Sin fecha:",
                "- t3",
            ),
            text.lines(),
        )
        assertFalse(text.contains("t4"))
    }

    @Test fun longSectionsAreTruncated() {
        val tasks = (1..8).map { task("$it", null, createdAt = it.toLong()) }
        val lines = DailyBriefing.build(tasks, sunday, zone).lines()
        assertEquals("y 3 más.", lines.last())
        assertEquals(1 + 1 + 5 + 1, lines.size)
    }

    @Test fun summaryHasNoGreeting() =
        assertEquals("Tienes 1 pendiente.\nSin fecha:\n- ta", DailyBriefing.summary(listOf(task("a", null)), sunday, zone))
}
