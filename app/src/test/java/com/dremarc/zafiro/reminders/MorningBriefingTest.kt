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
import java.time.LocalDate
import java.time.ZoneOffset

class MorningBriefingTest {
    private fun event(title: String, startHour: Int, endHour: Int, day: Int = 20, allDay: Boolean = false) =
        BriefingEvent(title, at(2026, 12, day, startHour), at(2026, 12, day, endHour), allDay)

    private fun utcMidnight(day: Int) = LocalDate.of(2026, 12, day).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    private fun allDay(title: String, from: Int, to: Int) = BriefingEvent(title, utcMidnight(from), utcMidnight(to), allDay = true)

    @Test fun allDayEventsUseTheirUtcDateInAnyZone() {
        val lima = java.time.ZoneId.of("America/Lima")
        val morning = LocalDate.of(2026, 12, 21).atTime(8, 0).atZone(lima).toInstant().toEpochMilli()
        val events = listOf(allDay("Hoy", 21, 22), allDay("Mañana", 22, 23))
        assertEquals(listOf("Hoy"), MorningBriefing.today(events, morning, lima).map { it.title })
    }

    @Test fun nothingToSayGivesNull() {
        assertNull(MorningBriefing.build(emptyList(), sunday, zone))
        assertNull(MorningBriefing.build(listOf(task("a", null, status = TaskStatus.DONE)), sunday, zone))
    }

    @Test fun tasksOnlyKeepsTheUsualLists() {
        val text = MorningBriefing.build(listOf(task("a", null)), sunday, zone)!!
        assertEquals(listOf("Buenos días.", "Tienes 1 pendiente.", "Sin fecha:", "- ta"), text.lines())
    }

    @Test fun agendaAloneIsEnough() {
        val text = MorningBriefing.build(emptyList(), sunday, zone, BriefingExtras(listOf(event("Dentista", 16, 17))))!!
        assertEquals(listOf("Buenos días.", "En tu agenda hoy:", "- Dentista a las 16:00", "No tienes pendientes."), text.lines())
    }

    @Test fun weatherGoesAfterTheGreeting() {
        val text = MorningBriefing.build(listOf(task("a", null)), sunday, zone, BriefingExtras(weather = "22 °C, nublado"))!!
        assertEquals("Clima: 22 °C, nublado", text.lines()[1])
    }

    @Test fun onlyTodaysEventsThatHaveNotEnded() {
        val events = listOf(
            event("Ya pasó", 8, 9),
            event("Mañana", 9, 10, day = 21),
            event("Cena", 20, 21),
            allDay("Feriado", 20, 21),
            allDay("Ayer", 19, 20),
        )
        val today = MorningBriefing.today(events, sunday, zone)
        assertEquals(listOf("Feriado", "Cena"), today.map { it.title })
        val text = MorningBriefing.build(emptyList(), sunday, zone, BriefingExtras(events))!!
        assertTrue(text.contains("- Feriado (todo el día)"))
        assertFalse(text.contains("Ya pasó"))
    }

    @Test fun longAgendaIsCut() {
        val events = (11..18).map { event("E$it", it, it + 1) }
        val text = MorningBriefing.build(emptyList(), sunday, zone, BriefingExtras(events))!!
        assertTrue(text.contains("y 3 más."))
    }
}
