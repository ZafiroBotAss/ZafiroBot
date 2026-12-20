package com.dremarc.zafiro.memory

sealed interface ReconcileDecision {
    data object Add : ReconcileDecision
    data class Noop(val existingId: String) : ReconcileDecision
    data class Update(val existingId: String, val newText: String) : ReconcileDecision
    data class Supersede(val existingId: String) : ReconcileDecision
}

object MemoryReconciler {
    private const val SIMILAR = 0.5
    private const val NEAR_DUPLICATE = 0.9

    fun reconcile(
        newText: String,
        kind: MemoryKind,
        source: MemorySource,
        existing: List<MemoryItem>,
    ): ReconcileDecision {
        val incoming = TextNormalizer.tokenSet(newText)
        if (incoming.isEmpty()) return ReconcileDecision.Add
        val candidates = existing
            .filter { it.status == MemoryStatus.ACTIVE && it.kind == kind && MemoryPolicy.canModify(source, it) }
            .map { it to similarity(incoming, TextNormalizer.tokenSet(it.text)) }
            .filter { it.second >= SIMILAR }
            .sortedWith(compareByDescending<Pair<MemoryItem, Double>> { it.second }.thenBy { it.first.id })
        val best = candidates.firstOrNull() ?: return ReconcileDecision.Add
        val (item, score) = best
        val current = TextNormalizer.tokenSet(item.text)
        return when {
            score >= NEAR_DUPLICATE || current.containsAll(incoming) -> ReconcileDecision.Noop(item.id)
            item.pinned -> ReconcileDecision.Add
            incoming.containsAll(current) -> ReconcileDecision.Update(item.id, newText.trim())
            else -> ReconcileDecision.Supersede(item.id)
        }
    }

    fun similarity(a: Set<String>, b: Set<String>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val common = a.count { it in b }.toDouble()
        return common / (a.size + b.size - common)
    }
}
