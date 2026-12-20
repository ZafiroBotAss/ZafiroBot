package com.dremarc.zafiro.vault

import com.dremarc.zafiro.agent.ActionGate
import com.dremarc.zafiro.agent.ActionRisk
import com.dremarc.zafiro.agent.AgentAction
import com.dremarc.zafiro.agent.ConnectionLevel
import com.dremarc.zafiro.agent.GateResult
import com.dremarc.zafiro.agent.RunMode

class VaultWriter(
    private val vault: VaultAccess,
    private val gate: ActionGate,
    private val level: ConnectionLevel = ConnectionLevel.SAFE,
    private val mode: RunMode = RunMode.AUTO,
) {
    suspend fun write(path: String, text: String, summary: String = path): Boolean {
        val clean = VaultPath.normalize(path)
        val action = AgentAction(
            name = "vault.write",
            args = mapOf("path" to clean, "hash" to com.dremarc.zafiro.agent.Fingerprint.sha256(text)),
            risk = ActionRisk.WRITE_INTERNAL,
            summary = summary,
            scope = "vault",
        )
        return gate.run(action, level, mode, approve = { false }) { vault.writeText(clean, text) } is GateResult.Executed
    }

    suspend fun remove(path: String): Boolean {
        val clean = VaultPath.normalize(path)
        val action = AgentAction(
            name = "vault.cleanup",
            args = mapOf("path" to clean),
            risk = ActionRisk.WRITE_INTERNAL,
            summary = clean,
            scope = "vault",
        )
        return gate.run(action, level, mode, approve = { false }) { vault.delete(clean) } is GateResult.Executed
    }

    suspend fun writeIfChanged(path: String, text: String): Boolean {
        if (vault.readText(path) == text) return false
        return write(path, text)
    }
}
