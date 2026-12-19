package com.dremarc.zafiro.agent

enum class ConnectionLevel { READONLY, SAFE, FULL }

enum class RunMode { SUGGEST, AUTO, GATED, FULL }

sealed interface Decision {
    data object Allow : Decision
    data class NeedsApproval(val tier: ApprovalTier) : Decision
    data class Deny(val reason: String) : Decision
}

object PermissionPolicy {
    val DEFAULT_LEVEL = ConnectionLevel.READONLY
    val DEFAULT_MODE = RunMode.GATED

    fun effective(level: ConnectionLevel, mode: RunMode): ConnectionLevel {
        val cap = when (mode) {
            RunMode.SUGGEST -> ConnectionLevel.READONLY
            RunMode.AUTO -> ConnectionLevel.SAFE
            RunMode.GATED -> ConnectionLevel.SAFE
            RunMode.FULL -> ConnectionLevel.FULL
        }
        return if (level.ordinal <= cap.ordinal) level else cap
    }

    fun decide(
        action: AgentAction,
        level: ConnectionLevel = DEFAULT_LEVEL,
        mode: RunMode = DEFAULT_MODE,
    ): Decision {
        val effective = effective(level, mode)
        return when (action.risk) {
            ActionRisk.READ -> Decision.Allow
            ActionRisk.WRITE_INTERNAL -> when {
                effective == ConnectionLevel.READONLY -> Deny.readOnly(action)
                mode == RunMode.GATED -> Decision.NeedsApproval(ApprovalTier.LOW)
                else -> Decision.Allow
            }
            else -> when {
                effective == ConnectionLevel.READONLY -> Deny.readOnly(action)
                effective == ConnectionLevel.SAFE && mode != RunMode.GATED -> Decision.Deny(
                    "accion ${action.risk} no permitida sin puerta de aprobacion (nivel $level, modo $mode)",
                )
                else -> Decision.NeedsApproval(action.risk.tier)
            }
        }
    }

    private object Deny {
        fun readOnly(action: AgentAction) =
            Decision.Deny("accion ${action.risk} bloqueada: permiso efectivo de solo lectura")
    }
}
