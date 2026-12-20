package com.dremarc.zafiro.memory

import com.dremarc.zafiro.vault.VaultSync
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

interface ChatMemory {
    suspend fun contextBlock(userText: String): String
    fun captureExplicit(userText: String)
    fun turnFinished(conversationId: String)
}

class DefaultChatMemory(
    private val memory: MemoryService,
    private val vault: VaultSync,
    private val scope: CoroutineScope,
) : ChatMemory {
    override suspend fun contextBlock(userText: String): String =
        runCatching { memory.promptBlock(userText) }.getOrDefault("")

    override fun captureExplicit(userText: String) {
        scope.launch { runCatching { memory.captureExplicit(userText) } }
    }

    override fun turnFinished(conversationId: String) = vault.turnFinished(conversationId)
}
