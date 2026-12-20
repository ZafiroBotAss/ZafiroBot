package com.dremarc.zafiro.reminders

import com.dremarc.zafiro.voice.fold
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

data class ParsedReminder(val text: String, val dueAt: Long?, val repeat: Repeat = Repeat.NONE)

class NaturalDateParser(
    private val clock: () -> Long = System::currentTimeMillis,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) {
    fun parse(input: String): ParsedReminder {
        val masked = Masked(input)
        val z = zone()
        val now = ZonedDateTime.ofInstant(Instant.ofEpochMilli(clock()), z)
        val today = now.toLocalDate()

        var repeat = Repeat.NONE
        var weekday: DayOfWeek? = null
        var skipToday = false

        if (masked.find(WEEKDAYS_REPEAT) != null) {
            repeat = Repeat.WEEKDAYS
        } else {
            val weeklyDay = masked.find(WEEKLY_DAY)
            if (weeklyDay != null) {
                repeat = Repeat.WEEKLY
                weekday = WEEKDAY_NAMES.getValue(weeklyDay.groupValues[1])
            } else if (masked.find(WEEKLY) != null) {
                repeat = Repeat.WEEKLY
            } else if (masked.find(DAILY) != null) {
                repeat = Repeat.DAILY
            }
        }

        val relative = masked.find(RELATIVE) { amount(it.groupValues[1]) != null }
        var time: LocalTime? = null
        var period: LocalTime? = null
        var periodIsToday = false

        val prefixed = masked.find(TIME) { resolveTime(it) != null }
        if (prefixed != null) time = resolveTime(prefixed)
        if (time == null) {
            val bare = masked.find(TIME_BARE) { validClock(it.groupValues[1].toInt(), it.groupValues[2].toInt()) }
            if (bare != null) time = LocalTime.of(bare.groupValues[1].toInt(), bare.groupValues[2].toInt())
        }
        if (time == null) {
            val special = masked.find(SPECIAL_TIME)
            if (special != null) time = if (special.groupValues[1].startsWith("medianoche")) LocalTime.MIDNIGHT else LocalTime.NOON
        }
        val periodMatch = masked.find(PERIOD)
        if (periodMatch != null) {
            period = PERIOD_DEFAULTS.getValue(periodMatch.groupValues[2])
            periodIsToday = periodMatch.groupValues[1] == "esta"
        }

        var dayDate: LocalDate? = null
        if (masked.find(AFTER_TOMORROW) != null) dayDate = today.plusDays(2)
        else if (masked.find(TOMORROW) != null) dayDate = today.plusDays(1)
        else if (masked.find(TODAY) != null) dayDate = today
        else {
            val dated = masked.find(MONTH_DATE) { monthDate(it, today) != null }
            if (dated != null) dayDate = monthDate(dated, today)
        }
        if (dayDate == null && weekday == null) {
            val named = masked.find(WEEKDAY)
            if (named != null) {
                weekday = WEEKDAY_NAMES.getValue(named.groupValues[2])
                skipToday = named.groupValues[1].isNotEmpty()
            }
        }

        val effectiveTime = time ?: period
        val hasRepeatDay = repeat != Repeat.NONE
        val dueAt: Long? = when {
            relative != null -> relativeDue(relative, now, time)
            dayDate != null -> dayDate.atTime(effectiveTime ?: DEFAULT_TIME).atZone(z).toInstant().toEpochMilli()
            weekday != null -> weekdayDue(weekday, skipToday, effectiveTime ?: DEFAULT_TIME, now, z)
            effectiveTime != null || hasRepeatDay || periodIsToday -> {
                val at = effectiveTime ?: DEFAULT_TIME
                var candidate = today.atTime(at).atZone(z)
                if (!candidate.isAfter(now)) {
                    candidate = candidate.plusDays(if (repeat == Repeat.WEEKLY) 7 else 1)
                }
                if (repeat == Repeat.WEEKDAYS) {
                    while (candidate.dayOfWeek == DayOfWeek.SATURDAY || candidate.dayOfWeek == DayOfWeek.SUNDAY) {
                        candidate = candidate.plusDays(1)
                    }
                }
                candidate.toInstant().toEpochMilli()
            }
            else -> null
        }

        return ParsedReminder(masked.remainder(), dueAt, repeat)
    }

    private fun relativeDue(match: MatchResult, now: ZonedDateTime, time: LocalTime?): Long {
        val quantity = amount(match.groupValues[1])!!
        val unit = match.groupValues[2]
        return when {
            unit.startsWith("min") -> now.plusMinutes(quantity.toLong())
            unit.startsWith("h") -> now.plusMinutes((quantity * 60).toLong())
            else -> {
                val days = if (unit.startsWith("sem")) quantity * 7 else quantity
                val date = now.toLocalDate().plusDays(days.toLong())
                date.atTime(time ?: now.toLocalTime().withSecond(0).withNano(0)).atZone(now.zone)
            }
        }.toInstant().toEpochMilli()
    }

    private fun weekdayDue(target: DayOfWeek, skipToday: Boolean, time: LocalTime, now: ZonedDateTime, z: ZoneId): Long {
        for (offset in 0..7) {
            if (offset == 0 && skipToday) continue
            val date = now.toLocalDate().plusDays(offset.toLong())
            if (date.dayOfWeek != target) continue
            val candidate = date.atTime(time).atZone(z)
            if (candidate.isAfter(now)) return candidate.toInstant().toEpochMilli()
        }
        return now.toLocalDate().plusDays(7).atTime(time).atZone(z).toInstant().toEpochMilli()
    }

    private fun monthDate(match: MatchResult, today: LocalDate): LocalDate? {
        val day = match.groupValues[1].toInt()
        val month = MONTHS[match.groupValues[2]] ?: return null
        val year = today.year
        val thisYear = runCatching { LocalDate.of(year, month, day) }.getOrNull() ?: return null
        return if (thisYear.isBefore(today)) runCatching { LocalDate.of(year + 1, month, day) }.getOrNull() else thisYear
    }

    private fun amount(word: String): Double? = word.toIntOrNull()?.toDouble() ?: NUMBER_WORDS[word]

    private fun validClock(hour: Int, minute: Int) = hour in 0..23 && minute in 0..59

    private fun resolveTime(match: MatchResult): LocalTime? {
        val hourText = match.groupValues[1]
        var hour = hourText.toIntOrNull() ?: if (hourText == "una") 1 else return null
        var minute = match.groupValues[2].toIntOrNull() ?: 0
        when (match.groupValues[3]) {
            "y media" -> minute = 30
            "y cuarto" -> minute = 15
            "menos cuarto" -> {
                minute = 45
                hour = (hour + 23) % 24
            }
        }
        val marker = match.groupValues[4].ifEmpty { match.groupValues[5] }
        val evening = marker in EVENING_MARKERS
        val morning = marker in MORNING_MARKERS
        if (evening && hour in 1..11) hour += 12
        else if (evening && hour == 12 && marker.contains("noche")) hour = 0
        else if (morning && hour == 12) hour = 0
        return if (validClock(hour, minute)) LocalTime.of(hour, minute) else null
    }

    private class Masked(private val original: String) {
        private val text = StringBuilder(fold(original))
        private val ranges = mutableListOf<IntRange>()

        fun find(regex: Regex, accept: (MatchResult) -> Boolean = { true }): MatchResult? {
            var from = 0
            while (from <= text.length) {
                val match = regex.find(text.toString(), from) ?: return null
                if (accept(match)) {
                    for (i in match.range) text.setCharAt(i, ' ')
                    ranges += match.range
                    return match
                }
                from = match.range.first + 1
            }
            return null
        }

        fun remainder(): String {
            val keep = BooleanArray(original.length) { true }
            ranges.forEach { range -> for (i in range) keep[i] = false }
            val joined = buildString {
                original.forEachIndexed { i, c -> append(if (keep[i]) c else ' ') }
            }
            val words = joined.split(Regex("\\s+"))
                .map { it.trim { ch -> ch in ",.;:!?¿¡" } }
                .filter { it.isNotEmpty() }
                .toMutableList()
            while (words.isNotEmpty() && fold(words.first()) in LEADING) words.removeAt(0)
            while (words.isNotEmpty() && fold(words.last()) in TRAILING) words.removeAt(words.size - 1)
            return words.joinToString(" ")
        }
    }

    private companion object {
        val DEFAULT_TIME: LocalTime = LocalTime.of(9, 0)
        val LEADING = setOf("que", "para", "de")
        val TRAILING = setOf("a", "el", "la", "los", "las", "para", "de", "del", "en", "y", "o", "que", "este", "esta", "proximo", "al")
        val EVENING_MARKERS = setOf("pm", "p.m.", "tarde", "noche")
        val MORNING_MARKERS = setOf("am", "a.m.", "manana", "madrugada")

        val WEEKDAY_NAMES = mapOf(
            "lunes" to DayOfWeek.MONDAY,
            "martes" to DayOfWeek.TUESDAY,
            "miercoles" to DayOfWeek.WEDNESDAY,
            "jueves" to DayOfWeek.THURSDAY,
            "viernes" to DayOfWeek.FRIDAY,
            "sabado" to DayOfWeek.SATURDAY,
            "domingo" to DayOfWeek.SUNDAY,
        )
        val MONTHS = listOf(
            "enero", "febrero", "marzo", "abril", "mayo", "junio",
            "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre",
        ).mapIndexed { index, name -> name to index + 1 }.toMap()
        val NUMBER_WORDS = mapOf(
            "un" to 1.0, "una" to 1.0, "uno" to 1.0, "dos" to 2.0, "tres" to 3.0, "cuatro" to 4.0,
            "cinco" to 5.0, "seis" to 6.0, "siete" to 7.0, "ocho" to 8.0, "nueve" to 9.0, "diez" to 10.0,
            "once" to 11.0, "doce" to 12.0, "quince" to 15.0, "veinte" to 20.0, "treinta" to 30.0, "media" to 0.5,
        )
        val PERIOD_DEFAULTS = mapOf(
            "manana" to LocalTime.of(9, 0),
            "tarde" to LocalTime.of(17, 0),
            "noche" to LocalTime.of(21, 0),
            "madrugada" to LocalTime.of(6, 0),
        )

        private const val DAY_NAMES = "lunes|martes|miercoles|jueves|viernes|sabado|domingo"
        val WEEKDAYS_REPEAT = Regex("""\b(?:(?:todos los |cada )?dias laborables|entre semana|de lunes a viernes|lunes a viernes)\b""")
        val WEEKLY_DAY = Regex("""\b(?:todos los|todas las|cada)\s+($DAY_NAMES)s?\b""")
        val WEEKLY = Regex("""\b(?:todas las semanas|cada semana|semanalmente|una vez por semana)\b""")
        val DAILY = Regex("""\b(?:todos los dias|cada dia|a diario|diariamente)\b""")
        val RELATIVE = Regex(
            """\b(?:en|dentro de)\s+(\d+|un|una|uno|dos|tres|cuatro|cinco|seis|siete|ocho|nueve|diez|once|doce|quince|veinte|treinta|media)""" +
                """\s*(minutos?|mins?|horas?|hrs?|h|dias?|semanas?)\b""",
        )
        val TIME = Regex(
            """\b(?:a las?|sobre las|at)\s+(\d{1,2}|una)(?:\s*[:h.]\s*(\d{2}))?(?:\s+(y media|y cuarto|menos cuarto)\b)?""" +
                """(?:\s*(am|pm|a\.m\.|p\.m\.)(?![a-z]))?(?:\s+(?:de la|del|por la|en la)\s+(manana|tarde|noche|madrugada))?(?:\s*(?:hs|horas)\b)?""",
        )
        val TIME_BARE = Regex("""\b(\d{1,2})[:h](\d{2})\b(?:\s*(?:hs|horas)\b)?""")
        val SPECIAL_TIME = Regex("""\b(?:al |a )?(mediodia|medianoche)\b""")
        val PERIOD = Regex("""\b(esta|por la|en la|de la)\s+(manana|tarde|noche|madrugada)\b""")
        val AFTER_TOMORROW = Regex("""\bpasado manana\b""")
        val TOMORROW = Regex("""\bmanana\b""")
        val TODAY = Regex("""\bhoy\b""")
        val MONTH_DATE = Regex("""\b(?:el\s+)?(\d{1,2})\s+de\s+(${MONTHS.keys.joinToString("|")})\b""")
        val WEEKDAY = Regex("""\b(?:(?:el|este)\s+)?(proximo\s+)?($DAY_NAMES)\b""")
    }
}
