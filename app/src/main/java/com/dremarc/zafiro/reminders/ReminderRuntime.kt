package com.dremarc.zafiro.reminders

import android.content.Context
import com.dremarc.zafiro.agent.ActionGate
import java.io.File

object ReminderRuntime {
    @Volatile
    var changeListener: (() -> Unit)? = null

    /** Clima de hoy para el resumen de la mañana; lo asigna AppContainer. */
    @Volatile
    var weather: (() -> String?)? = null

    /** Un recordatorio se creó (desde voz, chat, Radar, tareas...): lo asigna AppContainer. */
    @Volatile
    var createdListener: (() -> Unit)? = null

    @Volatile
    private var instance: ReminderService? = null

    fun get(context: Context, gate: ActionGate? = null): ReminderService =
        instance ?: synchronized(this) {
            instance ?: build(context.applicationContext, gate).also { instance = it }
        }

    private fun build(app: Context, gate: ActionGate?): ReminderService {
        val dir = File(app.filesDir, "reminders")
        val config = FileReminderConfigStore(File(dir, "config.json"))
        val scheduler = ReminderScheduler(quiet = { config.load().quiet })
        return ReminderService(
            store = FileTaskStore(File(dir, "tasks.json")),
            scheduler = scheduler,
            parser = NaturalDateParser(),
            delivery = { ReminderNotifications.delivery(app) },
            gate = gate,
            configStore = config,
            onChanged = {
                ReminderPlanner.schedule(app)
                changeListener?.invoke()
            },
            weather = { weather?.invoke() },
            onCreated = { createdListener?.invoke() },
        )
    }
}
