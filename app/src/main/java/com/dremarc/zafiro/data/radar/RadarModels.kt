package com.dremarc.zafiro.data.radar

import java.time.format.DateTimeFormatter
import java.time.LocalDate
import com.dremarc.zafiro.i18n.I18n
import com.dremarc.zafiro.i18n.tr
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** Pendiente detectado en los datos de Google. [due] en formato `yyyy-MM-ddTHH:mm`. */
@Serializable
data class RadarItem(
    val title: String,
    val detail: String = "",
    val source: String = "",
    val due: String? = null,
)

@Serializable
data class Reminder(val id: String, val text: String, val at: Long)

/** Resumen del día obtenido de APIs públicas, sin gastar el plan de Claude. */
@Serializable
data class Briefing(
    val city: String,
    val weather: String? = null,
    val dollar: String? = null,
    val holiday: String? = null,
    val updatedAt: Long = 0,
)

@Serializable
data class RadarData(
    val city: String = "Lima",
    val briefing: Briefing? = null,
    val items: List<RadarItem> = emptyList(),
    val itemsAt: Long = 0,
    val reminders: List<Reminder> = emptyList(),
    val dailyEnabled: Boolean = false,
    val dailyHour: Int = 7,
)

/** Extrae el arreglo JSON de la respuesta del modelo, aunque venga con texto alrededor. */
internal fun parseRadar(answer: String): List<RadarItem>? {
    val start = answer.indexOf('[')
    val end = answer.lastIndexOf(']')
    if (start < 0 || end <= start) return null
    val array = runCatching { Json.parseToJsonElement(answer.substring(start, end + 1)) as JsonArray }
        .getOrNull() ?: return null
    return array.filterIsInstance<JsonObject>().mapNotNull { item ->
        val title = item.text("title")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        RadarItem(
            title = title.take(120),
            detail = item.text("detail").orEmpty().take(300),
            source = item.text("source").orEmpty().take(30),
            due = item.text("due")?.takeIf { dueMillis(it) != null },
        )
    }.take(MAX_ITEMS)
}

internal fun dueMillis(due: String, zone: ZoneId = ZoneId.systemDefault()): Long? =
    runCatching { LocalDateTime.parse(due).atZone(zone).toInstant().toEpochMilli() }.getOrNull()

/** Próxima vez que el reloj marque [hour]:00. */
internal fun nextAt(hour: Int, now: ZonedDateTime): ZonedDateTime {
    val today = now.toLocalDate().atTime(hour, 0).atZone(now.zone)
    return if (today.isAfter(now)) today else today.plusDays(1)
}

internal fun weatherText(code: Int): String = when (code) {
    0 -> tr("despejado")
    1, 2 -> tr("parcialmente nublado")
    3 -> tr("nublado")
    45, 48 -> tr("niebla")
    in 51..57 -> tr("llovizna")
    in 61..67, in 80..82 -> tr("lluvia")
    in 71..77, 85, 86 -> tr("nieve")
    in 95..99 -> tr("tormenta")
    else -> tr("variable")
}

/** Respuesta de api.open-meteo.com/v1/forecast. */
internal fun parseWeather(json: String): String {
    val root = Json.parseToJsonElement(json).jsonObject
    val current = root.getValue("current").jsonObject
    val daily = root.getValue("daily").jsonObject
    fun first(key: String): Double? = daily[key]?.jsonArray?.firstOrNull().number()
    val now = current["temperature_2m"].number()?.let { Math.round(it) }
    val code = current["weather_code"].number()?.toInt() ?: -1
    val min = first("temperature_2m_min")?.let { Math.round(it) }
    val max = first("temperature_2m_max")?.let { Math.round(it) }
    val rain = first("precipitation_probability_max")?.toInt()
    return tr("{0} °C, {1} (mín {2} / máx {3})", now, weatherText(code), min, max) +
        (rain?.let { tr(" · lluvia {0} %", it) } ?: "")
}

/** Respuesta de open.er-api.com/v6/latest/USD. */
internal fun parseDollar(json: String): String {
    val rates = Json.parseToJsonElement(json).jsonObject.getValue("rates").jsonObject
    val pen = requireNotNull(rates["PEN"].number())
    return "1 USD = S/ %.3f".format(java.util.Locale.US, pen)
}

/** Respuesta de date.nager.at/api/v3/NextPublicHolidays/PE. */
internal fun parseHoliday(json: String): String? {
    val next = Json.parseToJsonElement(json).jsonArray.firstOrNull() as? JsonObject ?: return null
    val date = next.text("date")
    val shown = runCatching {
        LocalDate.parse(date).format(DateTimeFormatter.ofPattern("EEE d MMM", java.util.Locale(I18n.language)))
    }.getOrDefault(date)
    return "${next.text("localName")} · $shown"
}

private const val MAX_ITEMS = 8

private fun JsonElement?.number(): Double? = (this as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull()

private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
