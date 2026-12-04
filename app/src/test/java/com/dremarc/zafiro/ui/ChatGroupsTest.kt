package com.dremarc.zafiro.ui

import com.dremarc.zafiro.domain.model.Conversation
import com.dremarc.zafiro.ui.chat.components.DateGroup
import com.dremarc.zafiro.ui.chat.components.dateGroup
import com.dremarc.zafiro.ui.chat.components.filterByTitle
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.TimeZone

class ChatGroupsTest {

    private val utc = TimeZone.getTimeZone("UTC")
    private val day = 86_400_000L

    @Test
    fun groupsByCalendarDay() {
        val now = 100 * day + 60_000 // un minuto después de medianoche
        assertEquals(DateGroup.TODAY, dateGroup(100 * day, now, utc))
        assertEquals(DateGroup.YESTERDAY, dateGroup(100 * day - 1, now, utc))
        assertEquals(DateGroup.WEEK, dateGroup(93 * day, now, utc))
        assertEquals(DateGroup.OLDER, dateGroup(93 * day - 1, now, utc))
    }

    @Test
    fun searchIgnoresCaseAndAccents() {
        val chats = listOf(Conversation("1", "Programación en Java", 0), Conversation("2", "Receta", 0))
        assertEquals(listOf(chats[0]), filterByTitle(chats, " programacion "))
        assertEquals(chats, filterByTitle(chats, ""))
        assertEquals(emptyList<Conversation>(), filterByTitle(chats, "huevo"))
    }
}
