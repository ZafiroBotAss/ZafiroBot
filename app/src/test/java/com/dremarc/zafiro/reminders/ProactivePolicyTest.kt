package com.dremarc.zafiro.reminders

import com.dremarc.zafiro.phonecontext.CalendarEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class ProactivePolicyTest {
    private val zone = ZoneId.of("America/Lima")
    private fun at(h: Int, m: Int = 0) = LocalDateTime.of(2026, 12, 22, h, m).atZone(zone).toInstant().toEpochMilli()
    private val on = ReminderConfig(nudgeEvents = true, nudgeOverdue = true)
    private val clase = CalendarEntry("Clase de física", at(10, 0), at(11, 0), false)
    private fun task(title: String, due: Long?) = PendingTask(id = title, title = title, dueAt = due, createdAt = 0)

    @Test
    fun offByDefault() {
        val config = ReminderConfig()
        assertNull(ProactivePolicy.decide(at(9, 40), zone, config, listOf(clase), listOf(task("a", at(7))), emptyMap()))
        assertNull(ProactivePolicy.nextCheck(at(9, 40), config, listOf(clase), emptyList(), emptyMap()))
    }

    @Test
    fun eventStartingSoonIsAnnouncedOnce() {
        val nudge = ProactivePolicy.decide(at(9, 40), zone, on.copy(nudgeOverdue = false), listOf(clase), emptyList(), emptyMap())!!
        assertEquals(NudgeKind.EVENT_SOON, nudge.kind)
        assertEquals("«Clase de física» empieza en 20 minutos.", nudge.text)
        val again = ProactivePolicy.decide(at(9, 45), zone, on, listOf(clase), emptyList(), mapOf(nudge.key to at(9, 40)))
        assertNull(again)
    }

    @Test
    fun notTooEarlyAndNotForAllDayOrPastEvents() {
        assertNull(ProactivePolicy.decide(at(9, 0), zone, on, listOf(clase), emptyList(), emptyMap()))
        val allDay = CalendarEntry("Feriado", at(0), at(23, 59), true)
        assertNull(ProactivePolicy.decide(at(9, 50), zone, on, listOf(allDay), emptyList(), emptyMap()))
        assertNull(ProactivePolicy.decide(at(10, 5), zone, on, listOf(clase), emptyList(), emptyMap()))
    }

    @Test
    fun quietHoursSilenceEverything() {
        val quiet = on.copy(quietEnabled = true, quietStartMinute = 22 * 60, quietEndMinute = 10 * 60 + 30)
        assertNull(ProactivePolicy.decide(at(9, 40), zone, quiet, listOf(clase), listOf(task("a", at(7))), emptyMap()))
    }

    @Test
    fun overdueTasksWithCooldown() {
        val tasks = listOf(task("Pagar luz", at(7)), task("Llamar", at(6)), task("Futuro", at(20)), task("Sin hora", null))
        val nudge = ProactivePolicy.decide(at(12), zone, on, emptyList(), tasks, emptyMap())!!
        assertEquals("Tienes 2 pendientes vencidos.", nudge.text)
        assertNull(ProactivePolicy.decide(at(14), zone, on, emptyList(), tasks, mapOf(ProactivePolicy.OVERDUE_KEY to at(12))))
        assertTrue(ProactivePolicy.decide(at(16, 1), zone, on, emptyList(), tasks, mapOf(ProactivePolicy.OVERDUE_KEY to at(12))) != null)
        // Recién vencido: se da una hora de margen.
        assertNull(ProactivePolicy.decide(at(7, 30), zone, on, emptyList(), listOf(task("x", at(7))), emptyMap()))
        val one = ProactivePolicy.decide(at(12), zone, on, emptyList(), listOf(task("Pagar luz", at(7))), emptyMap())!!
        assertEquals("Tienes un pendiente vencido: Pagar luz.", one.text)
    }

    @Test
    fun doneTasksAreNotOverdue() {
        val done = task("Hecho", at(7)).copy(status = TaskStatus.DONE)
        assertNull(ProactivePolicy.decide(at(12), zone, on, emptyList(), listOf(done), emptyMap()))
    }

    @Test
    fun eventsComeBeforeOverdueAndTwoEventsWaitTheirGap() {
        val other = CalendarEntry("Reunión", at(10, 5), at(11), false)
        val first = ProactivePolicy.decide(at(9, 40), zone, on, listOf(clase, other), listOf(task("a", at(7))), emptyMap())!!
        assertEquals(NudgeKind.EVENT_SOON, first.kind)
        val last = mapOf(first.key to at(9, 40))
        assertNull(ProactivePolicy.decide(at(9, 45), zone, on.copy(nudgeOverdue = false), listOf(clase, other), emptyList(), last))
        assertEquals("«Reunión» empieza en 15 minutos.", ProactivePolicy.decide(at(9, 50), zone, on, listOf(clase, other), emptyList(), last)!!.text)
    }

    @Test
    fun nextCheckWakesOnlyWhenNeeded() {
        val config = on.copy(nudgeOverdue = false)
        assertEquals(at(9, 40), ProactivePolicy.nextCheck(at(8), config, listOf(clase), emptyList(), emptyMap()))
        // Sin eventos: una revisión barata cada 3 horas por si cambió el calendario.
        assertEquals(at(11), ProactivePolicy.nextCheck(at(8), config, emptyList(), emptyList(), emptyMap()))
        // Nunca antes de un minuto.
        assertEquals(at(9, 51), ProactivePolicy.nextCheck(at(9, 50), config, listOf(clase), emptyList(), emptyMap()))
        val overdue = ProactivePolicy.nextCheck(at(12), on.copy(nudgeEvents = false), emptyList(), listOf(task("a", at(7))), mapOf(ProactivePolicy.OVERDUE_KEY to at(11)))
        assertEquals(at(15), overdue)
    }

    @Test
    fun nextCheckBacksOffWithoutNotifications() {
        val tasks = listOf(task("a", at(7)))
        assertEquals(at(12, 1), ProactivePolicy.nextCheck(at(12), on, emptyList(), tasks, emptyMap()))
        assertEquals(at(12, 15), ProactivePolicy.nextCheck(at(12), on, emptyList(), tasks, emptyMap(), deliveryAvailable = false))
        assertNull(ProactivePolicy.nextCheck(at(12), ReminderConfig(), emptyList(), tasks, emptyMap(), deliveryAvailable = false))
    }

    @Test
    fun eventJustAfterMidnightIsInsideTheWindow() {
        val now = at(23, 55)
        val late = CalendarEntry("Vuelo", now + 15 * 60_000L, now + 3 * 3_600_000L, false)
        val (from, to) = ProactivePolicy.eventWindow(now)
        assertEquals(now, from)
        assertTrue(late.begin in from..to)
        assertTrue(to >= now + 24 * 3_600_000L)
        val nudge = ProactivePolicy.decide(now, zone, on.copy(nudgeOverdue = false), listOf(late), emptyList(), emptyMap())
        assertEquals("«Vuelo» empieza en 15 minutos.", nudge?.text)
    }

    @Test
    fun pruneKeepsOnlyTheLastDay() {
        val now = at(12)
        val kept = ProactivePolicy.prune(mapOf("old" to now - 25 * 3_600_000L, "new" to now - 1_000), now)
        assertEquals(setOf("new"), kept.keys)
    }
}
