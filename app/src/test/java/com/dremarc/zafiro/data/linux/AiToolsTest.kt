package com.dremarc.zafiro.data.linux

import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.domain.model.FreeProvider
import com.dremarc.zafiro.domain.model.FreeProviderSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AiToolsTest {
    private val keys = mapOf(
        FreeProvider.GROQ to FreeProviderSettings(apiKeys = listOf(" g1 ")),
        FreeProvider.GROK to FreeProviderSettings(apiKeys = listOf("x1")),
        FreeProvider.GEMINI to FreeProviderSettings(apiKeys = listOf("")),
    )

    @Test
    fun keysOnlyWhenEnabledAndNeverAnthropic() {
        assertTrue(terminalKeys(AppSettings(apiKey = "sk-ant", freeAi = keys)).isEmpty())
        val env = terminalKeys(AppSettings(apiKey = "sk-ant", freeAi = keys, terminalKeys = true))
        assertEquals(mapOf("GROQ_API_KEY" to "g1", "XAI_API_KEY" to "x1"), env)
    }

    @Test
    fun onlyFirstActiveKeyIsPassed() {
        val multi = mapOf(
            FreeProvider.GROQ to FreeProviderSettings(apiKeys = listOf("", " g1 ", "g2")),
            FreeProvider.GEMINI to FreeProviderSettings(apiKeys = listOf(" ", "")),
        )
        val env = terminalKeys(AppSettings(freeAi = multi, terminalKeys = true))
        assertEquals(mapOf("GROQ_API_KEY" to "g1"), env)
    }

    @Test
    fun secretsNeverReachProotArguments() {
        val layout = LinuxLayout(File("/fake/files/linux"))
        val argv = ProotCommand.loginShell(layout, inherit = true)

        assertFalse("-i" in argv)
        assertFalse(argv.any { "API_KEY" in it })
        // Lo propio de PRoot no pasa a Ubuntu.
        ProotCommand.hostEnv(layout).map { it.substringBefore('=') }.filter { it != "PATH" }
            .forEach { assertEquals("-u", argv[argv.indexOf(it) - 1]) }
        assertTrue("-i" in ProotCommand.loginShell(layout))
    }

    @Test
    fun installScriptVerifiesNodeBeforeUsingIt() {
        AiTool.values().forEach { tool ->
            val script = toolInstallScript(tool)
            assertTrue(script.startsWith("set -e"))
            assertTrue(script.indexOf("sha256sum -c") in 0 until script.indexOf("tar -xzf"))
            assertTrue("npm install -g --no-fund --no-audit ${tool.npmPackage}" in script)
            assertTrue(script.endsWith("${tool.command} --version"))
        }
    }

    @Test
    fun bundledTcodeMatchesItsPublishedHash() {
        val asset = File("src/main/assets/${LinuxSources.TCODE_ASSET}")
        assertTrue(asset.isFile)
        assertEquals(LinuxSources.TCODE_SHA256, sha256Hex(asset))
    }
}
