package com.dremarc.zafiro.voice.local

import com.dremarc.zafiro.i18n.I18n
import com.dremarc.zafiro.phonecontext.BatteryInfo
import com.dremarc.zafiro.phonecontext.CalendarEntry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

class LocalAnswersTest {
    private val zone = ZoneId.of("America/Lima")

    @Before
    @After
    fun reset() = I18n.use(I18n.BASE, emptyMap())

    /** Martes 5 de enero de 2027. */
    private fun at(h: Int, m: Int = 0, day: Int = 5) = ZonedDateTime.of(2027, 1, day, h, m, 0, 0, zone)
    private fun ms(h: Int, m: Int = 0, day: Int = 5) = at(h, m, day).toInstant().toEpochMilli()
    private fun utcDay(day: Int) = LocalDate.of(2027, 1, day).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    private fun timed(title: String, h: Int, m: Int = 0, day: Int = 5) = CalendarEntry(title, ms(h, m, day), ms(h + 1, m, day), false)
    private fun allDay(title: String, firstDay: Int, lastDay: Int = firstDay) =
        CalendarEntry(title, utcDay(firstDay), utcDay(lastDay + 1), true)

    private fun say(q: LocalQuestion, now: ZonedDateTime = at(15, 25), battery: BatteryInfo? = null, events: CalendarResult? = null) =
        LocalAnswers.answer(q, now, battery, events, "es")

    private fun cal(day: CalendarDay, vararg e: CalendarEntry, now: ZonedDateTime = at(15, 25)) =
        say(LocalQuestion.Calendar(day), now, events = CalendarResult.Events(e.toList()))

    @Test
    fun timeOfDay() {
        assertEquals("Son las 3:25 de la tarde.", say(LocalQuestion.Time))
        assertEquals("Son las 9:05 de la mañana.", say(LocalQuestion.Time, at(9, 5)))
        assertEquals("Es la 1 de la tarde.", say(LocalQuestion.Time, at(13)))
        assertEquals("Es la 1:05 de la mañana.", say(LocalQuestion.Time, at(1, 5)))
        assertEquals("Son las 12:30 del mediodía.", say(LocalQuestion.Time, at(12, 30)))
        assertEquals("Son las 12:10 de la noche.", say(LocalQuestion.Time, at(0, 10)))
        assertEquals("Son las 10:45 de la noche.", say(LocalQuestion.Time, at(22, 45)))
    }

    @Test
    fun date() {
        assertEquals("Hoy es martes 5 de enero.", say(LocalQuestion.Date))
    }

    @Test
    fun battery() {
        assertEquals("Tienes 80% de batería.", say(LocalQuestion.Battery(), battery = BatteryInfo(80, false)))
        assertEquals("Tienes 55% de batería y está cargando.", say(LocalQuestion.Battery(), battery = BatteryInfo(55, true)))
        assertEquals("Tienes 55% de batería y está cargando.", say(LocalQuestion.Battery(true), battery = BatteryInfo(55, true)))
        assertEquals("No, no está cargando. Tienes 80% de batería.", say(LocalQuestion.Battery(true), battery = BatteryInfo(80, false)))
        assertEquals("No puedo leer la batería en este momento.", say(LocalQuestion.Battery()))
    }

    @Test
    fun math() {
        assertEquals("El resultado es 60.", say(LocalQuestion.Math("15 por 4")))
        assertEquals("El resultado es 2,5.", say(LocalQuestion.Math("10 entre 4")))
        assertEquals("El resultado es 2.5.", LocalAnswers.answer(LocalQuestion.Math("10 entre 4"), at(10), null, null, "en"))
        assertEquals("No se puede dividir entre cero.", say(LocalQuestion.Math("5 entre 0")))
        assertEquals("El resultado es demasiado grande para decirlo.", say(LocalQuestion.Math("10 ^ 30")))
    }

    @Test
    fun calendarOffOrDenied() {
        val expected = "No puedo ver tu calendario. Actívalo en Ajustes → Privacidad y seguridad → Qué puede ver la IA → Calendario."
        assertEquals(expected, say(LocalQuestion.Calendar(CalendarDay.TODAY), events = CalendarResult.Unavailable))
        assertEquals(expected, say(LocalQuestion.Calendar(CalendarDay.NEXT), events = null))
    }

    @Test
    fun calendarToday() {
        assertEquals("Hoy no tienes eventos en el calendario.", cal(CalendarDay.TODAY))
        assertEquals("Hoy tienes un evento: Dentista a las 4:30 de la tarde.", cal(CalendarDay.TODAY, timed("Dentista", 16, 30)))
        // Uno que ya terminó no cuenta.
        assertEquals("Hoy no tienes eventos en el calendario.", cal(CalendarDay.TODAY, timed("Desayuno", 9)))
        assertEquals(
            "Hoy tienes 3 eventos: Cumple de Ana, todo el día, Yoga a las 5 de la tarde y Cena a las 8:30 de la noche.",
            cal(CalendarDay.TODAY, timed("Cena", 20, 30), timed("Yoga", 17), allDay("Cumple de Ana", 5)),
        )
        val many = cal(CalendarDay.TODAY, *(16..22).map { timed("E$it", it) }.toTypedArray())
        assertTrue(many, many.startsWith("Hoy tienes 7 eventos: "))
        assertTrue(many, many.endsWith(" y 2 más."))
    }

    @Test
    fun calendarTomorrow() {
        assertEquals("Mañana no tienes eventos en el calendario.", cal(CalendarDay.TOMORROW, timed("Yoga", 17)))
        assertEquals("Mañana tienes un evento: Almuerzo a la 1 de la tarde.", cal(CalendarDay.TOMORROW, timed("Almuerzo", 13, day = 6)))
        // Todo el día se guarda en medianoche UTC: en Lima no debe colarse en hoy.
        assertEquals("Hoy no tienes eventos en el calendario.", cal(CalendarDay.TODAY, allDay("Feriado", 6)))
        assertEquals("Mañana tienes un evento: Feriado, todo el día.", cal(CalendarDay.TOMORROW, allDay("Feriado", 6)))
    }

    @Test
    fun calendarNextAndUpcoming() {
        assertEquals("No veo eventos próximos en tu calendario.", cal(CalendarDay.NEXT))
        assertEquals("Tu próximo evento es Yoga, hoy a las 5 de la tarde.", cal(CalendarDay.NEXT, timed("Reunión", 10, day = 7), timed("Yoga", 17)))
        assertEquals("Tu próximo evento es Reunión, el jueves 7 de enero a las 10 de la mañana.", cal(CalendarDay.NEXT, timed("Reunión", 10, day = 7)))
        assertEquals("Tu próximo evento es Cita, mañana a las 8 de la mañana.", cal(CalendarDay.NEXT, timed("Cita", 8, day = 6)))
        assertEquals("Tu próximo evento es Viaje, hoy, todo el día.", cal(CalendarDay.NEXT, allDay("Viaje", 4, 5)))
        assertEquals(
            "Tus próximos eventos: Yoga, hoy a las 5 de la tarde; Reunión, el jueves 7 de enero a las 10 de la mañana.",
            cal(CalendarDay.UPCOMING, timed("Reunión", 10, day = 7), timed("Yoga", 17)),
        )
        assertEquals("Tu próximo evento es Yoga, hoy a las 5 de la tarde.", cal(CalendarDay.UPCOMING, timed("Yoga", 17)))
    }
}
