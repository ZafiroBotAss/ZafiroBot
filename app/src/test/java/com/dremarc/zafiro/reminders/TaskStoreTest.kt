package com.dremarc.zafiro.reminders

import com.dremarc.zafiro.reminders.ReminderTestClock.sunday
import com.dremarc.zafiro.reminders.ReminderTestClock.task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class TaskStoreTest {
    private fun dir() = Files.createTempDirectory("tasks").toFile().also { it.deleteOnExit() }

    @Test fun fileStoreRoundTripsAndUpdates() {
        val file = File(dir(), "nested/tasks.json")
        val store = FileTaskStore(file)
        store.put(task("a", sunday, Repeat.WEEKLY))
        store.put(task("b", null))
        store.update("a") { it.copy(status = TaskStatus.DONE) }
        store.remove("b")
        val reloaded = FileTaskStore(file)
        assertEquals(listOf(task("a", sunday, Repeat.WEEKLY, TaskStatus.DONE)), reloaded.all())
        assertNull(reloaded.get("b"))
    }

    @Test fun corruptFileStartsEmpty() {
        val file = File(dir(), "tasks.json").also { it.writeText("{no json") }
        assertTrue(FileTaskStore(file).all().isEmpty())
    }

    @Test fun updateOfMissingIdReturnsNull() {
        assertNull(InMemoryTaskStore().update("x") { it })
    }

    @Test fun configStoreFallsBackToDefaults() {
        val file = File(dir(), "config.json")
        val store = FileReminderConfigStore(file)
        assertEquals(ReminderConfig(), store.load())
        store.save(ReminderConfig(quietEnabled = true, briefingMinute = 7 * 60 + 30))
        assertEquals(ReminderConfig(quietEnabled = true, briefingMinute = 450), FileReminderConfigStore(file).load())
    }
}
