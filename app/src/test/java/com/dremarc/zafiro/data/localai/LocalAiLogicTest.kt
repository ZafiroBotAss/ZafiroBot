package com.dremarc.zafiro.data.localai

import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.domain.model.Attachment
import com.dremarc.zafiro.domain.model.ChatMessage
import com.dremarc.zafiro.domain.model.FreeProvider
import com.dremarc.zafiro.domain.model.FreeProviderSettings
import com.dremarc.zafiro.domain.model.NativeLease
import com.dremarc.zafiro.domain.model.NativeLocal
import com.dremarc.zafiro.domain.model.NativeLocalEngine
import com.dremarc.zafiro.domain.model.Role
import com.dremarc.zafiro.domain.model.freeSettingsFor
import com.dremarc.zafiro.domain.tasks.TASK_RULE
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File

class LocalAiLogicTest {
    @get:Rule val folder = TemporaryFolder()

    @After
    fun reset() {
        NativeLocal.engine = null
    }

    private fun tar(vararg entries: Triple<String, Char, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        for ((name, type, data) in entries) {
            val header = ByteArray(512)
            name.toByteArray().copyInto(header)
            "%011o".format(data.size).toByteArray().copyInto(header, 124)
            header[156] = type.code.toByte()
            out.write(header)
            out.write(data)
            out.write(ByteArray((512 - data.size % 512) % 512))
        }
        out.write(ByteArray(1024))
        return out.toByteArray()
    }

    @Test
    fun extractsOnlyWantedRegularFiles() {
        val dest = folder.newFolder("a", "out")
        val archive = tar(
            Triple("pre/good", '0', byteArrayOf(1, 2, 3)),
            Triple("pre/../escape", '0', byteArrayOf(4)),
            Triple("../good", '0', byteArrayOf(5)),
            Triple("pre/link", '2', byteArrayOf()),
            Triple("pre/other", '0', ByteArray(700)),
        )
        val found = TarExtractor.extract(archive.inputStream(), "pre/", setOf("good", "link", "../escape"), dest)
        assertEquals(setOf("good"), found)
        assertArrayEquals(byteArrayOf(1, 2, 3), File(dest, "good").readBytes())
        assertEquals(listOf("good"), dest.list()!!.toList())
        assertFalse(File(dest.parentFile, "escape").exists())
    }

    @Test
    fun serverListensOnlyOnLoopbackAndNeverGetsTheKeyAsArgument() {
        val command = serverCommand("/x/llama-server", "/x/m.gguf", 4567)
        assertEquals("127.0.0.1", command[command.indexOf("--host") + 1])
        assertEquals("2048", command[command.indexOf("-c") + 1])
        assertFalse(command.any { it.startsWith("--api-key") })
    }

    @Test
    fun shortensPromptAndDropsOldHistory() {
        val prompt = AppSettings.DEFAULT_SYSTEM_PROMPT + "\n\n" + TASK_RULE + "\n\nEl usuario se llama Ana."
        assertEquals(LocalPrompt.SHORT + "\n\nEl usuario se llama Ana.", LocalPrompt.system(prompt))
        val history = listOf(
            ChatMessage(0, "c", Role.USER, "a".repeat(4000), 0),
            ChatMessage(0, "c", Role.ASSISTANT, "b".repeat(3000), 0),
            ChatMessage(0, "c", Role.USER, "reciente", 0),
        )
        val fitted = LocalPrompt.fit(prompt, history, "hola", listOf(Attachment.Text("n.txt", "c".repeat(9000))))
        assertEquals(listOf("reciente"), fitted.history.map { it.text })
        assertEquals(LocalPrompt.MAX_FILE_CHARS, (fitted.attachments.single() as Attachment.Text).content.length)
    }

    @Test
    fun nativeEngineReplacesTheManualKeyOnlyWhileOn() {
        val settings = AppSettings(freeAi = mapOf(FreeProvider.LOCAL to FreeProviderSettings(listOf("manual"), "mio")))
        NativeLocal.engine = object : NativeLocalEngine {
            override val apiKey = "auto"
            override val model = "Qwen"
            override suspend fun open(): NativeLease = error("unused")
        }
        assertEquals("auto", settings.freeSettingsFor(FreeProvider.LOCAL).apiKey)
        assertTrue(settings.freeSettingsFor(FreeProvider.GROQ).apiKey.isEmpty())
        NativeLocal.engine = null
        assertEquals("manual", settings.freeSettingsFor(FreeProvider.LOCAL).apiKey)
    }
}
