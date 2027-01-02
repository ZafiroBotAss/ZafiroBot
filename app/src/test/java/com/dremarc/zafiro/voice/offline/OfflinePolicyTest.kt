package com.dremarc.zafiro.voice.offline

import com.dremarc.zafiro.data.radar.Briefing
import com.dremarc.zafiro.voice.VoiceCommand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflinePolicyTest {
    @Test
    fun webAndVideoNeedInternetButLocalThingsDoNot() {
        assertTrue(OfflinePolicy.needsInternet(VoiceCommand.WebSearch("receta")))
        assertTrue(OfflinePolicy.needsInternet(VoiceCommand.PlayVideo("", "milo j")))
        assertTrue(OfflinePolicy.needsInternet(VoiceCommand.PlayMusic("milo j", "youtube")))
        assertTrue(OfflinePolicy.needsInternet(VoiceCommand.OpenUrl("example", url = "https://example.org")))
        assertFalse(OfflinePolicy.needsInternet(VoiceCommand.PlayMusic("milo j", "spotify")))
        assertFalse(OfflinePolicy.needsInternet(VoiceCommand.PlayMusic("milo j")))
        assertFalse(OfflinePolicy.needsInternet(VoiceCommand.OpenApp("youtube")))
        assertFalse(OfflinePolicy.needsInternet(VoiceCommand.SetAlarm(7, 0)))
        assertFalse(OfflinePolicy.needsInternet(VoiceCommand.AddReminder("tomar agua")))
    }

    @Test
    fun savedQuestionsAreWholeSentences() {
        assertEquals(OfflinePolicy.Saved.WEATHER, OfflinePolicy.savedQuestion("¿Cómo está el clima?"))
        assertEquals(OfflinePolicy.Saved.WEATHER, OfflinePolicy.savedQuestion("va a llover"))
        assertEquals(OfflinePolicy.Saved.DOLLAR, OfflinePolicy.savedQuestion("a cuánto está el dólar"))
        assertEquals(OfflinePolicy.Saved.DOLLAR, OfflinePolicy.savedQuestion("dime el precio del dólar"))
        assertEquals(OfflinePolicy.Saved.HOLIDAY, OfflinePolicy.savedQuestion("cuándo es el próximo feriado"))
        assertNull(OfflinePolicy.savedQuestion("cómo está el clima en Tokio"))
        assertNull(OfflinePolicy.savedQuestion("dile a ana que el dólar subió"))
        assertNull(OfflinePolicy.savedQuestion("explícame el clima de la selva"))
        assertNull(OfflinePolicy.savedQuestion(""))
    }

    @Test
    fun savedAnswerUsesWhatTheRadarKeptAndSaysHowOldItIs() {
        val briefing = Briefing(city = "Lima", weather = "Lima: 22 °C", dollar = "USD 3,75", holiday = null, updatedAt = 1_000_000)
        val now = 1_000_000 + 5 * 60_000L
        assertEquals("Sin internet. Lo último que guardé, hace 5 minutos: Lima: 22 °C", OfflinePolicy.savedAnswer(OfflinePolicy.Saved.WEATHER, briefing, now))
        assertEquals("Sin internet y no tengo nada guardado de eso.", OfflinePolicy.savedAnswer(OfflinePolicy.Saved.HOLIDAY, briefing, now))
        assertEquals("Sin internet y no tengo nada guardado de eso.", OfflinePolicy.savedAnswer(OfflinePolicy.Saved.DOLLAR, null, now))
        assertEquals("Sin internet y no tengo nada guardado de eso.", OfflinePolicy.savedAnswer(OfflinePolicy.Saved.DOLLAR, briefing.copy(updatedAt = 0), now))
    }

    @Test
    fun agoIsReadableAndNeverNegative() {
        assertEquals("hace un momento", OfflinePolicy.ago(-5_000))
        assertEquals("hace un momento", OfflinePolicy.ago(30_000))
        assertEquals("hace 1 minuto", OfflinePolicy.ago(60_000))
        assertEquals("hace 59 minutos", OfflinePolicy.ago(59 * 60_000L))
        assertEquals("hace 1 hora", OfflinePolicy.ago(60 * 60_000L))
        assertEquals("hace 5 horas", OfflinePolicy.ago(5 * 60 * 60_000L))
        assertEquals("hace 1 día", OfflinePolicy.ago(24 * 60 * 60_000L))
        assertEquals("hace 3 días", OfflinePolicy.ago(3 * 24 * 60 * 60_000L))
    }

    @Test
    fun messagesListWhatStillWorks() {
        assertTrue(OfflinePolicy.needsInternetMessage().startsWith("Eso necesita internet."))
        assertTrue(OfflinePolicy.noAiMessage().contains("la IA del teléfono no está activa"))
        assertTrue(OfflinePolicy.whatStillWorks().contains("WhatsApp"))
    }
}
