package com.dremarc.zafiro.reminders

import com.dremarc.zafiro.agent.ActionGate
import com.dremarc.zafiro.agent.AuditEvent
import com.dremarc.zafiro.agent.InMemoryAuditLog
import com.dremarc.zafiro.agent.InMemoryLedgerStore
import com.dremarc.zafiro.agent.OnceLedger
import com.dremarc.zafiro.reminders.ReminderTestClock.at
import com.dremarc.zafiro.reminders.ReminderTestClock.sunday
import com.dremarc.zafiro.reminders.ReminderTestClock.zone
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderServiceTest {
    private var now = sunday
    private var delivery = DeliveryChannel(notificationsEnabled = true)
    private var changes = 0
    private val store = InMemoryTaskStore()
    private val audit = InMemoryAuditLog()
    private var counter = 0

    private fun service(withGate: Boolean = false, config: ReminderConfigStore = InMemoryReminderConfigStore()): ReminderService {
        val scheduler = ReminderScheduler({ now }, { zone }, { config.load().quiet })
        val gate = if (withGate) ActionGate(OnceLedger(InMemoryLedgerStore(), clock = { now }, bootId = "b"), audit, clock = { now }) else null
        return ReminderService(
            store, scheduler, NaturalDateParser({ now }, { zone }), { delivery }, gate, config,
            newId = { "id${counter++}" }, onChanged = { changes++ },
        )
    }

    @Test fun createsReminderFromSpanishText() = runBlocking {
        val result = service().addFromText("llamar al médico mañana a las 9") as ReminderResult.Created
        assertEquals("llamar al médico", result.task.title)
        assertEquals(at(2026, 12, 21, 9), result.task.dueAt)
        assertEquals(1, store.all().size)
        assertEquals(1, changes)
    }

    @Test fun undatedTaskNeedsNoDeliveryChannel() = runBlocking {
        delivery = DeliveryChannel(notificationsEnabled = false)
        val result = service().addFromText("comprar leche")
        assertTrue(result is ReminderResult.Created)
        assertNull((result as ReminderResult.Created).task.dueAt)
    }

    @Test fun refusesDatedReminderWithoutDeliveryChannel() = runBlocking {
        delivery = DeliveryChannel(notificationsEnabled = false)
        assertEquals(ReminderResult.NoDeliveryChannel, service().addFromText("llamar mañana a las 9"))
        assertTrue(store.all().isEmpty())
    }

    @Test fun refusesPastDate() = runBlocking {
        assertEquals(ReminderResult.PastDate, service().addFromText("hoy a las 8 revisar"))
    }

    @Test fun refusesEmptyTitle() = runBlocking {
        assertEquals(ReminderResult.EmptyTitle, service().addFromText("mañana a las 9"))
    }

    @Test fun repeatIsDroppedWithoutDate() = runBlocking {
        val result = service().add("x", repeat = Repeat.DAILY) as ReminderResult.Created
        assertEquals(Repeat.NONE, result.task.repeat)
    }

    @Test fun creationGoesThroughActionGate() = runBlocking {
        val result = service(withGate = true).addFromText("comprar pan en 2 horas")
        assertTrue(result is ReminderResult.Created)
        assertEquals(listOf(AuditEvent.EXECUTED), audit.entries().map { it.event })
        assertEquals("reminder.create", audit.entries().single().action)
    }

    @Test fun oneShotFiresOnlyOnce() = runBlocking {
        val svc = service()
        svc.add("a", dueAt = sunday + 60_000)
        now = sunday + 61_000
        assertEquals(1, svc.fireDue().size)
        assertTrue(svc.fireDue().isEmpty())
        assertNull(svc.nextWakeAt())
    }

    @Test fun repeatingReminderAdvancesWhenFired() = runBlocking {
        val svc = service()
        svc.add("a", dueAt = at(2026, 12, 20, 11), repeat = Repeat.DAILY)
        now = at(2026, 12, 20, 11, 1)
        assertEquals(1, svc.fireDue().size)
        assertEquals(at(2026, 12, 21, 11), store.all().single().dueAt)
        assertTrue(svc.fireDue().isEmpty())
    }

    @Test fun firingHonoursQuietHours() = runBlocking {
        val config = InMemoryReminderConfigStore(ReminderConfig(quietEnabled = true, quietStartMinute = 9 * 60, quietEndMinute = 12 * 60))
        val svc = service(config = config)
        svc.add("a", dueAt = sunday + 60_000)
        now = sunday + 120_000
        assertTrue(svc.fireDue().isEmpty())
        assertEquals(at(2026, 12, 20, 12), svc.nextWakeAt())
    }

    @Test fun snoozeMovesOneShot() = runBlocking {
        val svc = service()
        val task = (svc.add("a", dueAt = sunday + 60_000) as ReminderResult.Created).task
        now = sunday + 61_000
        svc.fireDue()
        val snoozed = svc.snooze(task.id)!!
        assertEquals(TaskStatus.SNOOZED, snoozed.status)
        assertEquals(now + 600_000L, snoozed.dueAt)
        now += 601_000
        assertEquals(1, svc.fireDue().size)
    }

    @Test fun snoozeOfRepeatingCreatesOneShotCopy() = runBlocking {
        val svc = service()
        val task = (svc.add("a", dueAt = at(2026, 12, 20, 11), repeat = Repeat.DAILY) as ReminderResult.Created).task
        svc.snooze(task.id)
        val all = store.all()
        assertEquals(2, all.size)
        assertEquals(Repeat.DAILY, all.first { it.id == task.id }.repeat)
        assertEquals(Repeat.NONE, all.first { it.id != task.id }.repeat)
    }

    @Test fun dismissingRepeatNotificationKeepsTask() = runBlocking {
        val svc = service()
        val task = (svc.add("a", dueAt = at(2026, 12, 20, 11), repeat = Repeat.DAILY) as ReminderResult.Created).task
        svc.dismissFired(task.id)
        assertEquals(TaskStatus.OPEN, store.get(task.id)!!.status)
        assertEquals(at(2026, 12, 20, 11), store.get(task.id)!!.dueAt)
    }

    @Test fun doneAndDelete() = runBlocking {
        val svc = service()
        val a = (svc.add("a") as ReminderResult.Created).task
        val b = (svc.add("b") as ReminderResult.Created).task
        svc.done(a.id)
        assertEquals(listOf(b.id), svc.open().map { it.id })
        svc.delete(b.id)
        assertTrue(svc.open().isEmpty())
    }

    @Test fun openListIsSortedByDueDateThenUndated() = runBlocking {
        val svc = service()
        svc.add("sin fecha")
        svc.add("tarde", dueAt = at(2026, 12, 22, 9))
        svc.add("pronto", dueAt = at(2026, 12, 21, 9))
        assertEquals(listOf("pronto", "tarde", "sin fecha"), svc.open().map { it.title })
    }

    @Test fun briefingIsNullWhenNothingPending() = runBlocking {
        assertNull(service().briefingText())
    }

    @Test fun nextBriefingFollowsConfig() {
        val config = InMemoryReminderConfigStore(ReminderConfig(briefingEnabled = false))
        assertNull(service(config = config).nextBriefingAt())
        config.save(ReminderConfig(briefingEnabled = true, briefingMinute = 8 * 60))
        assertEquals(at(2026, 12, 21, 8), service(config = config).nextBriefingAt())
    }
}
