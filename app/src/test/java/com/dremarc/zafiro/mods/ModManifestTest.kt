package com.dremarc.zafiro.mods

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModManifestTest {

    @Test
    fun parsesSampleMod() {
        val manifest = ModTestData.sample
        assertEquals("ejemplo-musica", manifest.id)
        assertEquals("1.0.0", manifest.version)
        assertEquals(3, manifest.commands.size)
        assertEquals(listOf(ModPermission("voice.commands", false), ModPermission("ai.planner", true)), manifest.parsedPermissions)
        assertEquals("play_music", manifest.commands[0].steps[0].action)
        assertEquals(ModEntry.ENTRY_BUILTIN, manifest.entry.type)
        assertEquals(emptyList<String>(), ModValidator.validate(manifest, "1.20.0"))
    }

    @Test
    fun rejectsUnknownFieldsAndBrokenJson() {
        assertTrue(ModManifest.parse("""{"id":"abc","name":"A","version":"1","code":"alert(1)"}""").isFailure)
        assertTrue(ModManifest.parse("""{"id":"abc",""").isFailure)
    }

    @Test
    fun optionalPermissionSuffix() {
        assertEquals(ModPermission("network:api.example.com", true), ModPermission.parse("network:api.example.com?"))
        assertEquals("ai.planner?", ModPermission.parse("ai.planner?").raw)
    }
}
