package com.dremarc.zafiro.data.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateNoticeTest {

    private fun release(code: Long, title: String = "1.2.$code") =
        ReleaseUpdate(code, title, "https://github.com/ZafiroBotAss/ZafiroBot/releases/download/build-$code/Z4firo.apk", null, emptyList())

    @Test
    fun newerVersionNotifies() {
        assertEquals(
            NoticeDecision.Notify("1.2.5", "5"),
            UpdateNotice.decide(4, "1.2.4", release(5), null),
        )
    }

    @Test
    fun sameVersionSkips() {
        assertEquals(NoticeDecision.Skip, UpdateNotice.decide(5, "1.2.5", release(5), null))
    }

    @Test
    fun olderVersionSkips() {
        assertEquals(NoticeDecision.Skip, UpdateNotice.decide(6, "1.2.6", release(5), null))
    }

    @Test
    fun alreadyNotifiedSkips() {
        assertEquals(NoticeDecision.Skip, UpdateNotice.decide(4, "1.2.4", release(5), "5"))
    }

    @Test
    fun newerThanLastNotifiedNotifies() {
        assertTrue(UpdateNotice.decide(4, "1.2.4", release(6), "5") is NoticeDecision.Notify)
    }

    @Test
    fun nullSkips() {
        assertEquals(NoticeDecision.Skip, UpdateNotice.decide(4, "1.2.4", null, null))
    }

    @Test
    fun blankTitleFallsBackToCode() {
        assertEquals(NoticeDecision.Notify("5", "5"), UpdateNotice.decide(4, "1.2.4", release(5, " "), null))
    }

    @Test
    fun switchOffIsNeverScheduled() {
        assertFalse(UpdateNotice.shouldSchedule(false))
        assertTrue(UpdateNotice.shouldSchedule(true))
    }
}
