package com.dremarc.zafiro.mods

import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object ModTestData {
    val root: File = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "lang").isDirectory }

    val sampleText: String get() = File(root, "docs/mods/ejemplo-musica/mod.json").readText()

    val sample: ModManifest get() = ModManifest.parse(sampleText).getOrThrow()

    fun manifest(
        id: String = "prueba",
        permissions: List<String> = listOf("voice.commands"),
        commands: List<ModCommand> = listOf(ModCommand(listOf("hola zafiro"), listOf(ModStep("list_apps")))),
        plannerTools: List<PlannerTool> = emptyList(),
    ) = ModManifest(id = id, name = "Prueba", version = "1.0", permissions = permissions, commands = commands, plannerTools = plannerTools)

    fun zip(entries: Map<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            entries.forEach { (name, data) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(data)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }
}
