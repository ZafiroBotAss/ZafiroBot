package com.dremarc.grokbot.data.linux

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.GZIPOutputStream

class TarGzExtractorTest {

    @get:Rule
    val tmp = TemporaryFolder()

    // Crear enlaces simbólicos en Windows exige privilegios; esos tests se omiten allí.
    private val posix = !System.getProperty("os.name").orEmpty().startsWith("Windows")

    @Test
    fun extractsFilesDirsSymlinksAndHardlinks() {
        assumeTrue(posix)
        val tar = TarBuilder()
        tar.entry("usr/", '5')
        tar.entry("usr/bin/tool", '0', "hello".toByteArray(), mode = 493)
        tar.entry("usr/bin/tool2", '1', link = "usr/bin/tool")
        tar.entry("bin", '2', link = "usr/bin")
        tar.entry("usr/abs", '2', link = "/etc/os-release")
        val archive = tar.gzip()
        val root = File(tmp.root, "rootfs")

        val stats = TarGzExtractor(root).extract(archive)

        assertEquals(1, stats.files)
        assertEquals(2, stats.symlinks)
        assertEquals(1, stats.hardlinks)
        assertEquals("hello", File(root, "usr/bin/tool").readText())
        assertTrue(File(root, "usr/bin/tool").canExecute())
        assertEquals("tool", Files.readSymbolicLink(File(root, "usr/bin/tool2").toPath()).toString())
        assertEquals("hello", File(root, "usr/bin/tool2").readText())
        assertEquals("usr/bin", Files.readSymbolicLink(File(root, "bin").toPath()).toString())
        assertEquals("/etc/os-release", Files.readSymbolicLink(File(root, "usr/abs").toPath()).toString())
    }

    @Test
    fun rejectsParentTraversal() {
        val tar = TarBuilder()
        tar.entry("../evil", '0', "x".toByteArray())
        val root = File(tmp.root, "rootfs")

        assertThrows(LinuxSetupException::class.java) {
            TarGzExtractor(root).extract(tar.gzip())
        }
        assertFalse(File(tmp.root, "evil").exists())
    }

    @Test
    fun rejectsWritingThroughSymlinkAlreadyCreated() {
        assumeTrue(posix)
        val tar = TarBuilder()
        tar.entry("escape", '2', link = "../outside")
        tar.entry("escape/pwned", '0', "x".toByteArray())
        val root = File(tmp.root, "rootfs")

        assertThrows(LinuxSetupException::class.java) {
            TarGzExtractor(root).extract(tar.gzip())
        }
        assertFalse(File(tmp.root, "outside/pwned").exists())
    }

    @Test
    fun paxPathOverridesShortName() {
        val longName = "a/".repeat(60) + "file.txt"
        val tar = TarBuilder()
        tar.entry("PaxHeader", 'x', paxRecord("path", longName))
        tar.entry("short", '0', "pax".toByteArray())
        val root = File(tmp.root, "rootfs")

        TarGzExtractor(root).extract(tar.gzip())

        assertEquals("pax", File(root, longName).readText())
    }

    @Test
    fun gnuLongNameIsUsed() {
        val longName = "b/".repeat(60) + "gnu.txt"
        val data = (longName + "\u0000").toByteArray()
        val tar = TarBuilder()
        tar.entry("././@LongLink", 'L', data)
        tar.entry("trunc", '0', "gnu".toByteArray())
        val root = File(tmp.root, "rootfs")

        TarGzExtractor(root).extract(tar.gzip())

        assertEquals("gnu", File(root, longName).readText())
    }

    @Test
    fun corruptHeaderChecksumFails() {
        val block = header("file", 0, '0', 420, "")
        block[0] = 'X'.code.toByte()
        val tar = TarBuilder()
        tar.raw(block)
        val root = File(tmp.root, "rootfs")

        assertThrows(LinuxSetupException::class.java) {
            TarGzExtractor(root).extract(tar.gzip())
        }
    }

    // Constructor de tar ustar mínimo para los tests.

    private class TarBuilder {
        private val out = ByteArrayOutputStream()

        fun entry(name: String, type: Char, data: ByteArray = ByteArray(0), link: String = "", mode: Int = 420) {
            out.write(header(name, data.size.toLong(), type, mode, link))
            out.write(data)
            padTo512(data.size)
        }

        fun raw(bytes: ByteArray) = out.write(bytes)

        private fun padTo512(size: Int) {
            out.write(ByteArray((512 - size % 512) % 512))
        }

        fun gzip(): File {
            out.write(ByteArray(1024))
            val file = File.createTempFile("archive", ".tar.gz")
            file.deleteOnExit()
            GZIPOutputStream(file.outputStream()).use { it.write(out.toByteArray()) }
            return file
        }
    }

    companion object {
        fun header(name: String, size: Long, type: Char, mode: Int, link: String): ByteArray {
            val h = ByteArray(512)
            fun put(s: String, offset: Int, length: Int) {
                val bytes = s.toByteArray()
                bytes.copyInto(h, offset, 0, minOf(length, bytes.size))
            }
            put(name, 0, 100)
            put(octal(mode.toLong(), 7), 100, 8)
            put(octal(0, 7), 108, 8)
            put(octal(0, 7), 116, 8)
            put(octal(size, 11), 124, 12)
            put(octal(0, 11), 136, 12)
            for (i in 148 until 156) h[i] = ' '.code.toByte()
            h[156] = type.code.toByte()
            put(link, 157, 100)
            put("ustar\u0000", 257, 6)
            put("00", 263, 2)
            var sum = 0L
            for (b in h) sum += (b.toLong() and 0xff)
            put(octal(sum, 6) + "\u0000 ", 148, 8)
            return h
        }

        fun paxRecord(key: String, value: String): ByteArray {
            val body = " $key=$value\n"
            var length = body.length + 1
            while (length != body.length + length.toString().length) length++
            return "$length$body".toByteArray()
        }

        private fun octal(value: Long, digits: Int): String =
            value.toString(8).padStart(digits, '0')
    }
}
