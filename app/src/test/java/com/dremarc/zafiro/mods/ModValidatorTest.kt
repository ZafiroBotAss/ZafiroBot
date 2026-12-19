package com.dremarc.zafiro.mods

import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModValidatorTest {

    private fun errors(manifest: ModManifest) = ModValidator.validate(manifest)

    @Test
    fun acceptsMinimalMod() {
        assertEquals(emptyList<String>(), errors(ModTestData.manifest()))
    }

    @Test
    fun rejectsUnknownAndReservedActions() {
        val unknown = ModTestData.manifest(commands = listOf(ModCommand(listOf("borra todo"), listOf(ModStep("install_apk")))))
        assertTrue(errors(unknown).any { "install_apk" in it })
        val agent = ModTestData.manifest(commands = listOf(ModCommand(listOf("hazlo tu"), listOf(ModStep(ModValidator.AGENT_RUN)))))
        assertTrue(errors(agent).any { "agent.run" in it })
    }

    @Test
    fun rejectsBadIds() {
        listOf("ab", "Mayus", "con espacio", "../x", "a".repeat(41), "x_y").forEach { id ->
            assertFalse(id, errors(ModTestData.manifest(id = id)).isEmpty())
        }
        assertTrue(errors(ModTestData.manifest(id = "mi-mod-2")).isEmpty())
    }

    @Test
    fun rejectsScreenAndUnknownPermissions() {
        val screen = errors(ModTestData.manifest(permissions = listOf("voice.commands", "screen.act")))
        assertTrue(screen.any { "screen.act" in it })
        assertTrue(errors(ModTestData.manifest(permissions = listOf("voice.commands", "contacts.read"))).isNotEmpty())
        assertTrue(errors(ModTestData.manifest(permissions = listOf("voice.commands", "network:*.evil.com"))).isNotEmpty())
        assertTrue(errors(ModTestData.manifest(permissions = listOf("voice.commands", "network:api.example.com?"))).isEmpty())
    }

    @Test
    fun commandsNeedVoicePermission() {
        assertTrue(errors(ModTestData.manifest(permissions = emptyList())).isNotEmpty())
    }

    @Test
    fun rejectsEvilAndOversizedPatterns() {
        listOf("(a+)+$", "(.*)*", "(\\w+\\s?)*x", "((ab)+)+", "(x{2,})*", ".*.*.*.*a", "(a)\\1").forEach { pattern ->
            assertNotNull(pattern, ModValidator.patternProblem(pattern))
        }
        assertNotNull(ModValidator.patternProblem("a".repeat(201)))
        assertNotNull(ModValidator.patternProblem("(sin cerrar"))
        listOf("pon (?<genero>.+) para estudiar", "enfoque de (?<min>\\d{1,3}) minutos", "(?:hola|buenas)( zafiro)?", "[(+*]+")
            .forEach { assertNull(it, ModValidator.patternProblem(it)) }
        val evil = ModTestData.manifest(commands = listOf(ModCommand(listOf("(a+)+b"), listOf(ModStep("list_apps")))))
        assertTrue(errors(evil).isNotEmpty())
    }

    @Test
    fun placeholdersMustBeNamedGroupsOfEveryPattern() {
        val step = ModStep("web_search", mapOf("query" to JsonPrimitive("{tema}")))
        val ok = ModTestData.manifest(commands = listOf(ModCommand(listOf("busca (?<tema>.+)"), listOf(step))))
        assertTrue(errors(ok).isEmpty())
        val missing = ModTestData.manifest(commands = listOf(ModCommand(listOf("busca (?<tema>.+)", "investiga (?<x>.+)"), listOf(step))))
        assertTrue(errors(missing).any { "{tema}" in it })
    }

    @Test
    fun capsCommandCount() {
        val many = List(ModValidator.MAX_COMMANDS + 1) { ModCommand(listOf("orden $it"), listOf(ModStep("list_apps"))) }
        assertTrue(errors(ModTestData.manifest(commands = many)).isNotEmpty())
    }

    @Test
    fun plannerToolsNeedPermission() {
        val tool = PlannerTool("radio", "Opens a radio", mapOf("name" to "string"), listOf(ModStep("web_search", mapOf("query" to JsonPrimitive("{name}")))))
        assertTrue(errors(ModTestData.manifest(plannerTools = listOf(tool))).isNotEmpty())
        assertTrue(errors(ModTestData.manifest(permissions = listOf("voice.commands", "ai.planner"), plannerTools = listOf(tool))).isEmpty())
    }

    @Test
    fun minZafiroIsEnforced() {
        val manifest = ModTestData.manifest().copy(minZafiro = "9.0")
        assertTrue(ModValidator.validate(manifest, "1.20.0").isNotEmpty())
        assertTrue(ModValidator.validate(manifest.copy(minZafiro = "1.20"), "1.20.0").isEmpty())
    }
}
