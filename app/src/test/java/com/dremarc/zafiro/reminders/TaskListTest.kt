package com.dremarc.zafiro.reminders

import com.dremarc.zafiro.reminders.ReminderTestClock.at
import com.dremarc.zafiro.reminders.ReminderTestClock.sunday
import com.dremarc.zafiro.reminders.ReminderTestClock.zone
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskListTest {
    private val store = InMemoryTaskStore()
    private val synced = mutableListOf<String>()
    private var counter = 0
    private var extras = BriefingExtras()

    private val sync = object : TaskSyncTarget {
        override val name = "prueba"
        override fun changed(task: PendingTask) { synced += "changed:${task.id}:${task.status}" }
        override fun removed(id: String) { synced += "removed:$id" }
    }

    private fun service() = ReminderService(
        store,
        ReminderScheduler({ sunday }, { zone }),
        NaturalDateParser({ sunday }, { zone }),
        { DeliveryChannel(notificationsEnabled = true) },
        newId = { "id${counter++}" },
        briefingExtras = { extras },
        sync = sync,
    )

    @Test fun doneTasksCanBeReopened() = runBlocking {
        val reminders = service()
        val task = (reminders.add("comprar pan") as ReminderResult.Created).task
        reminders.done(task.id)
        assertTrue(reminders.open().isEmpty())
        assertEquals(listOf(task.id), reminders.completed().map { it.id })
        assertEquals(TaskStatus.OPEN, reminders.reopen(task.id)?.status)
        assertEquals(listOf(task.id), reminders.open().map { it.id })
        assertTrue(reminders.completed().isEmpty())
    }

    @Test fun everyChangeReachesTheSyncHook() = runBlocking {
        val reminders = service()
        val task = (reminders.add("llamar a mamá") as ReminderResult.Created).task
        reminders.done(task.id)
        reminders.reopen(task.id)
        reminders.delete(task.id)
        assertEquals(
            listOf("changed:id0:OPEN", "changed:id0:DONE", "changed:id0:OPEN", "removed:id0"),
            synced,
        )
    }

    @Test fun failingHookDoesNotBreakTheList() = runBlocking {
        val broken = object : TaskSyncTarget {
            override val name = "roto"
            override fun changed(task: PendingTask) = error("sin red")
            override fun removed(id: String) = error("sin red")
        }
        TaskSyncHub.register(broken)
        try {
            val reminders = ReminderService(
                store, ReminderScheduler({ sunday }, { zone }), NaturalDateParser({ sunday }, { zone }),
                { DeliveryChannel(notificationsEnabled = true) }, newId = { "x" },
            )
            assertTrue(reminders.add("algo") is ReminderResult.Created)
            assertNotNull(store.get("x"))
        } finally {
            TaskSyncHub.unregister(broken)
        }
    }

    @Test fun briefingIncludesTheAgenda() = runBlocking {
        val reminders = service()
        assertNull(reminders.briefingText())
        extras = BriefingExtras(listOf(BriefingEvent("Clase", at(2026, 12, 20, 15), at(2026, 12, 20, 16))))
        assertEquals("Buenos días.\nEn tu agenda hoy:\n- Clase a las 15:00\nNo tienes pendientes.", reminders.briefingText())
    }

    @Test fun brokenAgendaStillGivesTheTasks() = runBlocking {
        val reminders = ReminderService(
            store, ReminderScheduler({ sunday }, { zone }), NaturalDateParser({ sunday }, { zone }),
            { DeliveryChannel(notificationsEnabled = true) }, newId = { "y" },
            briefingExtras = { error("sin permiso") },
        )
        reminders.add("estudiar")
        assertTrue(reminders.briefingText()!!.contains("estudiar"))
    }
}
