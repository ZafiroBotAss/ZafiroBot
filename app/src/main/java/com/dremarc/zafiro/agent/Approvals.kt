package com.dremarc.zafiro.agent

enum class ApprovalReason { POLICY, UNKNOWN_PREVIOUS }

class ApprovalRequest(
    val action: AgentAction,
    val tier: ApprovalTier,
    val reason: ApprovalReason,
    val level: ConnectionLevel,
    val mode: RunMode,
) {
    val actionHash: String get() = action.fingerprint
}

class ApprovalMemory {
    private val remembered = LinkedHashSet<String>()

    fun canRemember(tier: ApprovalTier): Boolean = tier <= ApprovalTier.LOW

    @Synchronized
    fun remember(permissionKey: String, tier: ApprovalTier): Boolean {
        if (!canRemember(tier) || permissionKey.isBlank()) return false
        remembered.add(permissionKey)
        return true
    }

    @Synchronized
    fun isRemembered(permissionKey: String): Boolean = permissionKey in remembered

    @Synchronized
    fun revoke(permissionKey: String): Boolean = remembered.remove(permissionKey)

    @Synchronized
    fun revokeAll() = remembered.clear()

    @Synchronized
    fun keys(): Set<String> = remembered.toSet()
}

class ApprovalGrants(
    private val ttlMillis: Long = 5 * 60_000L,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val grants = HashMap<String, Long>()

    @Synchronized
    fun grant(actionHash: String) {
        grants[actionHash] = clock() + ttlMillis
    }

    @Synchronized
    fun consume(actionHash: String): Boolean {
        val expires = grants.remove(actionHash) ?: return false
        return clock() < expires
    }

    @Synchronized
    fun revoke(actionHash: String): Boolean = grants.remove(actionHash) != null

    @Synchronized
    fun pending(): Int = grants.size
}
