package com.dremarc.zafiro.voice.offline

import com.dremarc.zafiro.data.radar.Briefing
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.voice.VoiceCommand
import java.text.Normalizer

/**
 * Qué hace Zafiro sin internet. Todo aquí es puro (sin Android): decide qué órdenes necesitan red y arma los
 * mensajes. Nada sale del teléfono y no guarda nada nuevo: el clima y el dólar usan lo último que ya guardó el Radar.
 */
object OfflinePolicy {
    /** Órdenes que no se pueden cumplir sin internet: se avisa al instante en vez de esperar. */
    fun needsInternet(command: VoiceCommand): Boolean = when (command) {
        is VoiceCommand.WebSearch, is VoiceCommand.PlayVideo -> true
        is VoiceCommand.PlayMusic -> command.app.contains("youtube", ignoreCase = true)
        is VoiceCommand.OpenUrl -> true
        else -> false
    }

    /** Lo que sí funciona sin conexión, en palabras simples. */
    fun whatStillWorks(): String =
        tr("Puedo poner alarmas, recordatorios y cronómetro, abrir apps, decir la hora, la fecha y la batería, hacer cuentas y leer tus chats de WhatsApp.")

    fun needsInternetMessage(): String = tr("Eso necesita internet.") + " " + whatStillWorks()

    /** Sin internet y sin la IA del teléfono: responde al instante lo que sí se puede. */
    fun noAiMessage(): String =
        tr("No tengo internet y la IA del teléfono no está activa.") + " " + whatStillWorks()

    enum class Saved { WEATHER, DOLLAR, HOLIDAY }

    /** «cómo está el clima», «cuánto está el dólar», «cuándo es el próximo feriado»: solo frases completas y cortas. */
    fun savedQuestion(text: String): Saved? {
        val t = fold(text)
        return when {
            weather.matches(t) -> Saved.WEATHER
            dollar.matches(t) -> Saved.DOLLAR
            holiday.matches(t) -> Saved.HOLIDAY
            else -> null
        }
    }

    /** Lo último guardado con su hora, o el aviso de que no hay nada guardado. */
    fun savedAnswer(kind: Saved, briefing: Briefing?, nowMs: Long): String {
        val value = when (kind) {
            Saved.WEATHER -> briefing?.weather
            Saved.DOLLAR -> briefing?.dollar
            Saved.HOLIDAY -> briefing?.holiday
        }
        if (briefing == null || value.isNullOrBlank() || briefing.updatedAt <= 0) {
            return tr("Sin internet y no tengo nada guardado de eso.")
        }
        return tr("Sin internet. Lo último que guardé, {0}: {1}", ago(nowMs - briefing.updatedAt), value)
    }

    /** «hace 5 minutos», «hace 2 horas», «hace 3 días»; nunca negativo. */
    fun ago(diffMs: Long): String {
        val minutes = (diffMs.coerceAtLeast(0) / 60_000).toInt()
        return when {
            minutes < 1 -> tr("hace un momento")
            minutes == 1 -> tr("hace 1 minuto")
            minutes < 60 -> tr("hace {0} minutos", minutes)
            minutes < 120 -> tr("hace 1 hora")
            minutes < 24 * 60 -> tr("hace {0} horas", minutes / 60)
            minutes < 48 * 60 -> tr("hace 1 día")
            else -> tr("hace {0} días", minutes / (24 * 60))
        }
    }

    private val weather = Regex("(?:(?:dime |oye )?(?:como esta|que tal) el (?:clima|tiempo)(?: hoy)?|(?:dime )?(?:el )?clima(?: de hoy)?|va a llover(?: hoy)?|hace frio(?: hoy)?|hace calor(?: hoy)?)")
    private val dollar = Regex("(?:(?:dime |oye )?(?:a )?(?:cuanto|como) (?:esta|vale|cuesta) el dolar(?: hoy)?|(?:dime )?(?:el )?(?:precio|valor) del dolar|(?:dime )?(?:el )?dolar(?: hoy)?)")
    private val holiday = Regex("(?:(?:dime |oye )?cuando es el proximo feriado|(?:dime )?(?:el )?proximo feriado)")

    private fun fold(text: String): String = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "").replace(Regex("[¿?¡!.,;:]"), "").trim().replace(Regex("\\s+"), " ")
}
