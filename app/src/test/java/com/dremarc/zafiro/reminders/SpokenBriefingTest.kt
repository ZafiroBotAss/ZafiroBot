package com.dremarc.zafiro.reminders

import com.dremarc.zafiro.phonecontext.CalendarEntry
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

class SpokenBriefingTest {
    private val on = ReminderConfig(speakAloud = true)
    private val quietNight = on.copy(quietEnabled = true, quietStartMinute = 22 * 60, quietEndMinute = 7 * 60)

    // --- Cuándo habla ---

    @Test fun offByDefault() {
        assertFalse(ReminderConfig().speakAloud)
        assertEquals(SpeakDecision.OFF, SpeakPolicy.decide(ReminderConfig(), DeviceQuiet(), LocalTime.NOON))
    }

    @Test fun speaksWhenEverythingAllows() =
        assertEquals(SpeakDecision.SPEAK, SpeakPolicy.decide(on, DeviceQuiet(), LocalTime.NOON))

    @Test fun quietHoursSilence() {
        assertEquals(SpeakDecision.QUIET_HOURS, SpeakPolicy.decide(quietNight, DeviceQuiet(), LocalTime.of(23, 30)))
        assertEquals(SpeakDecision.QUIET_HOURS, SpeakPolicy.decide(quietNight, DeviceQuiet(), LocalTime.of(6, 59)))
        assertEquals(SpeakDecision.SPEAK, SpeakPolicy.decide(quietNight, DeviceQuiet(), LocalTime.of(7, 0)))
    }

    @Test fun doNotDisturbSilences() =
        assertEquals(SpeakDecision.DO_NOT_DISTURB, SpeakPolicy.decide(on, DeviceQuiet(doNotDisturb = true), LocalTime.NOON))

    @Test fun silentOrVibrateSilences() =
        assertEquals(SpeakDecision.RINGER_SILENT, SpeakPolicy.decide(on, DeviceQuiet(ringerSilent = true), LocalTime.NOON))

    @Test fun callAlwaysWins() {
        assertEquals(SpeakDecision.IN_CALL, SpeakPolicy.decide(on, DeviceQuiet(inCall = true, doNotDisturb = true), LocalTime.NOON))
        assertEquals(SpeakDecision.IN_CALL, SpeakPolicy.decideOnRequest(DeviceQuiet(inCall = true)))
    }

    @Test fun listenButtonIgnoresSilenceButNotCalls() =
        assertEquals(SpeakDecision.SPEAK, SpeakPolicy.decideOnRequest(DeviceQuiet(doNotDisturb = true, ringerSilent = true)))

    // --- Qué dice ---

    @Test fun oneReminder() = assertEquals("Recordatorio: ta.", SpokenBriefing.reminders(listOf(task("a", sunday))))

    @Test fun severalReminders() =
        assertEquals("Tienes 2 recordatorios: ta, tb.", SpokenBriefing.reminders(listOf(task("a", sunday), task("b", sunday))))

    @Test fun speechHasNoDashesNorLineBreaks() {
        val text = "Buenos días. Tienes 2 pendientes.\nPara hoy:\n- comprar pan a las 18:30\n- llamar a Ana a las 19:00"
        assertEquals(
            "Buenos días. Tienes 2 pendientes. Para hoy: comprar pan a las 18:30. llamar a Ana a las 19:00.",
            SpokenBriefing.forSpeech(text),
        )
    }

    @Test fun agendaListsOnlyTodayStillAhead() {
        val events = listOf(
            CalendarEntry("Desayuno", at(2026, 12, 20, 8), at(2026, 12, 20, 9), false), // ya terminó
            CalendarEntry("Reunión", at(2026, 12, 20, 16), at(2026, 12, 20, 17), false),
            CalendarEntry("Cumpleaños de Ana", utcMidnight(20), utcMidnight(21), true),
            CalendarEntry("Feriado de mañana", utcMidnight(21), utcMidnight(22), true),
            CalendarEntry("Mañana", at(2026, 12, 21, 10), at(2026, 12, 21, 11), false),
        )
        assertEquals(
            "\nAgenda de hoy:\n- Cumpleaños de Ana (todo el día)\n- Reunión a las 16:00",
            SpokenBriefing.agenda(events, sunday, zone),
        )
    }

    private fun utcMidnight(day: Int) =
        java.time.LocalDate.of(2026, 12, day).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()

    @Test fun allDayEventsKeepTheirDayInLima() {
        val lima = java.time.ZoneId.of("America/Lima")
        val morning = java.time.LocalDate.of(2026, 12, 21).atTime(8, 0).atZone(lima).toInstant().toEpochMilli()
        val events = listOf(
            CalendarEntry("Hoy", utcMidnight(21), utcMidnight(22), true),
            CalendarEntry("Mañana", utcMidnight(22), utcMidnight(23), true),
        )
        assertEquals("\nAgenda de hoy:\n- Hoy (todo el día)", SpokenBriefing.agenda(events, morning, lima))
    }

    @Test fun emptyAgendaAddsNothing() = assertEquals("", SpokenBriefing.agenda(emptyList(), sunday, zone))

    // --- Resumen con agenda ---

    private fun service(config: ReminderConfig = ReminderConfig(), tasks: List<PendingTask> = emptyList()): ReminderService {
        val store = InMemoryTaskStore().apply { tasks.forEach { put(it) } }
        val configStore = InMemoryReminderConfigStore(config)
        val scheduler = ReminderScheduler({ sunday }, { zone }, { configStore.load().quiet })
        return ReminderService(store, scheduler, NaturalDateParser({ sunday }, { zone }), { DeliveryChannel(true) }, configStore = configStore)
    }

    @Test fun briefingWithOnlyAgendaStillComes() {
        val events = listOf(CalendarEntry("Reunión", at(2026, 12, 20, 16), at(2026, 12, 20, 17), false))
        val text = service().briefingText(events)!!
        assertTrue(text.startsWith("Buenos días. No tienes pendientes."))
        assertTrue(text.endsWith("- Reunión a las 16:00"))
    }

    @Test fun briefingWithNothingIsSkipped() = assertNull(service().briefingText(emptyList()))

    @Test fun serviceUsesSavedConfig() {
        assertEquals(SpeakDecision.OFF, service().speakDecision(DeviceQuiet()))
        assertEquals(SpeakDecision.SPEAK, service(on).speakDecision(DeviceQuiet()))
        // Domingo 10:00 dentro de un silencio de 9 a 11.
        val quiet = on.copy(quietEnabled = true, quietStartMinute = 9 * 60, quietEndMinute = 11 * 60)
        assertEquals(SpeakDecision.QUIET_HOURS, service(quiet).speakDecision(DeviceQuiet()))
    }
}
