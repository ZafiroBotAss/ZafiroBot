package com.dremarc.zafiro.voice.local

import com.dremarc.zafiro.i18n.I18n
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.phonecontext.BatteryInfo
import com.dremarc.zafiro.phonecontext.CalendarEntry
import com.dremarc.zafiro.phonecontext.PhoneSnapshotBuilder
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Texto de la respuesta; lo dice la voz y lo muestra el chat. */
data class LocalAnswer(val text: String)

/** Lo que dio la lectura del calendario. «Sin acceso» cubre el interruptor apagado y el permiso negado. */
sealed interface CalendarResult {
    data class Events(val entries: List<CalendarEntry>) : CalendarResult
    data object Unavailable : CalendarResult
}

/** Arma las respuestas. Sin Android: la hora, la batería y el calendario llegan ya leídos. */
object LocalAnswers {
    private const val MAX_LISTED = 5

    fun answer(
        question: LocalQuestion,
        now: ZonedDateTime,
        battery: BatteryInfo?,
        events: CalendarResult?,
        language: String = I18n.language,
    ): String = when (question) {
        LocalQuestion.Time -> time(now)
        LocalQuestion.Date -> tr("Hoy es {0}.", dateText(now.toLocalDate(), language, withYear = false))
        is LocalQuestion.Battery -> battery(question, battery)
        is LocalQuestion.Calendar -> calendar(question.day, now, events, language)
        is LocalQuestion.Math -> math(question.expression, language)
        // Las notas se contestan en LocalAnswerService (necesitan la bóveda).
        is LocalQuestion.Notes -> ""
    }

    // ---- Hora ----

    private class SpokenClock(val oneOClock: Boolean, val text: String)

    private fun spokenClock(hour24: Int, minute: Int): SpokenClock {
        val h12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        val clock = if (minute == 0) "$h12" else "$h12:${minute.toString().padStart(2, '0')}"
        val part = when (hour24) {
            0, in 20..23 -> tr("de la noche")
            in 1..11 -> tr("de la mañana")
            12 -> tr("del mediodía")
            else -> tr("de la tarde")
        }
        return SpokenClock(h12 == 1, "$clock $part")
    }

    private fun time(now: ZonedDateTime): String {
        val c = spokenClock(now.hour, now.minute)
        return if (c.oneOClock) tr("Es la {0}.", c.text) else tr("Son las {0}.", c.text)
    }

    private fun at(label: String, clock: SpokenClock): String =
        if (clock.oneOClock) tr("{0} a la {1}", label, clock.text) else tr("{0} a las {1}", label, clock.text)

    // ---- Fecha ----

    private fun dateText(date: LocalDate, language: String, withYear: Boolean): String {
        val locale = Locale.forLanguageTag(language)
        val pattern = when (language) {
            "es" -> if (withYear) "EEEE d 'de' MMMM 'de' yyyy" else "EEEE d 'de' MMMM"
            "pt" -> if (withYear) "EEEE, d 'de' MMMM 'de' yyyy" else "EEEE, d 'de' MMMM"
            "fr" -> if (withYear) "EEEE d MMMM yyyy" else "EEEE d MMMM"
            else -> if (withYear) "EEEE, MMMM d, yyyy" else "EEEE, MMMM d"
        }
        return date.format(DateTimeFormatter.ofPattern(pattern, locale))
    }

    // ---- Batería ----

    private fun battery(question: LocalQuestion.Battery, info: BatteryInfo?): String = when {
        info == null -> tr("No puedo leer la batería en este momento.")
        info.charging -> tr("Tienes {0}% de batería y está cargando.", info.percent)
        question.asksCharging -> tr("No, no está cargando. Tienes {0}% de batería.", info.percent)
        else -> tr("Tienes {0}% de batería.", info.percent)
    }

    // ---- Cuentas ----

    private fun math(expression: String, language: String): String = when (val r = Calculator.evaluate(expression)) {
        is CalcResult.Value -> tr("El resultado es {0}.", number(r.value, language))
        CalcResult.DivisionByZero -> tr("No se puede dividir entre cero.")
        CalcResult.NegativeRoot -> tr("Esa cuenta no tiene un resultado real.")
        CalcResult.TooBig -> tr("El resultado es demasiado grande para decirlo.")
        null -> tr("No pude hacer esa cuenta.")
    }

    internal fun number(value: BigDecimal, language: String): String {
        val rounded = value.setScale(6, RoundingMode.HALF_UP)
        if (rounded.signum() == 0) return "0"
        val plain = rounded.stripTrailingZeros().toPlainString()
        return if (language == "en") plain else plain.replace('.', ',')
    }

    // ---- Calendario ----

    private class Occurrence(
        val title: String,
        val allDay: Boolean,
        val firstDay: LocalDate,
        val lastDay: LocalDate,
        val beginMillis: Long,
        val endMillis: Long,
        val clock: SpokenClock?,
    ) {
        /** Día desde el que cuenta para quien mira hacia adelante. */
        fun effectiveDay(today: LocalDate): LocalDate = if (firstDay.isBefore(today)) today else firstDay
    }

