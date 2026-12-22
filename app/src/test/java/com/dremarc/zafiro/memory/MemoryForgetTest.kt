package com.dremarc.zafiro.memory

import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ForgetParserTest {
    @Test fun readsSpanishAndEnglish() {
        assertEquals("me gusta el té", ForgetParser.parse("olvida que me gusta el té"))
        assertEquals("mi dirección", ForgetParser.parse("Olvídate de mi dirección."))
        assertEquals("mi cumpleaños", ForgetParser.parse("Zafiro, olvida lo de mi cumpleaños"))
        assertEquals("I like tea", ForgetParser.parse("forget that I like tea"))
    }

    @Test fun doesNotCutWords() {
        assertEquals("dentista del lunes", ForgetParser.parse("olvida dentista del lunes"))
        assertEquals("querido diario", ForgetParser.parse("olvida querido diario"))
        assertEquals("mi perro", ForgetParser.parse("olvida de mi perro"))
    }

    @Test fun ignoresVagueOrOtherRequests() {
        assertNull(ForgetParser.parse("olvídalo"))
        assertNull(ForgetParser.parse("olvida eso"))
        assertNull(ForgetParser.parse("no olvides que mañana hay examen"))
        assertNull(ForgetParser.parse("recuerda que me gusta el té"))
    }
}

class MemoryForgetTest {
    private val repo = InMemoryMemoryRepository()
    private val settings = InMemoryMemorySettingsStore()
    private var counter = 0
    private val service = MemoryService(repo, settings, clock = { 1_000L }, newId = { "m${counter++}" })

    private fun item(id: String, text: String, status: MemoryStatus = MemoryStatus.ACTIVE) =
        MemoryItem(id, MemoryKind.SEMANTIC, text, source = MemorySource.USER, createdAt = 0, status = status)

    private fun <T> run(block: suspend () -> T): T = runBlocking { block() }

    @Test fun forgetsTheClearMatch() = run {
        repo.upsert(item("a", "Mi gato se llama Pelusa"))
        repo.upsert(item("b", "Trabajo de noche"))
        val out = service.forget("mi gato se llama Pelusa") as ForgetOutcome.Forgot
        assertEquals("a", out.item.id)
        assertEquals(listOf("b"), repo.all().map { it.id })
    }

    @Test fun doesNothingWhenSeveralLookAlike() = run {
        repo.upsert(item("a", "Mi gato se llama Pelusa"))
        repo.upsert(item("b", "Mi gato es negro"))
        assertTrue(service.forget("mi gato") is ForgetOutcome.Ambiguous)
        assertEquals(2, repo.all().size)
    }

    @Test fun notFoundLeavesEverything() = run {
        repo.upsert(item("a", "Mi gato se llama Pelusa"))
        assertEquals(ForgetOutcome.NotFound, service.forget("vivo en Cusco"))
        assertEquals(1, repo.all().size)
    }

    @Test fun aWeakMatchDeletesNothing() = run {
        repo.upsert(item("a", "Mi gato se llama Pelusa"))
        assertEquals(ForgetOutcome.NotFound, service.forget("mi perro se llama Pelusa"))
        assertEquals(1, repo.all().size)
    }

    @Test fun respectsNegation() = run {
        repo.upsert(item("a", "Me gusta el café"))
        assertEquals(ForgetOutcome.NotFound, service.forget("no me gusta el café"))
        repo.upsert(item("b", "No me gusta el brócoli"))
        assertEquals(ForgetOutcome.NotFound, service.forget("me gusta el brócoli"))
        assertEquals("b", (service.forget("no me gusta el brócoli") as ForgetOutcome.Forgot).item.id)
    }

    @Test fun pinnedNeedsTheFullText() = run {
        repo.upsert(item("a", "Soy alérgico a la penicilina").copy(pinned = true))
        assertTrue(service.forget("penicilina") is ForgetOutcome.Pinned)
        assertEquals(1, repo.all().size)
        assertTrue(service.forget("soy alérgico a la penicilina") is ForgetOutcome.Forgot)
    }

    @Test fun thePromptWaitsForTheDeletion() = run {
        repo.upsert(item("a", "Mi gato se llama Pelusa"))
        coroutineScope {
            val chat = DefaultChatMemory(service, null, this)
            chat.captureExplicit("olvida que mi gato se llama Pelusa")
            assertEquals("", chat.contextBlock("mi gato Pelusa"))
        }
        assertTrue(repo.all().isEmpty())
    }

    @Test fun skipsOldMemories() = run {
        repo.upsert(item("a", "Vivo en Lima", status = MemoryStatus.SUPERSEDED))
        assertEquals(ForgetOutcome.NotFound, service.forget("vivo en Lima"))
    }

    @Test fun deleteAllEmptiesTheList() = run {
        repo.upsert(item("a", "uno"))
        repo.upsert(item("b", "dos"))
        assertEquals(2, service.deleteAll())
        assertTrue(repo.all().isEmpty())
    }

    @Test fun feedbackForRememberAndForget() = run {
        assertEquals("Lo recordaré: mi gato se llama Pelusa", MemoryFeedback.handle(service, "Recuerda que mi gato se llama Pelusa"))
        assertEquals("Ya lo tenía guardado: mi gato se llama Pelusa", MemoryFeedback.handle(service, "recuerda que mi gato se llama Pelusa"))
        assertEquals("Olvidé: mi gato se llama Pelusa", MemoryFeedback.handle(service, "olvida que mi gato se llama Pelusa"))
        assertEquals("No encontré ese recuerdo. Puedes revisarlos en Ajustes → Asistente y «Zafiro» → Memoria.", MemoryFeedback.handle(service, "olvida que vivo en Cusco"))
        assertNull(MemoryFeedback.handle(service, "¿qué hora es?"))
    }

    @Test fun feedbackWhenMemoryIsOff() = run {
        settings.save(MemorySettings(enabled = false))
        assertEquals("La memoria está apagada. Actívala en Ajustes → Asistente y «Zafiro» → Memoria.", MemoryFeedback.handle(service, "recuerda que vivo en Lima"))
        assertTrue(repo.all().isEmpty())
    }
}
