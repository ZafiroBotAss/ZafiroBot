package com.dremarc.zafiro.ui.chat.components

import com.dremarc.zafiro.domain.model.Conversation
import com.dremarc.zafiro.i18n.tr
import java.text.Normalizer
import java.util.Calendar
import java.util.TimeZone

/** Tramo de la lista de chats según su última actividad. */
internal enum class DateGroup { TODAY, YESTERDAY, WEEK, OLDER }

internal fun DateGroup.label(): String = when (this) {
    DateGroup.TODAY -> tr("Hoy")
    DateGroup.YESTERDAY -> tr("Ayer")
    DateGroup.WEEK -> tr("Últimos 7 días")
    DateGroup.OLDER -> tr("Anteriores")
}

/** Cuenta días de calendario del teléfono, no bloques de 24 horas. */
internal fun dateGroup(at: Long, now: Long, zone: TimeZone = TimeZone.getDefault()): DateGroup {
    fun startOfDay(daysAgo: Int): Long = Calendar.getInstance(zone).run {
        timeInMillis = now
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        add(Calendar.DAY_OF_MONTH, -daysAgo)
        timeInMillis
    }
    return when {
        at >= startOfDay(0) -> DateGroup.TODAY
        at >= startOfDay(1) -> DateGroup.YESTERDAY
        at >= startOfDay(7) -> DateGroup.WEEK
        else -> DateGroup.OLDER
    }
}

private val MARKS = Regex("""\p{M}+""")

private fun plain(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD).replace(MARKS, "").lowercase()

/** Busca en el título sin distinguir mayúsculas ni tildes. */
internal fun filterByTitle(chats: List<Conversation>, query: String): List<Conversation> {
    val wanted = plain(query.trim())
    return if (wanted.isEmpty()) chats else chats.filter { wanted in plain(it.title) }
}