    private fun occurrence(e: CalendarEntry, now: ZonedDateTime): Occurrence? {
        val title = PhoneSnapshotBuilder.clean(e.title)
        if (title.isEmpty()) return null
        return if (e.allDay) {
            // Android guarda los de todo el día en medianoche UTC, sea cual sea la zona.
            val first = Instant.ofEpochMilli(e.begin).atZone(ZoneOffset.UTC).toLocalDate()
            val endExclusive = Instant.ofEpochMilli(e.end).atZone(ZoneOffset.UTC).toLocalDate()
            val last = if (endExclusive.isAfter(first)) endExclusive.minusDays(1) else first
            Occurrence(title, true, first, last, e.begin, e.end, null)
        } else {
            val begin = Instant.ofEpochMilli(e.begin).atZone(now.zone)
            val last = Instant.ofEpochMilli(maxOf(e.begin, e.end - 1)).atZone(now.zone).toLocalDate()
            Occurrence(title, false, begin.toLocalDate(), last, e.begin, e.end, spokenClock(begin.hour, begin.minute))
        }
    }

    private fun calendar(day: CalendarDay, now: ZonedDateTime, result: CalendarResult?, language: String): String {
        val entries = (result as? CalendarResult.Events)?.entries
            ?: return tr("No puedo ver tu calendario. Actívalo en Ajustes → Privacidad y seguridad → Qué puede ver la IA → Calendario.")
        val today = now.toLocalDate()
        val nowMillis = now.toInstant().toEpochMilli()
        val all = entries.mapNotNull { occurrence(it, now) }

        fun onDay(d: LocalDate) = all
            .filter { !d.isBefore(it.firstDay) && !d.isAfter(it.lastDay) && (it.allDay || d != today || it.endMillis > nowMillis) }
            .sortedWith(compareBy<Occurrence> { !it.allDay }.thenBy { it.beginMillis })

        val upcoming = all
            .filter { if (it.allDay) !it.lastDay.isBefore(today) else it.endMillis > nowMillis }
            .sortedWith(compareBy<Occurrence> { it.effectiveDay(today) }.thenBy { !it.allDay }.thenBy { it.beginMillis })

        fun label(d: LocalDate) = when (d) {
            today -> tr("hoy")
            today.plusDays(1) -> tr("mañana")
            else -> tr("el {0}", dateText(d, language, withYear = false))
        }

        fun whenText(o: Occurrence): String {
            val l = label(o.effectiveDay(today))
            return if (o.clock == null) tr("{0}, todo el día", l) else at(l, o.clock)
        }

        fun item(o: Occurrence): String = if (o.clock == null) tr("{0}, todo el día", o.title) else at(o.title, o.clock)

        return when (day) {
            CalendarDay.TODAY -> dayList(onDay(today), true, ::item)
            CalendarDay.TOMORROW -> dayList(onDay(today.plusDays(1)), false, ::item)
            CalendarDay.NEXT -> upcoming.firstOrNull()
                ?.let { tr("Tu próximo evento es {0}, {1}.", it.title, whenText(it)) }
                ?: tr("No veo eventos próximos en tu calendario.")
            CalendarDay.UPCOMING -> when (upcoming.size) {
                0 -> tr("No veo eventos próximos en tu calendario.")
                1 -> tr("Tu próximo evento es {0}, {1}.", upcoming[0].title, whenText(upcoming[0]))
                else -> tr("Tus próximos eventos: {0}.", upcoming.take(MAX_LISTED).joinToString("; ") { "${it.title}, ${whenText(it)}" } +
                    if (upcoming.size > MAX_LISTED) "; " + tr("y {0} más", upcoming.size - MAX_LISTED) else "")
            }
        }
    }

    private fun dayList(list: List<Occurrence>, today: Boolean, item: (Occurrence) -> String): String = when (list.size) {
        0 -> if (today) tr("Hoy no tienes eventos en el calendario.") else tr("Mañana no tienes eventos en el calendario.")
        1 -> if (today) tr("Hoy tienes un evento: {0}.", item(list[0])) else tr("Mañana tienes un evento: {0}.", item(list[0]))
        else -> {
            val spoken = joinSpoken(list.map(item))
            if (today) tr("Hoy tienes {0} eventos: {1}.", list.size, spoken) else tr("Mañana tienes {0} eventos: {1}.", list.size, spoken)
        }
    }

    private fun joinSpoken(items: List<String>): String {
        val shown = items.take(MAX_LISTED)
        if (items.size > MAX_LISTED) return tr("{0} y {1} más", shown.joinToString(", "), items.size - MAX_LISTED)
        return if (shown.size == 1) shown[0] else tr("{0} y {1}", shown.dropLast(1).joinToString(", "), shown.last())
    }
}
