package com.dremarc.zafiro.data.radar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class RadarModelsTest {

    @Test
    fun parsesItemsWrappedInText() {
        val items = parseRadar(
            "Aquí va:\n```json\n[{\"title\":\"Entregar informe\",\"source\":\"Gmail\",\"due\":\"mañana\"}," +
                "{\"detail\":\"sin título\"}]\n```",
        )!!
        assertEquals("Entregar informe", items.single().title)
        assertNull(items.single().due)
    }

    @Test
    fun rejectsAnswerWithoutArray() {
        assertNull(parseRadar("No tengo acceso a Gmail."))
        assertEquals(emptyList<RadarItem>(), parseRadar("[]"))
    }

    @Test
    fun nextAtRollsOverToTomorrow() {
        val now = ZonedDateTime.of(2026, 11, 30, 9, 0, 0, 0, ZoneId.of("America/Lima"))
        assertEquals(30, nextAt(10, now).dayOfMonth)
        assertEquals(12, nextAt(8, now).monthValue)
    }

    @Test
    fun parsesPublicApis() {
        val weather = parseWeather(
            """{"current":{"temperature_2m":27.3,"weather_code":3},
                "daily":{"temperature_2m_max":[28.4],"temperature_2m_min":[19.6],
                "precipitation_probability_max":[null]}}""",
        )
        assertEquals("27 °C, nublado (mín 20 / máx 28)", weather)
        assertEquals("1 USD = S/ 3.470", parseDollar("""{"rates":{"PEN":3.470132}}"""))
        val holiday = parseHoliday("""[{"localName":"Navidad","date":"2026-12-25"}]""")!!
        assertTrue(holiday, holiday.startsWith("Navidad · ") && "25" in holiday && "2026-" !in holiday)
    }
}
