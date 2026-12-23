package com.dremarc.zafiro.data.localai

import com.dremarc.zafiro.domain.model.ChatMessage
import com.dremarc.zafiro.domain.model.Role
import com.dremarc.zafiro.domain.routing.ResponseMarks
import com.dremarc.zafiro.memory.AboutMeParser
import com.dremarc.zafiro.phonecontext.BatteryInfo
import com.dremarc.zafiro.phonecontext.CalendarEntry
import com.dremarc.zafiro.phonecontext.PhoneSnapshotBuilder
import com.dremarc.zafiro.reminders.NudgeKind
import com.dremarc.zafiro.reminders.ProactivePolicy
import com.dremarc.zafiro.reminders.ReminderConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset
import java.time.ZonedDateTime

class LocalAccessTest {
    private fun message(role: Role, text: String) = ChatMessage(id = 1, conversationId = "c", role = role, text = text, createdAt = 0)

    @Test
    fun `phone data moves from the system prompt to the user message`() {
        val block = "${PhoneSnapshotBuilder.HEADER}\nAhora: lun\nBatería: 15 %\n${PhoneSnapshotBuilder.FOOTER}"
        val request = LocalPrompt.fit("Base\n\n$block", emptyList(), "hola", emptyList())
        assertEquals("Base", request.system)
        assertTrue(request.userText.startsWith(LocalPrompt.SHORT_DATA_HEADER))
        assertTrue(request.userText.endsWith("hola"))
    }

    @Test
    fun `a clock only block is sent just for time questions`() {
        val block = "${PhoneSnapshotBuilder.HEADER}\nAhora: lun\n${PhoneSnapshotBuilder.FOOTER}"
        assertEquals("cuanto es 1+1", LocalPrompt.fit("Base\n\n$block", emptyList(), "cuanto es 1+1", emptyList()).userText)
        assertTrue(LocalPrompt.fit("Base\n\n$block", emptyList(), "qué hora es", emptyList()).userText.contains("Ahora:"))
    }

    @Test
    fun `history is short and without footers`() {
        val long = "x".repeat(3000) + ResponseMarks.via("Groq")
        val history = List(10) { message(Role.ASSISTANT, long) }
        val request = LocalPrompt.fit("Base", history, "hola", emptyList())
        assertTrue(request.history.size <= 5)
        assertTrue(request.history.all { it.text.length <= LocalPrompt.MAX_TURN_CHARS })
        assertFalse(LocalPrompt.fit("Base", listOf(message(Role.ASSISTANT, "ok" + ResponseMarks.via("Local"))), "a", emptyList())
            .history.single().text.contains("vía"))
    }

    @Test
    fun `replies with phone data are hidden from cloud providers`() {
        val history = listOf(message(Role.ASSISTANT, "Tienes dentista" + ResponseMarks.PHONE))
        assertEquals("…", ResponseMarks.withoutNotes(history).single().text)
    }

    @Test
    fun `learns only clear statements about the user`() {
        assertNotNull(AboutMeParser.parse("Me gusta el café sin azúcar."))
        assertNotNull(AboutMeParser.parse("prefiero respuestas cortas"))
        assertNotNull(AboutMeParser.parse("mi color favorito es el azul"))
        assertNull(AboutMeParser.parse("me gusta eso"))
        assertNull(AboutMeParser.parse("¿me gusta el café?"))
        assertNull(AboutMeParser.parse("me gustaría saber la hora"))
        assertNull(AboutMeParser.parse("abre WhatsApp"))
    }

    @Test
    fun `battery and tomorrow nudges are off by default and work when on`() {
        val zone = ZoneOffset.UTC
        val now = ZonedDateTime.of(2026, 12, 23, 21, 5, 0, 0, zone).toInstant().toEpochMilli()
        val event = CalendarEntry("Dentista", now + 12 * 3_600_000L, now + 13 * 3_600_000L, false)
        val low = BatteryInfo(15, false)
        assertNull(ProactivePolicy.decide(now, zone, ReminderConfig(), listOf(event), emptyList(), emptyMap(), low))
        val battery = ProactivePolicy.decide(now, zone, ReminderConfig(nudgeBattery = true), emptyList(), emptyList(), emptyMap(), low)
        assertEquals(NudgeKind.BATTERY, battery?.kind)
        assertNull(ProactivePolicy.decide(now, zone, ReminderConfig(nudgeBattery = true), emptyList(), emptyList(), emptyMap(), BatteryInfo(15, true)))
        val tomorrow = ProactivePolicy.decide(now, zone, ReminderConfig(nudgeTomorrow = true), listOf(event), emptyList(), emptyMap())
        assertEquals(NudgeKind.TOMORROW, tomorrow?.kind)
        assertNull(ProactivePolicy.decide(now, zone, ReminderConfig(nudgeTomorrow = true), listOf(event), emptyList(), mapOf(tomorrow!!.key to now)))
    }
}
