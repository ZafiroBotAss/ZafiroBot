package com.dremarc.zafiro.memory

import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.vault.NoteMemory
import com.dremarc.zafiro.vault.VaultSync
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

interface ChatMemory {
    suspend fun contextBlock(userText: String): String

    /** Guarda «recuerda que…» u olvida «olvida que…»; [onResult] recibe un aviso corto para el usuario. */
    fun captureExplicit(userText: String, onResult: (String) -> Unit = {})
    fun turnFinished(conversationId: String)
}

class DefaultChatMemory(
    private val memory: MemoryService,
    private val vault: VaultSync?,
    private val scope: CoroutineScope,
    private val notes: NoteMemory? = null,
) : ChatMemory {
    /** Guardado u olvido en curso: el prompt se arma después. */
    private var pending: Job? = null

    override suspend fun contextBlock(userText: String): String {
        pending?.join()
        return runCatching { memory.promptBlock(userText) }.getOrDefault("")
    }

    override fun captureExplicit(userText: String, onResult: (String) -> Unit) {
        val previous = pending
        pending = scope.launch {
            previous?.join()
            val feedback = runCatching { MemoryFeedback.handle(memory, userText) }.getOrNull()
            val note = runCatching { syncNote(userText) }.getOrElse { tr("No pude actualizar la nota en Zafiro-Memoria.") }
            (note ?: feedback)?.let(onResult)
        }
    }

    private suspend fun syncNote(userText: String): String? {
        val store = notes ?: return null
        ForgetParser.parse(userText)?.let { what -> return store.forget(what)?.let { tr("Olvidé: {0}", it) } }
        val request = RememberParser.parse(userText) ?: AboutMeParser.parse(userText) ?: return null
        return if (store.remember(request.fact) == false) tr("No pude actualizar la nota en Zafiro-Memoria.") else null
    }

    override fun turnFinished(conversationId: String) = vault?.turnFinished(conversationId) ?: Unit
}

/** Atiende «recuerda que…» y «olvida que…» y devuelve qué decirle al usuario (o null si no era eso). */
object MemoryFeedback {
    suspend fun handle(memory: MemoryService, userText: String): String? {
        ForgetParser.parse(userText)?.let { what ->
            return when (val outcome = memory.forget(what)) {
                is ForgetOutcome.Forgot -> tr("Olvidé: {0}", outcome.item.text)
                is ForgetOutcome.Pinned -> tr("Ese recuerdo está fijado. Dime su texto completo o bórralo en Ajustes → Asistente y «Zafiro» → Memoria.")
                is ForgetOutcome.Ambiguous -> tr("Hay varios recuerdos parecidos. Bórralo a mano en Ajustes → Asistente y «Zafiro» → Memoria.")
                ForgetOutcome.NotFound -> tr("No encontré ese recuerdo. Puedes revisarlos en Ajustes → Asistente y «Zafiro» → Memoria.")
            }
        }
        if (RememberParser.parse(userText) == null) {
            val learned = memory.captureAboutMe(userText) as? RememberOutcome.Added ?: return null
            return tr("Aprendí: {0}. Puedes borrarlo en Memoria.", learned.item.text)
        }
        if (!memory.enabled()) return tr("La memoria está apagada. Actívala en Ajustes → Asistente y «Zafiro» → Memoria.")
        return when (val outcome = memory.captureExplicit(userText)) {
            is RememberOutcome.Added -> tr("Lo recordaré: {0}", outcome.item.text)
            is RememberOutcome.Updated -> tr("Lo recordaré: {0}", outcome.item.text)
            is RememberOutcome.Superseded -> tr("Lo recordaré: {0}", outcome.item.text)
            is RememberOutcome.Duplicate -> tr("Ya lo tenía guardado: {0}", outcome.existing.text)
            RememberOutcome.Rejected -> tr("No lo guardé porque parece un dato privado.")
            null -> null
        }
    }
}
