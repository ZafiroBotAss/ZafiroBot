package com.dremarc.zafiro.voice.local

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import com.dremarc.zafiro.phonecontext.BatteryInfo
import com.dremarc.zafiro.phonecontext.CalendarEntry
import com.dremarc.zafiro.phonecontext.ContextSettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.ZoneId
import java.time.ZonedDateTime

/** Batería del teléfono: sticky intent, sin permiso y sin red. */
class BatteryReader(context: Context) {
    private val app = context.applicationContext

    fun read(): BatteryInfo? = runCatching {
        val intent = app.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return@runCatching null
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (level < 0 || scale <= 0) null
        else BatteryInfo(level * 100 / scale, intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0)
    }.getOrNull()
}

/**
 * Contesta hora, fecha, batería, cuentas y calendario sin IA y sin internet. El calendario solo se lee
 * con el interruptor «Calendario» de Ajustes → Privacidad y seguridad → Qué puede ver la IA encendido
 * y con el permiso concedido; si no, dice dónde activarlo. Nada se guarda.
 */
class LocalAnswerService(
    context: Context,
    private val settings: ContextSettingsStore,
    /** El lector de calendario que ya existe (AndroidPhoneContext.events): null si falta el permiso. */
    private val readEvents: (now: Long, zone: ZoneId) -> List<CalendarEntry>?,
    private val battery: BatteryReader = BatteryReader(context),
    private val clock: () -> ZonedDateTime = { ZonedDateTime.now() },
    /** Las notas de la bóveda; null si no están disponibles. */
    private val notes: NoteTools? = null,
) {
    /** Atajo: null si la frase no es una pregunta local. */
    suspend fun answerText(text: String): LocalAnswer? = LocalQuestions.parse(text)?.let { ask(it) }

    suspend fun ask(question: LocalQuestion): LocalAnswer = withContext(Dispatchers.IO) {
        if (question is LocalQuestion.Notes) return@withContext LocalAnswer(NoteAnswers.answer(question.question, notes))
        val now = clock()
        val info = if (question is LocalQuestion.Battery) battery.read() else null
        val events = if (question is LocalQuestion.Calendar) calendar(now) else null
        LocalAnswer(LocalAnswers.answer(question, now, info, events))
    }

    private fun calendar(now: ZonedDateTime): CalendarResult {
        if (!settings.load().calendar) return CalendarResult.Unavailable
        val entries = runCatching { readEvents(now.toInstant().toEpochMilli(), now.zone) }.getOrNull()
        return if (entries == null) CalendarResult.Unavailable else CalendarResult.Events(entries)
    }
}
