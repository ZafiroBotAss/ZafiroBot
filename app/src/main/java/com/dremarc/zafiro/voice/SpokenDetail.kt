package com.dremarc.zafiro.voice

import com.dremarc.zafiro.i18n.I18n
import com.dremarc.zafiro.i18n.tr
import java.time.Instant
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * Frases cortas para decir en voz alta que algo se pidió: «Listo.» o «Listo, a Lima.».
 * «Listo» significa que la orden se envió; nunca que la música suene ni que algo terminó.
 */
object SpokenDetail {

    /** "" -> «Listo.»; "x" -> «Listo, x.» (sin duplicar el punto si [detail] ya acaba en uno, como «a. m.»). */
    fun listo(detail: String): String {
        val clean = detail.trim()
        if (clean.isEmpty()) return tr("Listo.")
        val text = tr("Listo, {0}", clean)
        return if (text.endsWith(".")) text else "$text."
    }

    /** Hora en 12 h con «a. m.»/«p. m.»: el lector de voz la dice como «de la mañana». */
    fun time12(hour: Int, minute: Int): String {
        val h = if (hour % 12 == 0) 12 else hour % 12
        val suffix = if (hour % 24 < 12) tr("a. m.") else tr("p. m.")
        return "$h:${minute.toString().padStart(2, '0')} $suffix"
    }

    /** Duración dicha con palabras completas: «10 minutos», «1 hora y 30 minutos». */
    fun duration(seconds: Int): String {
        val h = seconds / 3600
        val m = seconds % 3600 / 60
        val s = seconds % 60
        val parts = listOfNotNull(
            h.takeIf { it > 0 }?.let { if (it == 1) tr("1 hora") else tr("{0} horas", it) },
            m.takeIf { it > 0 }?.let { if (it == 1) tr("1 minuto") else tr("{0} minutos", it) },
            s.takeIf { it > 0 }?.let { if (it == 1) tr("1 segundo") else tr("{0} segundos", it) },
        )
        return when (parts.size) {
            0 -> tr("{0} segundos", 0)
            1 -> parts[0]
            else -> parts.dropLast(1).joinToString(", ") + " " + tr("y") + " " + parts.last()
        }
    }

    /** «hoy 5:00 p. m.», «mañana 5:00 p. m.» o «el 5 de marzo 5:00 p. m.». */
    fun dueWhen(dueMillis: Long, nowMillis: Long, zone: ZoneId): String {
        val due = Instant.ofEpochMilli(dueMillis).atZone(zone)
        val now = Instant.ofEpochMilli(nowMillis).atZone(zone)
        val day = when (ChronoUnit.DAYS.between(now.toLocalDate(), due.toLocalDate())) {
            0L -> tr("hoy")
            1L -> tr("mañana")
            else -> tr("el {0} de {1}", due.dayOfMonth, due.month.getDisplayName(TextStyle.FULL, Locale.forLanguageTag(I18n.language)))
        }
        return "$day ${time12(due.hour, due.minute)}"
    }

    fun call(): String = tr("pulsa llamar")

    fun sms(): String = tr("pulsa enviar")

    /** Con número el chat ya trae el texto; sin número se buscó el chat por nombre y conviene mirarlo. */
    fun whatsApp(withNumber: Boolean): String = if (withNumber) tr("pulsa enviar") else tr("revisa el chat y pulsa enviar")

    fun navigate(destination: String): String = tr("a {0}", destination)

    fun alarm(hour: Int, minute: Int): String = time12(hour, minute)

    fun timer(seconds: Int): String = duration(seconds)

    fun youTubeResults(): String = tr("elige uno")

    fun dated(whenText: String, title: String): String = tr("{0}: {1}", whenText, title)

    fun undated(title: String): String = tr("anotado: {0}", title)
}
