package com.dremarc.zafiro.data.backup

import com.dremarc.zafiro.data.whatsapp.store.InMemoryVault
import com.dremarc.zafiro.data.whatsapp.store.StoredMessage
import com.dremarc.zafiro.data.whatsapp.store.WhatsAppMessageStore
import com.dremarc.zafiro.domain.routing.ResponseMarks
import kotlinx.serialization.descriptors.elementNames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Los mensajes de WhatsApp guardados en el teléfono nunca entran en la copia de seguridad JSON. */
class BackupWhatsAppTest {
    private val secret = "texto-privado-de-whatsapp-7391"

    @Test
    fun backupFormatHasNoFieldForSavedMessages() {
        // Si alguien añade un campo a la copia, esta prueba falla y obliga a revisar la privacidad.
        assertEquals(
            setOf("format", "version", "conversations", "settings", "city", "reminders", "dailyEnabled", "dailyHour"),
            BackupFile.serializer().descriptor.elementNames.toSet(),
        )
        assertEquals(
            setOf("role", "text", "createdAt", "sources"),
            BackupMessage.serializer().descriptor.elementNames.toSet(),
        )
    }

    @Test
    fun exportedJsonDoesNotContainStoredMessages() {
        val store = WhatsAppMessageStore(InMemoryVault(), clock = { 1_000_000_000L }, schedule = { it() })
        store.add(StoredMessage("Ana Demo", "Ana Demo", secret, 999_999_000L))
        assertEquals(1, store.info().count)
        val json = encodeBackup(BackupFile(conversations = listOf(BackupConversation("Hola", listOf(BackupMessage("USER", "¿qué tal?", 1))))))
        assertFalse(json.contains(secret))
        assertFalse(json.contains("Ana Demo"))
    }

    @Test
    fun answersThatUsedSavedMessagesAreExportedAsEllipsis() {
        val reply = "Ana dice: $secret" + ResponseMarks.WHATSAPP
        val convs = listOf(
            BackupConversation(
                "¿Qué me escribió Ana?",
                listOf(BackupMessage("USER", "qué me escribió Ana", 1), BackupMessage("ASSISTANT", reply, 2), BackupMessage("ASSISTANT", "otra cosa", 3)),
            ),
        )
        val clean = withoutWhatsAppData(convs)
        assertEquals(listOf("qué me escribió Ana", "…", "otra cosa"), clean[0].messages.map { it.text })
        assertFalse(encodeBackup(BackupFile(conversations = clean)).contains(secret))
        // Lo demás queda igual.
        assertEquals(convs[0].messages[0], clean[0].messages[0])
    }

    @Test
    fun theWhatsAppMarkHidesTheAnswerFromOtherAis() {
        assertTrue(ResponseMarks.usedLocalData("respuesta" + ResponseMarks.WHATSAPP))
    }
}
