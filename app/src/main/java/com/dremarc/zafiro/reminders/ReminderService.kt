package com.dremarc.zafiro.reminders

import com.dremarc.zafiro.agent.ActionGate
import com.dremarc.zafiro.agent.ActionRisk
import com.dremarc.zafiro.agent.AgentAction
import com.dremarc.zafiro.agent.ConnectionLevel
import com.dremarc.zafiro.agent.GateResult
import com.dremarc.zafiro.agent.RunMode
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.phonecontext.CalendarEntry
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

sealed interface ReminderResult {
    data class Created(val task: PendingTask) : ReminderResult

    /** Ya estaba: no se crea otra igual. */
    data class Existing(val task: PendingTask) : ReminderResult
    data object NoDeliveryChannel : ReminderResult
    data object PastDate : ReminderResult
    data object EmptyTitle : ReminderResult
    data class Blocked(val reason: String) : ReminderResult
}

class ReminderService(
    private val store: TaskStore,
    private val scheduler: ReminderScheduler,
    private val parser: NaturalDateParser,
    private val delivery: () -> DeliveryChannel,
    private val gate: ActionGate? = null,
    private val configStore: ReminderConfigStore = InMemoryReminderConfigStore(),
    private val level: ConnectionLevel = ConnectionLevel.SAFE,
    private val mode: RunMode = RunMode.AUTO,
    private val newId: () -> String = { UUID.randomUUID().toString() },
    private val onChanged: () -> Unit = {},
    /** Clima de hoy para el resumen, si se conoce. */
    private val weather: () -> String? = { null },
    private val sync: TaskSyncTarget = TaskSyncHub,
    /** Se llama cuando un recordatorio se crea (o ya existía, al añadir una propuesta): guía de bienvenida. */
    private val onCreated: () -> Unit = {},
) {
    private val proposalLock = Mutex()

    suspend fun addFromText(raw: String): ReminderResult {
        val parsed = parser.parse(raw)
        return add(parsed.text, dueAt = parsed.dueAt, repeat = parsed.repeat)
    }

    /**
     * Añade una tarea sugerida en el chat. [key] identifica la tarjeta (mensaje y texto): con ella se
     * sabe que ya se añadió aunque se cierre la app. Tampoco repite una igual que siga pendiente.
     */
    suspend fun addProposal(key: String, raw: String): ReminderResult = proposalLock.withLock {
        val id = proposalId(key)
        store.get(id)?.let { return@withLock ReminderResult.Existing(it).also { onCreated() } }
        val parsed = parser.parse(raw)
        val same = store.all().firstOrNull {
            it.isActive && it.dueAt == parsed.dueAt && it.title.equals(parsed.text.trim(), ignoreCase = true)
        }
        if (same != null) return@withLock ReminderResult.Existing(same).also { onCreated() }
        add(parsed.text, dueAt = parsed.dueAt, repeat = parsed.repeat, id = id)
    }

    fun hasProposal(key: String): Boolean = store.get(proposalId(key)) != null

    private fun proposalId(key: String): String = UUID.nameUUIDFromBytes("chat:$key".toByteArray()).toString()

    suspend fun add(
        title: String,
        notes: String = "",
        dueAt: Long? = null,
        repeat: Repeat = Repeat.NONE,
        id: String = newId(),
    ): ReminderResult {
        val clean = title.trim()
        if (clean.isEmpty()) return ReminderResult.EmptyTitle
        val now = scheduler.now()
        if (dueAt != null) {
            if (!scheduler.canCreate(delivery())) return ReminderResult.NoDeliveryChannel
            if (dueAt <= now && repeat == Repeat.NONE) return ReminderResult.PastDate
        }
        val task = PendingTask(
            id = id,
            title = clean,
            notes = notes.trim(),
            dueAt = dueAt,
            repeat = if (dueAt == null) Repeat.NONE else repeat,
            createdAt = now,
        )
        val saved = persist(task)
        if (saved is ReminderResult.Created) {
            onChanged()
            sync.changed(task)
            onCreated()
        }
        return saved
    }

    fun open(): List<PendingTask> =
        store.all().filter { it.isActive }.sortedWith(compareBy<PendingTask> { it.dueAt ?: Long.MAX_VALUE }.thenBy { it.createdAt })

    fun all(): List<PendingTask> = store.all()

    fun get(id: String): PendingTask? = store.get(id)

    fun edit(id: String, title: String, dueAt: Long?, repeat: Repeat): PendingTask? {
        val clean = title.trim()
        if (clean.isEmpty()) return null
        return store.update(id) {
            it.copy(
                title = clean,
                dueAt = dueAt,
                repeat = if (dueAt == null) Repeat.NONE else repeat,
                status = TaskStatus.OPEN,
                notifiedAt = if (dueAt == it.dueAt) it.notifiedAt else null,
            )
        }?.also(::changed)
    }

    fun done(id: String): PendingTask? =
        store.update(id) { scheduler.complete(it) }?.also(::changed)

    /** Vuelve a abrir una tarea marcada como hecha. */
    fun reopen(id: String): PendingTask? =
        store.update(id) { if (it.status == TaskStatus.DONE) it.copy(status = TaskStatus.OPEN, notifiedAt = null) else it }
            ?.also(::changed)

    /** Hechas, de la más reciente a la más antigua. */
    fun completed(): List<PendingTask> =
        store.all().filter { it.status == TaskStatus.DONE }.sortedByDescending { it.dueAt ?: it.createdAt }

    fun dismissFired(id: String): PendingTask? {
        val task = store.get(id) ?: return null
        return if (task.repeat == Repeat.NONE) done(id) else task
    }

    fun snooze(id: String, minutes: Int = ReminderScheduler.SNOOZE_MINUTES): PendingTask? {
        val task = store.get(id) ?: return null
        val result = if (task.repeat == Repeat.NONE) {
            store.update(id) { scheduler.snooze(it, minutes) }
        } else {
            scheduler.snooze(task.copy(id = newId(), repeat = Repeat.NONE), minutes).also { store.put(it) }
        }
        onChanged()
        result?.let(sync::changed)
        return result
    }

    fun delete(id: String) {
        store.remove(id)
        onChanged()
        sync.removed(id)
    }

    fun fireDue(): List<PendingTask> {
        val batch = scheduler.due(store.all())
        batch.fire.forEach { task -> store.update(task.id) { scheduler.afterFiring(it) } }
        return batch.fire
    }

    fun nextWakeAt(minDelayMillis: Long = 0): Long? = scheduler.nextWake(store.all(), minDelayMillis)

    fun summaryText(): String = DailyBriefing.summary(store.all(), scheduler.now(), scheduler.zoneId())

    /** Resumen de la mañana: pendientes, clima (si lo hay) y agenda de hoy; null si no hay nada que contar. */
    fun briefingText(events: List<CalendarEntry> = emptyList()): String? {
        val tasks = store.all()
        val agenda = SpokenBriefing.agenda(events, scheduler.now(), scheduler.zoneId())
        if (tasks.none { it.isActive } && agenda.isEmpty()) return null
        val climate = runCatching(weather).getOrNull()?.trim()?.takeIf { it.isNotEmpty() }
            ?.let { "\n" + tr("Clima: {0}", it) }.orEmpty()
        return DailyBriefing.build(tasks, scheduler.now(), scheduler.zoneId()) + climate + agenda
    }

    /** Decide si un aviso que suena ahora se dice en voz alta. */
    fun speakDecision(device: DeviceQuiet): SpeakDecision {
        val now = java.time.Instant.ofEpochMilli(scheduler.now()).atZone(scheduler.zoneId()).toLocalTime()
        return SpeakPolicy.decide(configStore.load(), device, now)
    }

    fun nextBriefingAt(): Long? {
        val config = configStore.load()
        return if (config.briefingEnabled) scheduler.nextBriefing(config.briefingMinute) else null
    }

    fun config(): ReminderConfig = configStore.load()

    fun deferForQuiet(millis: Long): Long = scheduler.deferForQuiet(millis)

    fun updateConfig(change: (ReminderConfig) -> ReminderConfig) {
        configStore.save(change(configStore.load()))
        onChanged()
    }

    fun deliveryAvailable(): Boolean = scheduler.canCreate(delivery())

    private fun changed(task: PendingTask) {
        onChanged()
        sync.changed(task)
    }

    private suspend fun persist(task: PendingTask): ReminderResult {
        val currentGate = gate ?: return store.put(task).let { ReminderResult.Created(task) }
        val action = AgentAction(
            name = "reminder.create",
            args = mapOf("title" to task.title, "dueAt" to (task.dueAt?.toString() ?: ""), "repeat" to task.repeat.name),
            risk = ActionRisk.WRITE_INTERNAL,
            summary = task.title,
            scope = "reminders",
        )
        return when (val result = currentGate.run(action, level, mode, approve = { false }) { store.put(task) }) {
            is GateResult.Executed -> ReminderResult.Created(task)
            is GateResult.Denied -> ReminderResult.Blocked(result.reason)
            is GateResult.Rejected -> ReminderResult.Blocked(result.reason.name)
            is GateResult.Failed -> ReminderResult.Blocked(result.error.javaClass.simpleName)
            is GateResult.Duplicate -> ReminderResult.Blocked("duplicate")
        }
    }
}
