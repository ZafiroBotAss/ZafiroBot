package com.dremarc.zafiro.mods

import com.dremarc.zafiro.voice.CommandParser
import com.dremarc.zafiro.voice.VoiceCommand
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModRegistryTest {

    private fun installed(manifest: ModManifest = ModTestData.sample, enabled: Boolean = true, granted: Set<String> = setOf("voice.commands", "ai.planner")) =
        InstalledMod(manifest, TrustLevel.LOCAL, enabled, granted)

    private var snapshot = ModsSnapshot(true, listOf(installed()))
    private val registry = ModRegistry { snapshot }

    @Test
    fun builtInParserLeavesSamplePhrasesToMods() {
        listOf("modo estudio", "modo estudio con jazz suave", "sintoniza la radio cadena ser").forEach {
            assertNull(it, CommandParser.parse(it))
        }
    }

    @Test
    fun matchesMacroWithSeveralSteps() {
        val macro = registry.match("Modo concentración.")
        assertEquals(
            VoiceCommand.ModMacro("ejemplo-musica", listOf(VoiceCommand.PlayMusic("lofi para estudiar", ""), VoiceCommand.SetTimer(1500, "Enfoque"))),
            macro,
        )
    }

    @Test
    fun interpolatesNamedGroups() {
        val macro = registry.match("modo estudio con jazz suave")
        assertEquals(listOf(VoiceCommand.PlayMusic("jazz suave para estudiar", "")), macro?.steps)
        val radio = registry.match("sintoniza la radio Cadena SER")
        assertEquals("Cadena SER radio en directo", (radio?.steps?.single() as VoiceCommand.OpenUrl).site)
    }

    @Test
    fun interpolationIsLiteralAndSanitized() {
        assertEquals("x {b} y", ModRegistry.interpolate("x {a} y", mapOf("a" to "{b}")))
        assertEquals("ab", ModRegistry.sanitize("{a}\u0000b"))
        assertEquals(ModRegistry.MAX_VALUE, ModRegistry.sanitize("z".repeat(500)).length)
        assertEquals("hola  mundo", ModRegistry.interpolate("hola {nadie} mundo", emptyMap()))
    }

    @Test
    fun killSwitchAndDisabledModsMatchNothing() {
        snapshot = snapshot.copy(globalEnabled = false)
        assertNull(registry.match("modo estudio"))
        assertEquals("", registry.plannerTools())
        snapshot = ModsSnapshot(true, listOf(installed(enabled = false)))
        assertNull(registry.match("modo estudio"))
        snapshot = ModsSnapshot(true, listOf(installed()))
        assertTrue(registry.match("modo estudio") != null)
    }

    @Test
    fun plannerToolsNeedGrantedPermission() {
        assertTrue(registry.plannerTools().contains("ejemplo-musica.musica_estudio {\"genre\": string}"))
        val macro = registry.resolveTool("ejemplo-musica.musica_estudio", JsonObject(mapOf("genre" to JsonPrimitive("jazz"))))
        assertEquals(VoiceCommand.ModMacro("ejemplo-musica", listOf(VoiceCommand.PlayMusic("jazz focus music", ""))), macro)
        snapshot = ModsSnapshot(true, listOf(installed(granted = setOf("voice.commands"))))
        assertEquals("", registry.plannerTools())
        assertNull(registry.resolveTool("ejemplo-musica.musica_estudio", JsonObject(emptyMap())))
    }

    @Test
    fun voicePermissionRequiredForCommands() {
        snapshot = ModsSnapshot(true, listOf(installed(granted = setOf("ai.planner"))))
        assertNull(registry.match("modo estudio"))
    }

    @Test
    fun noMatchForUnrelatedOrHugeInput() {
        assertNull(registry.match("pon una alarma a las siete"))
        assertNull(registry.match("modo estudio " + "x".repeat(400)))
    }

    @Test
    fun runtimeBudgetStopsSlowMatching() {
        val pattern = java.util.regex.Pattern.compile("(a|aa)*b")
        assertNull(ModRegistry.groupsOf(pattern, "a".repeat(60)))
    }
}
