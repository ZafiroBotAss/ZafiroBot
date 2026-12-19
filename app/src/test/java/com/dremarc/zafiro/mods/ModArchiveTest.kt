package com.dremarc.zafiro.mods

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ModArchiveTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val manifest = ModTestData.sampleText.toByteArray()

    @Test
    fun readsAndExtractsValidArchive() {
        val bytes = ModTestData.zip(mapOf("mod.json" to manifest, "LICENSE" to "Apache".toByteArray(), "i18n/en.json" to "{}".toByteArray()))
        val pkg = ModArchive.read(bytes).getOrThrow()
        assertEquals("ejemplo-musica", pkg.manifest.id)
        val dest = ModArchive.extract(pkg, temp.root)
        assertEquals(File(temp.root, "ejemplo-musica/1.0.0").canonicalPath, dest.canonicalPath)
        assertTrue(File(dest, "i18n/en.json").isFile)
    }

    @Test
    fun rejectsZipSlip() {
        listOf("../evil.json", "/abs.json", "a/../../b.json", "c:\\x.json", "a\\..\\b.json").forEach { name ->
            val bytes = ModTestData.zip(mapOf("mod.json" to manifest, name to "{}".toByteArray()))
            val error = ModArchive.read(bytes).exceptionOrNull()
            assertTrue(name, error is ModInstallException)
        }
        assertNull(ModArchive.safeEntryName("../x"))
        assertEquals("docs/a.md", ModArchive.safeEntryName("docs/a.md"))
        assertTrue(temp.root.parentFile!!.listFiles()!!.none { it.name == "evil.json" })
    }

    @Test
    fun rejectsOversizeAndTooManyEntries() {
        val big = ByteArray(ModArchive.MAX_ZIP_BYTES + 1)
        assertTrue(ModArchive.read(big).exceptionOrNull() is ModInstallException)
        val entries = (0..ModArchive.MAX_ENTRIES).associate { "f$it.txt" to ByteArray(1) } + ("mod.json" to manifest)
        assertTrue(ModArchive.read(ModTestData.zip(entries)).exceptionOrNull() is ModInstallException)
        val bomb = ModTestData.zip(mapOf("mod.json" to manifest, "big.txt" to ByteArray(ModArchive.MAX_ENTRY_BYTES + 1)))
        assertTrue(ModArchive.read(bomb).exceptionOrNull() is ModInstallException)
    }

    @Test
    fun rejectsCodeFilesAndMissingManifest() {
        assertTrue(ModArchive.read(ModTestData.zip(mapOf("mod.json" to manifest, "run.js" to ByteArray(1)))).isFailure)
        assertTrue(ModArchive.read(ModTestData.zip(mapOf("README.md" to ByteArray(1)))).isFailure)
        assertTrue(ModArchive.read("no soy un zip".toByteArray()).isFailure)
    }

    @Test
    fun rejectsInvalidManifestInsideArchive() {
        val screen = ModTestData.sampleText.replace("\"voice.commands\",", "\"voice.commands\", \"screen.act\",")
        val error = ModArchive.read(ModTestData.zip(mapOf("mod.json" to screen.toByteArray()))).exceptionOrNull()
        assertTrue(error is ModInstallException && "screen.act" in error.message.orEmpty())
    }
}
