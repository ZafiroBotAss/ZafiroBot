package com.dremarc.zafiro.data.voice

import com.dremarc.zafiro.mods.ModArchive
import com.dremarc.zafiro.mods.ModTrust
import com.dremarc.zafiro.mods.RecommendedMod
import com.dremarc.zafiro.mods.RecommendedMods
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class VoiceAddonTest {

    private fun trusted(
        size: Long = VoiceAddonSpec.SIZE,
        sha256: String = VoiceAddonSpec.SHA256,
        packageName: String? = VoiceAddonSpec.PACKAGE,
        signers: List<String> = listOf(VoiceAddonSpec.SIGNER),
    ) = VoiceAddonSpec.trusted(size, sha256, packageName, signers)

    @Test
    fun onlyThePinnedApkIsAccepted() {
        assertTrue(trusted())
        assertFalse(trusted(size = VoiceAddonSpec.SIZE - 1))
        assertFalse(trusted(sha256 = "0".repeat(64)))
        assertFalse(trusted(packageName = "com.ejemplo.otra"))
        assertFalse(trusted(packageName = null))
        assertFalse(trusted(signers = emptyList()))
        assertFalse(trusted(signers = listOf(VoiceAddonSpec.SIGNER, "ff")))
    }

    @Test
    fun readsOnlySpanishWhenInstalled() {
        assertTrue(VoiceAddonSpec.canRead(true, "es-ES", 10, 4000))
        assertTrue(VoiceAddonSpec.canRead(true, "es", 4000, 4000))
        assertFalse(VoiceAddonSpec.canRead(false, "es", 10, 4000))
        assertFalse(VoiceAddonSpec.canRead(true, "en-US", 10, 4000))
        assertFalse(VoiceAddonSpec.canRead(true, "es", 0, 4000))
        assertFalse(VoiceAddonSpec.canRead(true, "es", 4001, 4000))
    }

    @Test
    fun bundledRecommendedModsMatchTheirPinAndValidate() {
        val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "lang").isDirectory }
        for (item in RecommendedMods.all.filterIsInstance<RecommendedMod.Bundled>()) {
            val bytes = File(root, "app/src/main/assets/${item.asset}").readBytes()
            assertTrue(ModTrust.matchesPin(bytes, item.sha256))
            assertEquals(item.size, bytes.size.toLong())
            val pkg = ModArchive.read(bytes).getOrThrow()
            assertEquals(item.id, pkg.manifest.id)
            assertArrayEquals(File(root, "docs/mods/${item.id}/mod.json").readBytes(), pkg.manifestBytes)
        }
    }
}
