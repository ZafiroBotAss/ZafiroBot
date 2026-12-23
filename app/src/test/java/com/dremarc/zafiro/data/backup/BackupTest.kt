package com.dremarc.zafiro.data.backup

import com.dremarc.zafiro.ui.terminal.asLink
import com.dremarc.zafiro.ui.terminal.isCutLoginLink
import com.dremarc.zafiro.ui.terminal.pickLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class BackupTest {

    @Test
    fun roundTrip() {
        val backup = BackupFile(
            conversations = listOf(BackupConversation("Hola", listOf(BackupMessage("USER", "¿qué tal?", 1)))),
            city = "Lima",
        )
        assertEquals(backup, decodeBackup(encodeBackup(backup)))
    }

    @Test
    fun largeExportCanBeImported() {
        val message = BackupMessage("USER", "ñ".repeat(1024 * 1024), 1)
        val backup = BackupFile(conversations = listOf(BackupConversation("Grande", List(11) { message })))
        val output = ByteArrayOutputStream()
        writeBackup(backup, output)
        assertTrue(output.size() > 20 * 1024 * 1024)
        assertEquals(backup, readBackup(output.toByteArray().inputStream()))
    }

    @Test
    fun rejectsForeignOrNewerFiles() {
        assertThrows(IllegalArgumentException::class.java) { decodeBackup("{}") }
        assertThrows(IllegalArgumentException::class.java) { decodeBackup("no es json") }
        assertThrows(IllegalArgumentException::class.java) { decodeBackup(encodeBackup(BackupFile(version = 99))) }
    }

    @Test
    fun picksTerminalLinks() {
        assertEquals("https://b.pe/x", pickLink(null, "ver https://a.pe y luego https://b.pe/x."))
        assertEquals("https://copiado.pe", pickLink("https://copiado.pe", "https://a.pe"))
        assertNull(pickLink(null, "sin enlaces http://inseguro.pe"))
        assertNull(asLink("texto con https://a.pe"))
        assertTrue(isCutLoginLink("https://claude.ai/oauth/authorize?abc"))
    }
}
