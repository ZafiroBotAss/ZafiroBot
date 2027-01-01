package com.dremarc.zafiro.reminders

import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.voice.SpokenDetail
import java.time.ZoneId

object ReminderMessages {
    fun of(result: ReminderResult, zone: ZoneId = ZoneId.systemDefault()): Pair<Boolean, String> = when (result) {
        is ReminderResult.Created -> {
            val due = result.task.dueAt
            if (due == null) true to tr("Anotado en tus pendientes: {0}.", result.task.title)
            else true to tr("Listo, te lo recordaré el {0}: {1}.", ReminderFormat.dateTime(due, zone), result.task.title)
        }
        is ReminderResult.Existing -> true to tr("Ya está en tus pendientes: {0}.", result.task.title)
        ReminderResult.NoDeliveryChannel ->
            false to tr("No puedo crear el recordatorio porque las notificaciones de Zafiro están desactivadas. Actívalas en Ajustes → Asistente y «Zafiro» → Pendientes.")
        ReminderResult.PastDate -> false to tr("Esa hora ya pasó. Dime otra fecha.")
        ReminderResult.EmptyTitle -> false to tr("¿Qué quieres que te recuerde?")
        is ReminderResult.Blocked -> false to tr("No se pudo guardar el recordatorio.")
    }

    /**
     * Lo único que se dice en voz alta tras «Listo»: cuándo y qué, o «anotado» si no tiene fecha.
     * null si el recordatorio ya existía o falló: entonces se dice el mensaje completo.
     */
    fun detail(result: ReminderResult, zone: ZoneId = ZoneId.systemDefault(), now: Long = System.currentTimeMillis()): String? {
        if (result !is ReminderResult.Created) return null
        val due = result.task.dueAt ?: return SpokenDetail.undated(result.task.title)
        return SpokenDetail.dated(SpokenDetail.dueWhen(due, now, zone), result.task.title)
    }
}
