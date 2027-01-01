package com.dremarc.zafiro.voice

import com.dremarc.zafiro.data.voice.SpeechText
import com.dremarc.zafiro.i18n.I18n
import com.dremarc.zafiro.reminders.PendingTask
import com.dremarc.zafiro.reminders.ReminderMessages
import com.dremarc.zafiro.reminders.ReminderResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class SpokenDetailTest {

    private val zone = ZoneId.of("UTC")
    private val now = ZonedDateTime.of(2027, 3, 4, 10, 0, 0, 0, zone).toInstant().toEpochMilli()

    @Before
    fun spanish() = I18n.use(I18n.BASE, emptyMap())

    private fun result(detail: String?) = ActionResult(true, "Mensaje largo completo.", detail)

    @Test
    fun nullDetailSaysTheFullMessageEmptySaysListoAndTextAddsIt() {
        assertNull(result(null).brief())
        assertEquals("Listo.", result("").brief())
        assertEquals("Listo, a Lima.", result("a Lima").brief())
        assertEquals("Mensaje largo completo.", result("").message)
    }

    @Test
    fun alarmUses12HourTimeThatTheSpeechReaderSaysAsMorning() {
        assertEquals("7:00 a. m.", SpokenDetail.alarm(7, 0))
        assertEquals("12:05 p. m.", SpokenDetail.alarm(12, 5))
        assertEquals("12:30 a. m.", SpokenDetail.alarm(0, 30))
        assertEquals("9:45 p. m.", SpokenDetail.alarm(21, 45))
        assertEquals("Listo, 7:00 a. m.", result(SpokenDetail.alarm(7, 0)).brief())
        assertEquals("Listo, 7 de la mañana.", SpeechText.forSpeech(result(SpokenDetail.alarm(7, 0)).brief()!!, "es"))
    }

    @Test
    fun timerSaysWholeWords() {
        assertEquals("10 minutos", SpokenDetail.timer(600))
        assertEquals("1 minuto", SpokenDetail.timer(60))
        assertEquals("1 hora y 30 minutos", SpokenDetail.timer(5400))
        assertEquals("1 hora, 2 minutos y 3 segundos", SpokenDetail.timer(3723))
        assertEquals("45 segundos", SpokenDetail.timer(45))
        assertEquals("Listo, 10 minutos.", result(SpokenDetail.timer(600)).brief())
    }

    @Test
    fun reminderDetailHasWhenAndTitleOrJustNoted() {
        val tomorrow = ZonedDateTime.of(2027, 3, 5, 17, 0, 0, 0, zone).toInstant().toEpochMilli()
        val today = ZonedDateTime.of(2027, 3, 4, 18, 30, 0, 0, zone).toInstant().toEpochMilli()
        val later = ZonedDateTime.of(2027, 3, 9, 8, 0, 0, 0, zone).toInstant().toEpochMilli()
        fun detail(due: Long?) = ReminderMessages.detail(ReminderResult.Created(PendingTask("1", "pagar luz", dueAt = due, createdAt = now)), zone, now)
        assertEquals("mañana 5:00 p. m.: pagar luz", detail(tomorrow))
        assertEquals("hoy 6:30 p. m.: pagar luz", detail(today))
        assertEquals("el 9 de marzo 8:00 a. m.: pagar luz", detail(later))
        assertEquals("anotado: pagar luz", detail(null))
        assertEquals(
            "Listo, mañana 5 de la tarde: pagar luz.",
            SpeechText.forSpeech(result(detail(tomorrow)).brief()!!, "es"),
        )
    }

    @Test
    fun reminderFailuresAndExistingOnesKeepTheirMessage() {
        val task = PendingTask("1", "x", createdAt = now)
        assertNull(ReminderMessages.detail(ReminderResult.Existing(task), zone, now))
        assertNull(ReminderMessages.detail(ReminderResult.PastDate, zone, now))
        assertNull(ReminderMessages.detail(ReminderResult.EmptyTitle, zone, now))
    }

    @Test
    fun navigateCallSmsAndWhatsApp() {
        assertEquals("Listo, a Plaza Mayor.", result(SpokenDetail.navigate("Plaza Mayor")).brief())
        assertEquals("Listo, pulsa llamar.", result(SpokenDetail.call()).brief())
        assertEquals("Listo, pulsa enviar.", result(SpokenDetail.sms()).brief())
        assertEquals("Listo, pulsa enviar.", result(SpokenDetail.whatsApp(withNumber = true)).brief())
        assertEquals("Listo, revisa el chat y pulsa enviar.", result(SpokenDetail.whatsApp(withNumber = false)).brief())
    }

    @Test
    fun youtubeResultsPageSaysPickOne() {
        assertEquals("Listo, elige uno.", result(SpokenDetail.youTubeResults()).brief())
    }

    private fun macro(vararg steps: Pair<VoiceCommand, ActionResult>): ActionResult = runBlocking {
        val byCommand = steps.toMap()
        ModMacroRunner.run(
            steps.map { it.first }, ConfirmationGate(), prepare = { it }, confirm = { true },
            execute = { byCommand.getValue(it.command) }, keepReplies = true,
        )
    }

    @Test
    fun macroSaysOneListoWithTheNonEmptyDetails() {
        val open = VoiceCommand.OpenApp("spotify") to ActionResult(true, "Abriendo Spotify.", "")
        val alarm = VoiceCommand.SetAlarm(7, 0, "") to ActionResult(true, "Alarma puesta a las 07:00.", SpokenDetail.alarm(7, 0))
        val timer = VoiceCommand.SetTimer(600, "") to ActionResult(true, "Temporizador de 10 min puesto.", SpokenDetail.timer(600))
        val result = macro(open, alarm, timer)
        assertEquals("Abriendo Spotify. Alarma puesta a las 07:00. Temporizador de 10 min puesto.", result.message)
        assertNull(result.detail)
        assertEquals("Listo, 7:00 a. m., 10 minutos.", result.brief())
        assertEquals("Listo.", macro(open).brief())
    }

    @Test
    fun macroKeepsRepliesInTheirPlace() {
        val reply = VoiceCommand.Reply("Son 345.") to ActionResult(true, "Son 345.")
        val open = VoiceCommand.OpenApp("calculadora") to ActionResult(true, "Abriendo Calculadora.", "")
        assertEquals("Son 345. Listo.", macro(reply, open).brief())
        assertEquals("Listo. Son 345.", macro(open, reply).brief())
        // Sin ningún paso con detalle no hay versión corta: se dice el texto completo.
        assertNull(macro(reply).brief())
    }

    @Test
    fun bridgeAlwaysGetsTheFullMessage() {
        val full = PlaybackPolicy.searchIntentResult("Milo J", "Spotify")
        assertEquals("Listo.", full.brief())
        assertEquals(full.message, full.bridgeText())
        assertTrue(full.bridgeText().length > 20)
        val plan = ActionResult(true, "Abriendo Spotify. Alarma puesta.", spoken = "Listo.")
        assertEquals("Abriendo Spotify. Alarma puesta.", plan.bridgeText())
        assertFalse(plan.bridgeText() == plan.brief())
    }
}
