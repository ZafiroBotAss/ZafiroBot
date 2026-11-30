package com.dremarc.grokbot.data.linux

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ProotCommandTest {

    private val layout = LinuxLayout(File("/fake/files/linux"))

    @Test
    fun loginShellStartsWithProotAndEndsInBashLogin() {
        val argv = ProotCommand.loginShell(layout)

        assertEquals(layout.proot.path, argv.first())
        assertTrue(argv.contains("--rootfs=${layout.rootfs.path}"))
        assertTrue(argv.contains("--change-id=0:0"))
        assertEquals(listOf("/bin/bash", "-l"), argv.takeLast(2))
    }

    @Test
    fun guestScriptPassesScriptAsSingleArgument() {
        val script = "curl -fsSL https://claude.ai/install.sh | bash && claude --version"

        val argv = ProotCommand.guestScript(layout, script)

        assertEquals(listOf("/bin/bash", "-o", "pipefail", "-c", script), argv.takeLast(5))
    }

    @Test
    fun guestEnvHasNoHostLoaderVariables() {
        val keys = ProotCommand.guestEnv().map { it.substringBefore('=') }

        assertFalse(keys.any { it.startsWith("LD_") || it.startsWith("PROOT_") })
        assertTrue("TMPDIR=/tmp" in ProotCommand.guestEnv())
        assertTrue("HOME=/root" in ProotCommand.guestEnv())
    }

    @Test
    fun hostEnvPointsLoaderAndLibrariesToAppFiles() {
        val env = ProotCommand.toPairs(ProotCommand.hostEnv(layout))

        assertEquals(layout.loader.path, env["PROOT_LOADER"])
        assertEquals(layout.runtimeDir.path, env["LD_LIBRARY_PATH"])
        assertEquals(layout.tmpDir.path, env["PROOT_TMP_DIR"])
        assertEquals(layout.l2sDir.path, env["PROOT_L2S_DIR"])
    }

    @Test
    fun toPairsKeepsEqualsInsideValue() {
        val pairs = ProotCommand.toPairs(listOf("A=b=c"))

        assertEquals("b=c", pairs["A"])
    }
}
