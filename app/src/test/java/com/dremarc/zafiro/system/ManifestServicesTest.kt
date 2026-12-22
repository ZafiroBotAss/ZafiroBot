package com.dremarc.zafiro.system

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class ManifestServicesTest {
    private val bases = "Service|AccessibilityService|NotificationListenerService|VoiceInteractionService|" +
        "VoiceInteractionSessionService|TileService|RecognitionService"
    private val declaration = Regex("""(?m)^\s*(?:internal\s+|private\s+)?class\s+(\w+)\b[^{=\n]*:\s*(?:[\w.]+\.)?($bases)\s*\(""")

    private fun moduleDir(): File {
        val here = File(System.getProperty("user.dir"))
        return if (File(here, "src/main/AndroidManifest.xml").exists()) here else File(here, "app")
    }

    @Test
    fun everyServiceClassIsDeclaredInTheManifest() {
        val module = moduleDir()
        val manifest = File(module, "src/main/AndroidManifest.xml").readText()
        val declared = Regex("""<service[^>]*android:name="([^"]+)"""").findAll(manifest)
            .map { it.groupValues[1].substringAfterLast('.') }.toSet()
        val missing = File(module, "src/main/java").walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .flatMap { file -> declaration.findAll(file.readText()).map { it.groupValues[1] } }
            .filter { it !in declared }
            .toList()
        assertTrue("Servicios sin declarar en el manifiesto: $missing", missing.isEmpty())
    }

    @Test
    fun orbOverlayServiceIsDeclaredAndNotExported() {
        val manifest = File(moduleDir(), "src/main/AndroidManifest.xml").readText()
        val block = Regex("""<service[^>]*OrbOverlayService[^>]*/?>""", RegexOption.DOT_MATCHES_ALL).find(manifest)?.value
        assertTrue(block != null && block.contains("""android:exported="false""""))
    }
}
