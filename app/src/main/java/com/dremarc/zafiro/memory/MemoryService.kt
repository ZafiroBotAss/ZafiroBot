package com.dremarc.zafiro.memory

import java.util.UUID

sealed interface RememberOutcome {
    data class Added(val item: MemoryItem) : RememberOutcome
    data class Updated(val item: MemoryItem) : RememberOutcome
    data class Superseded(val item: MemoryItem, val old: MemoryItem) : RememberOutcome
    data class Duplicate(val existing: MemoryItem) : RememberOutcome
    data object Rejected : RememberOutcome
}

sealed interface ForgetOutcome {
    data class Forgot(val item: MemoryItem) : ForgetOutcome
    data class Ambiguous(val candidates: List<MemoryItem>) : ForgetOutcome
    /** Fijado: solo se borra si se pide con su texto completo. */
    data class Pinned(val item: MemoryItem) : ForgetOutcome
    data object NotFound : ForgetOutcome
}

class MemoryService(
    private val repository: MemoryRepository,
    private val settings: MemorySettingsStore,
    private val scorer: MemoryScorer = MemoryScorer(),
    private val builder: MemoryPromptBuilder = MemoryPromptBuilder(),
    private val clock: () -> Long = System::currentTimeMillis,
    private val newId: () -> String = { UUID.randomUUID().toString() },
) {
    fun enabled(): Boolean = settings.load().enabled

    suspend fun remember(
        text: String,
        source: MemorySource,
        kind: MemoryKind = MemoryKind.SEMANTIC,
        tags: List<String> = emptyList(),
        importance: Int = 50,
        ref: String = "",
    ): RememberOutcome {
        val clean = PrivacyFilter.redact(text).replace(Regex("\\s+"), " ").trim()
        if (clean.isEmpty() || clean.replace(PrivacyFilter.MASK, "").isBlank()) return RememberOutcome.Rejected
        val status = MemoryPolicy.initialStatus(source, clean)
        val now = clock()
        val fresh = MemoryItem(
            id = newId(),
            kind = kind,
            text = clean,
            tags = tags.map { TextNormalizer.normalize(it).replace(' ', '-') }.filter { it.isNotEmpty() }.distinct(),
            source = source,
            importance = importance.coerceIn(0, 100),
            createdAt = now,
            status = status,
            ref = ref,
        )
        if (status != MemoryStatus.ACTIVE) {
            repository.upsert(fresh)
            return RememberOutcome.Added(fresh)
        }
        val similar = repository.search(clean, setOf(MemoryStatus.ACTIVE), SIMILAR_LIMIT)
        return when (val decision = MemoryReconciler.reconcile(clean, kind, source, similar)) {
            ReconcileDecision.Add -> {
                repository.upsert(fresh)
                RememberOutcome.Added(fresh)
            }
            is ReconcileDecision.Noop -> {
                val existing = checkNotNull(repository.get(decision.existingId))
                val touched = existing.copy(lastUsedAt = now, useCount = existing.useCount + 1)
                repository.upsert(touched)
                RememberOutcome.Duplicate(touched)
            }
            is ReconcileDecision.Update -> {
                val existing = checkNotNull(repository.get(decision.existingId))
                val updated = existing.copy(
                    text = decision.newText.let(PrivacyFilter::redact),
                    tags = (existing.tags + fresh.tags).distinct(),
                    importance = maxOf(existing.importance, fresh.importance),
                    lastUsedAt = now,
                )
                repository.upsert(updated)
                RememberOutcome.Updated(updated)
            }
            is ReconcileDecision.Supersede -> {
                val existing = checkNotNull(repository.get(decision.existingId))
                repository.upsert(existing.copy(status = MemoryStatus.SUPERSEDED, supersededBy = fresh.id))
                repository.upsert(fresh)
                RememberOutcome.Superseded(fresh, existing)
            }
        }
    }

    suspend fun captureExplicit(userText: String): RememberOutcome? {
        if (!enabled()) return null
        val request = RememberParser.parse(userText) ?: return null
        return remember(request.fact, MemorySource.USER, request.kind, importance = EXPLICIT_IMPORTANCE)
    }

    suspend fun captureAboutMe(userText: String): RememberOutcome? {
        if (!enabled()) return null
        val request = AboutMeParser.parse(userText) ?: return null
        return remember(request.fact, MemorySource.USER, request.kind)
    }

    suspend fun relevant(query: String, limit: Int = RELEVANT_LIMIT): List<MemoryItem> {
        if (FtsQuery.build(query) == null) return emptyList()
        val candidates = repository.search(query, setOf(MemoryStatus.ACTIVE), CANDIDATE_LIMIT)
        if (candidates.isEmpty()) return emptyList()
        val queryTokens = TextNormalizer.tokens(query)
        val docs = candidates.map { TextNormalizer.tokens(it.text + " " + it.tags.joinToString(" ")) }
        val relevance = Bm25.normalized(queryTokens, docs)
        val ranked = scorer.rank(candidates.zip(relevance), clock(), limit)
        return ranked
    }

    suspend fun promptBlock(query: String): String {
        if (!enabled()) return ""
        val chosen = relevant(query)
        if (chosen.isEmpty()) return ""
        val block = builder.build(chosen)
        if (block.isNotEmpty()) {
            val now = clock()
            // Se relee: uno borrado mientras tanto no debe volver a guardarse.
            chosen.forEach { item ->
                repository.get(item.id)?.let { repository.upsert(it.copy(lastUsedAt = now, useCount = it.useCount + 1)) }
            }
        }
        return block
    }

    suspend fun list(): List<MemoryItem> =
        repository.all().sortedWith(compareByDescending<MemoryItem> { it.pinned }.thenByDescending { it.createdAt })

    suspend fun search(query: String): List<MemoryItem> =
        if (query.isBlank()) list() else repository.search(query, MemoryStatus.entries.toSet(), SEARCH_LIMIT)

    suspend fun setPinned(id: String, pinned: Boolean) {
        repository.get(id)?.let { repository.upsert(it.copy(pinned = pinned)) }
    }

    suspend fun approve(id: String) {
        repository.get(id)?.takeIf { it.status == MemoryStatus.QUARANTINED }
            ?.let { repository.upsert(it.copy(status = MemoryStatus.ACTIVE)) }
    }

    suspend fun delete(id: String) = repository.delete(id)

    /** Borra todos los recuerdos guardados en el teléfono. Devuelve cuántos borró. */
    suspend fun deleteAll(): Int {
        val items = repository.all()
        items.forEach { repository.delete(it.id) }
        return items.size
    }

    /**
     * Olvida el recuerdo que coincide con [query]. Solo borra con una coincidencia segura y única;
     * si hay varios parecidos no toca nada, para no borrar el que no era.
     */
    suspend fun forget(query: String): ForgetOutcome {
        val wanted = TextNormalizer.tokenSet(query)
        if (wanted.isEmpty()) return ForgetOutcome.NotFound
        val found = repository.search(query, FORGETTABLE, CANDIDATE_LIMIT)
            .filter { confident(query, wanted, it.text) }
        if (found.isEmpty()) return ForgetOutcome.NotFound
        val text = TextNormalizer.normalize(query)
        val exact = found.filter { TextNormalizer.normalize(it.text) == text || TextNormalizer.tokenSet(it.text) == wanted }
        val match = (if (exact.isEmpty()) found else exact).singleOrNull()
            ?: return ForgetOutcome.Ambiguous(found.take(AMBIGUOUS_SHOWN))
        if (match.pinned && match !in exact) return ForgetOutcome.Pinned(match)
        repository.delete(match.id)
        return ForgetOutcome.Forgot(match)
    }

    /**
     * Con pocas palabras deben estar todas; con cuatro o más, tres de cada cuatro. Además no vale
     * confundir «me gusta» con «no me gusta».
     */
    private fun confident(query: String, wanted: Set<String>, memory: String): Boolean {
        val negated = negates(query)
        if (negated != negates(memory) && (negated || wanted.size >= 2)) return false
        val have = TextNormalizer.tokenSet(memory)
        val common = wanted.count { it in have }
        return if (wanted.size <= 3) common == wanted.size else common * 4 >= wanted.size * 3
    }

    private fun negates(text: String): Boolean = TextNormalizer.normalize(text).split(' ').any { it in NEGATIONS }

    suspend fun archiveStale(config: DecayConfig = DecayConfig()): Int {
        val stale = MemoryDecay.toArchive(repository.all(), clock(), config)
        stale.forEach { repository.upsert(it) }
        return stale.size
    }

    private companion object {
        const val SIMILAR_LIMIT = 20
        const val CANDIDATE_LIMIT = 60
        const val RELEVANT_LIMIT = 8
        const val SEARCH_LIMIT = 200
        const val EXPLICIT_IMPORTANCE = 70
        const val AMBIGUOUS_SHOWN = 3
        // «t» es lo que queda de «don't».
        val NEGATIONS = setOf("no", "nunca", "jamas", "tampoco", "ni", "not", "never", "nao", "t")
        val FORGETTABLE = setOf(MemoryStatus.ACTIVE, MemoryStatus.QUARANTINED)
    }
}
