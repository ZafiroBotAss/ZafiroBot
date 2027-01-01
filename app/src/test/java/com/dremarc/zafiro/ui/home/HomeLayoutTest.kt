package com.dremarc.zafiro.ui.home

import com.dremarc.zafiro.reminders.PendingTask
import com.dremarc.zafiro.reminders.TaskStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class HomeLayoutTest {

    private val zone = ZoneId.of("America/Lima")
    private fun at(day: Int, hour: Int) = LocalDateTime.of(2026, 12, day, hour, 0).atZone(zone).toInstant().toEpochMilli()
    private fun task(id: String, due: Long?, status: TaskStatus = TaskStatus.OPEN) =
        PendingTask(id = id, title = "t$id", dueAt = due, status = status, createdAt = 0)

    @Test
    fun homeShowsAtMostFivePrimaryBlocks() {
        assertTrue(HomePrimaryBlocks.size <= MAX_HOME_PRIMARY)
        assertEquals(HomePrimaryBlocks.toSet().size, HomePrimaryBlocks.size)
        assertEquals(HomeBlock.TALK, HomePrimaryBlocks.first())
    }

    @Test
    fun everyHomeLayoutKeepsTalkFirstAndFitsTheLimit() {
        for (guide in listOf(true, false)) for (finished in listOf(true, false)) for (ai in listOf(true, false)) {
            val blocks = homeBlocks(guide, finished, ai)
            assertEquals(HomeBlock.TALK, blocks.first())
            assertEquals(blocks.toSet().size, blocks.size)
            assertTrue(blocks.size <= MAX_HOME_PRIMARY)
            assertTrue(HomeBlock.TODAY in blocks)
        }
    }

    @Test
    fun guideListTakesThePlaceOfIdeasAndMoreAndTodayStaysBelow() {
        val blocks = homeBlocks(guideVisible = true, finishedPending = false, aiReady = true)
        assertEquals(listOf(HomeBlock.TALK, HomeBlock.GUIDE, HomeBlock.TODAY), blocks)
    }

    @Test
    fun finishedCardComesBeforeTodayAndHomeIsOtherwiseNormal() {
        val blocks = homeBlocks(guideVisible = false, finishedPending = true, aiReady = true)
        assertEquals(listOf(HomeBlock.TALK, HomeBlock.FINISHED, HomeBlock.TODAY, HomeBlock.IDEAS, HomeBlock.MORE), blocks)
        assertEquals(HomePrimaryBlocks, homeBlocks(false, false, true))
    }

    @Test
    fun withoutAiTheQuickIdeasAreHidden() {
        assertFalse(HomeBlock.IDEAS in homeBlocks(guideVisible = false, finishedPending = false, aiReady = false))
        assertTrue(HomeBlock.MORE in homeBlocks(guideVisible = false, finishedPending = false, aiReady = false))
    }

    @Test
    fun homeShortcutsDoNotRepeatTheTabBar() {
        // Radar y Terminal salen de Inicio porque ya tienen pestaña en la barra inferior.
        assertEquals(setOf("WHATSAPP", "USAGE"), HomeTool.entries.map { it.name }.toSet())
        val all = homeSuggestions { it }
        assertEquals(all, quickIdeas(all) + moreIdeas(all))
        assertTrue(quickIdeas(all).size <= QUICK_IDEAS)
    }

    @Test
    fun todayCountsOverdueAndTodayButNotTomorrowOrDone() {
        val now = at(22, 10)
        val tasks = listOf(
            task("a", at(22, 18)),
            task("b", at(21, 9)),
            task("c", at(23, 8)),
            task("d", at(22, 12), TaskStatus.DONE),
            task("e", null),
        )
        val summary = todaySummary(tasks, now, zone)
        assertEquals(2, summary.count)
        assertEquals("tb", summary.next)
        assertEquals(1, summary.undated)
    }

    @Test
    fun emptyDayHasNothingNext() {
        val summary = todaySummary(emptyList(), at(22, 10), zone)
        assertEquals(0, summary.count)
        assertNull(summary.next)
        assertEquals(0, summary.undated)
    }

    @Test
    fun radarAlertsCountEvenWithoutTasks() {
        val summary = todaySummary(emptyList(), at(22, 10), zone, listOf("Railway: prueba vencida", " ", "TikTok"))
        assertEquals(2, summary.alerts)
        assertEquals("Railway: prueba vencida", summary.firstAlert)
        assertFalse(summary.isEmpty)
    }

    @Test
    fun noTasksAndNoAlertsIsEmpty() {
        assertTrue(todaySummary(emptyList(), at(22, 10), zone).isEmpty)
    }
}
