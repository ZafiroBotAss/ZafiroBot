package com.dremarc.zafiro.reminders

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class ReminderConfig(
    val quietEnabled: Boolean = false,
    val quietStartMinute: Int = 22 * 60,
    val quietEndMinute: Int = 7 * 60,
    val briefingEnabled: Boolean = true,
    val briefingMinute: Int = 8 * 60,
    /** Decir en voz alta el resumen y los recordatorios (apagado hasta que la persona lo active). */
    val speakAloud: Boolean = false,
    /** Avisar por su cuenta cuando un evento del calendario está por empezar (apagado por defecto). */
    val nudgeEvents: Boolean = false,
    /** Avisar de pendientes vencidos, como mucho cada 4 horas (apagado por defecto). */
    val nudgeOverdue: Boolean = false,
    val nudgeLeadMinutes: Int = 20,
    val nudgeBattery: Boolean = false,
    val nudgeTomorrow: Boolean = false,
) {
    val anyNudge: Boolean get() = nudgeEvents || nudgeOverdue || nudgeBattery || nudgeTomorrow
    val quiet: QuietHours get() = QuietHours(quietEnabled, quietStartMinute, quietEndMinute)
}

interface ReminderConfigStore {
    fun load(): ReminderConfig
    fun save(config: ReminderConfig)
}

class InMemoryReminderConfigStore(private var config: ReminderConfig = ReminderConfig()) : ReminderConfigStore {
    @Synchronized
    override fun load(): ReminderConfig = config

    @Synchronized
    override fun save(config: ReminderConfig) {
        this.config = config
    }
}

class FileReminderConfigStore(private val file: File) : ReminderConfigStore {
    private val json = Json { ignoreUnknownKeys = true }

    @Synchronized
    override fun load(): ReminderConfig =
        runCatching { if (file.isFile) json.decodeFromString<ReminderConfig>(file.readText()) else null }
            .getOrNull() ?: ReminderConfig()

    @Synchronized
    override fun save(config: ReminderConfig) {
        file.absoluteFile.parentFile?.mkdirs()
        file.writeText(json.encodeToString(config))
    }
}
