package com.dremarc.zafiro.vault

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class ProposalWriter(
    private val writer: VaultWriter,
    private val clock: () -> Long = System::currentTimeMillis,
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
) {
    fun render(target: String, rationale: String, suggested: String): String {
        val date = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").format(Instant.ofEpochMilli(clock()).atZone(zone()))
        val link = target.removeSuffix(".md").replace("|", "").replace("]", "").replace("[", "")
        return buildString {
            append("---\ntags: [zafiro, propuesta]\nestado: pendiente\nfecha: $date\n---\n")
            append("# Propuesta para [[$link]]\n\n")
            append("## Motivo\n\n").append(rationale.trim()).append("\n\n")
            append("## Texto sugerido\n\n").append(suggested.trim()).append('\n')
        }
    }

    suspend fun propose(name: String, target: String, rationale: String, suggested: String): String? {
        val path = "${VaultLayout.PROPOSALS}/${VaultPath.safeFileName(name)}.md"
        return if (writer.write(path, render(target, rationale, suggested), "propuesta")) path else null
    }
}
