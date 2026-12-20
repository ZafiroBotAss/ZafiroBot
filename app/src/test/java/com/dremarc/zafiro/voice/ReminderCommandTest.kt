package com.dremarc.zafiro.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderCommandTest {
    private fun parse(text: String) = CommandParser.parse(text)

    @Test fun remindMe() =
        assertEquals(VoiceCommand.AddReminder("llamar al médico mañana a las 9"), parse("Zafiro, recuérdame llamar al médico mañana a las 9"))

    @Test fun remindMeThat() =
        assertEquals(VoiceCommand.AddReminder("comprar pan en 2 horas"), parse("recuérdame que comprar pan en 2 horas"))

    @Test fun createReminder() =
        assertEquals(VoiceCommand.AddReminder("el viernes pagar el alquiler"), parse("crea un recordatorio para el viernes pagar el alquiler"))

    @Test fun notePending() =
        assertEquals(VoiceCommand.AddReminder("comprar leche"), parse("anota pendiente comprar leche"))

    @Test fun notePendingWithArticle() =
        assertEquals(VoiceCommand.AddReminder("llamar a Ana"), parse("apunta un pendiente: llamar a Ana"))

    @Test fun addToPendingList() =
        assertEquals(VoiceCommand.AddReminder("sacar la basura"), parse("añade sacar la basura a mis pendientes"))

    @Test fun listPending() = assertEquals(VoiceCommand.ListReminders, parse("¿qué tengo pendiente?"))

    @Test fun listPendingVariants() {
        assertEquals(VoiceCommand.ListReminders, parse("Zafiro, qué tengo pendiente hoy"))
        assertEquals(VoiceCommand.ListReminders, parse("dime mis pendientes"))
        assertEquals(VoiceCommand.ListReminders, parse("lee mis recordatorios"))
    }

    @Test fun reminderIsNotAConfirmedCommand() {
        assertFalse(VoiceCommand.AddReminder("x").requiresConfirmation())
        assertFalse(VoiceCommand.ListReminders.requiresConfirmation())
    }

    @Test fun existingCommandsStillWin() {
        assertEquals(VoiceCommand.SetTimer(300), parse("pon un temporizador de 5 minutos"))
        assertTrue(parse("mándale un mensaje a Ana que llego tarde") is VoiceCommand.SendMessage)
        assertEquals(VoiceCommand.OpenApp("Spotify"), parse("abre Spotify"))
    }
}
