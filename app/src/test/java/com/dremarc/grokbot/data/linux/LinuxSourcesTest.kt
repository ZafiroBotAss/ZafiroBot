package com.dremarc.grokbot.data.linux

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files

class LinuxSourcesTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val hex64 = Regex("^[0-9a-f]{64}$")

    @Test
    fun sha256MatchesKnownVector() {
        val file = tmp.newFile("abc.txt").apply { writeText("abc") }

        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", sha256Hex(file))
    }

    @Test
    fun pinnedHashesAreWellFormed() {
        assertTrue(hex64.matches(LinuxSources.UBUNTU_SHA256))
        LinuxSources.RUNTIME_FILES.forEach { assertTrue(it.name, hex64.matches(it.sha256)) }
        assertEquals(4, LinuxSources.RUNTIME_FILES.size)
    }

    @Test
    fun deleteTreeDoesNotFollowSymlinks() {
        assumeTrue(!System.getProperty("os.name").orEmpty().startsWith("Windows"))

        val outside = tmp.newFolder("outside")
        val keep = File(outside, "keep.txt").apply { writeText("keep") }
        val rootfs = File(tmp.root, "rootfs").apply { mkdirs() }
        Files.createSymbolicLink(File(rootfs, "link").toPath(), outside.toPath())

        deleteTree(rootfs)

        assertFalse(rootfs.exists())
        assertTrue(keep.exists())
        assertEquals("keep", keep.readText())
    }
}
