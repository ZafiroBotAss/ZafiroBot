package com.dremarc.zafiro.reminders

import com.dremarc.zafiro.reminders.ReminderTestClock.at
import com.dremarc.zafiro.reminders.ReminderTestClock.sunday
import com.dremarc.zafiro.reminders.ReminderTestClock.zone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NaturalDateParserTest {
    private val parser = NaturalDateParser(clock = { sunday }, zone = { zone })

    private fun parse(text: String) = parser.parse(text)

    @Test fun tomorrowAtNine() {
        val r = parse("llamar al médico mañana a las 9")
        assertEquals("llamar al médico", r.text)
        assertEquals(at(2026, 12, 21, 9), r.dueAt)
        assertEquals(Repeat.NONE, r.repeat)
    }

    @Test fun inTwoHours() {
        val r = parse("comprar pan en 2 horas")
        assertEquals("comprar pan", r.text)
        assertEquals(sunday + 2 * 3_600_000L, r.dueAt)
    }

    @Test fun inHalfAnHour() = assertEquals(sunday + 30 * 60_000L, parse("sacar la ropa en media hora").dueAt)

    @Test fun inThreeDaysKeepsClockTime() = assertEquals(at(2026, 12, 23, 10), parse("renovar el seguro en 3 días").dueAt)

    @Test fun onFriday() {
        val r = parse("reunión el viernes")
        assertEquals("reunión", r.text)
        assertEquals(at(2026, 12, 25, 9), r.dueAt)
    }

    @Test fun nextFridayWithTime() = assertEquals(at(2026, 12, 25, 17, 30), parse("cena el próximo viernes a las 17:30").dueAt)

    @Test fun everyDayAtEight() {
        val r = parse("tomar la pastilla todos los días a las 8")
        assertEquals("tomar la pastilla", r.text)
        assertEquals(Repeat.DAILY, r.repeat)
        assertEquals(at(2026, 12, 21, 8), r.dueAt)
    }

    @Test fun everyDayLaterToday() = assertEquals(at(2026, 12, 20, 21), parse("estirar cada día a las 21").dueAt)

    @Test fun todayAtEighteenThirty() {
        val r = parse("pagar la luz hoy a las 18:30")
        assertEquals("pagar la luz", r.text)
        assertEquals(at(2026, 12, 20, 18, 30), r.dueAt)
    }

    @Test fun todayPastTimeStaysInThePast() = assertEquals(at(2026, 12, 20, 8), parse("hoy a las 8 revisar").dueAt)

    @Test fun noDate() {
        val r = parse("comprar leche")
        assertEquals("comprar leche", r.text)
        assertNull(r.dueAt)
        assertEquals(Repeat.NONE, r.repeat)
    }

    @Test fun tomorrowAfternoonDefault() = assertEquals(at(2026, 12, 21, 17), parse("estudiar mañana por la tarde").dueAt)

    @Test fun dayAfterTomorrowThreePm() {
        val r = parse("dentista pasado mañana a las 3 de la tarde")
        assertEquals("dentista", r.text)
        assertEquals(at(2026, 12, 22, 15), r.dueAt)
    }

    @Test fun halfPastFiveEvening() = assertEquals(at(2026, 12, 20, 17, 30), parse("merendar a las 5 y media de la tarde").dueAt)

    @Test fun nineAtNightIsTwentyOne() = assertEquals(at(2026, 12, 20, 21), parse("apagar luces a las 9 de la noche").dueAt)

    @Test fun everyMonday() {
        val r = parse("yoga todos los lunes a las 7")
        assertEquals(Repeat.WEEKLY, r.repeat)
        assertEquals(at(2026, 12, 21, 7), r.dueAt)
        assertEquals("yoga", r.text)
    }

    @Test fun weekdays() {
        val r = parse("revisar correo de lunes a viernes a las 9")
        assertEquals(Repeat.WEEKDAYS, r.repeat)
        assertEquals("revisar correo", r.text)
        assertEquals(at(2026, 12, 21, 9), r.dueAt)
    }

    @Test fun explicitDate() {
        val r = parse("ir al gimnasio el 25 de diciembre a las 10")
        assertEquals("ir al gimnasio", r.text)
        assertEquals(at(2026, 12, 25, 10), r.dueAt)
    }

    @Test fun pastMonthDateRollsToNextYear() = assertEquals(at(2027, 3, 5, 9), parse("cumpleaños el 5 de marzo").dueAt)

    @Test fun morningWordIsNotTomorrow() = assertEquals(at(2026, 12, 21, 7), parse("correr mañana a las 7 de la mañana").dueAt)

    @Test fun thisEveningNeedsNoDay() = assertEquals(at(2026, 12, 20, 21), parse("leer esta noche").dueAt)
}
