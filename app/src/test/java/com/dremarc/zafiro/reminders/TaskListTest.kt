package com.dremarc.zafiro.reminders

import com.dremarc.zafiro.reminders.ReminderTestClock.sunday
import com.dremarc.zafiro.reminders.ReminderTestClock.zone
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class TaskListTest {
    private val store = InMemoryTaskStore()
    private val synced = mutableListOf<String>()
    private var counter = 0
    private var weather: String? = null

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
        weather = { weather },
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

    @Test fun briefingAddsTheWeatherWhenKnown() = runBlocking {
        val reminders = service()
        reminders.add("estudiar")
        assertNull(reminders.briefingText()!!.lines().firstOrNull { it.startsWith("Clima") })
        weather = "22 °C, nublado"
        assertTrue(reminders.briefingText()!!.lines().contains("Clima: 22 °C, nublado"))
    }

    @Test fun weatherAloneDoesNotSendABriefing() = runBlocking {
        weather = "22 °C"
        assertNull(service().briefingText())
    }

    @Test fun brokenWeatherStillGivesTheTasks() = runBlocking {
        val reminders = ReminderService(
            store, ReminderScheduler({ sunday }, { zone }), NaturalDateParser({ sunday }, { zone }),
            { DeliveryChannel(notificationsEnabled = true) }, newId = { "y" },
            weather = { error("sin datos") },
        )
        reminders.add("estudiar")
        assertTrue(reminders.briefingText()!!.contains("estudiar"))
    }

    @Test fun suggestedTaskIsAddedOnlyOnce() = runBlocking {
        val key = "7|comprar pan"
        assertFalse(service().hasProposal(key))
        assertTrue(service().addProposal(key, "comprar pan") is ReminderResult.Created)
        // Otra instancia: como al volver a abrir la app.
        assertTrue(service().hasProposal(key))
        assertTrue(service().addProposal(key, "comprar pan") is ReminderResult.Existing)
        assertTrue(service().addProposal("8|comprar pan", "Comprar pan") is ReminderResult.Existing)
        assertEquals(1, service().open().size)
        assertTrue(service().addProposal("8|comprar leche", "comprar leche") is ReminderResult.Created)
    }

    @Test fun finishedTaskCanBeSuggestedAgain() = runBlocking {
        val first = service().addProposal("7|comprar pan", "comprar pan") as ReminderResult.Created
        service().done(first.task.id)
        assertTrue(service().addProposal("9|comprar pan", "comprar pan") is ReminderResult.Created)
    }
}
