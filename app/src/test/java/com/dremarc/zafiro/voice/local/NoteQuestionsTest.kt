package com.dremarc.zafiro.voice.local

import com.dremarc.zafiro.vault.NoteInfo
import com.dremarc.zafiro.voice.CommandParser
import com.dremarc.zafiro.voice.VoiceCommand
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteQuestionsTest {
    private fun p(t: String) = NoteQuestions.parse(t)

    @Test fun list() {
        listOf("lista mis notas", "¿Qué notas tengo?", "mis últimas notas", "Zafiro, muéstrame mis notas recientes", "dime mis últimas notas por favor")
            .forEach { assertEquals(it, NoteQuestion.ListRecent, p(it)) }
    }

    @Test fun open() {
        assertEquals(NoteQuestion.Open("Reunión"), p("abre la nota de Reunión"))
        assertEquals(NoteQuestion.Open("Ideas"), p("abre mi nota Ideas"))
        assertEquals(NoteQuestion.Open("compras"), p("lee la nota compras"))
        assertEquals(NoteQuestion.Open("Tesis"), p("Oye, abre la nota Tesis por favor"))
    }

    @Test fun search() {
        assertEquals(NoteQuestion.Search("presupuesto"), p("busca en mis notas presupuesto"))
        assertEquals(NoteQuestion.Search("presupuesto"), p("busca presupuesto en mis notas"))
    }

    @Test fun related() {
        assertEquals(NoteQuestion.Related("Proyecto X"), p("qué notas se relacionan con Proyecto X"))
    }

    @Test fun create() {
        assertEquals(NoteQuestion.Create("Compras", "Leche y pan"), p("crea una nota Compras que diga Leche y pan"))
        assertEquals(NoteQuestion.Create("Ideas", "Hacer una app"), p("anota en una nota Ideas: Hacer una app"))
        assertEquals(NoteQuestion.Create("Viaje", "Llevar pasaporte"), p("crea una nota llamada Viaje que diga Llevar pasaporte"))
    }

    @Test fun append() {
        assertEquals(NoteQuestion.Append("Compras", "Huevos"), p("agrega a la nota Compras: Huevos"))
        assertEquals(NoteQuestion.Append("Compras", "Huevos"), p("agrega a la nota Compras que diga Huevos"))
    }

    @Test fun throughLocalQuestions() {
        assertEquals(LocalQuestion.Notes(NoteQuestion.ListRecent), LocalQuestions.parse("lista mis notas"))
        assertTrue(CommandParser.parse("lista mis notas") is VoiceCommand.LocalAsk)
    }

    @Test fun falsePositives() {
        listOf(
            "abre Notas", "abre notas", "abre la app de notas", "recuérdame comprar leche", "recuerda que mi clave es azul",
            "crea una nota", "crea una nota Compras", "agrega leche a la lista", "busca recetas en internet",
            "abre la nota", "qué hora es", "toma nota de esto", "resume la nota Ideas",
            "cuántas notas musicales hay", "busca en mis notas",
        ).forEach { assertNull(it, p(it)) }
    }

    @Test fun existingCommandsUntouched() {
        assertTrue(CommandParser.parse("abre notas") is VoiceCommand.OpenApp)
        assertTrue(CommandParser.parse("recuérdame comprar leche") is VoiceCommand.AddReminder)
        assertTrue(CommandParser.parse("abre la nota Ideas") is VoiceCommand.LocalAsk)
    }

    @Test fun writeInNoteIsAppend() {
        assertEquals(NoteQuestion.Append("Ideas", "hola"), p("escribe en la nota Ideas: hola"))
    }

    @Test fun bodyKeepsCase() {
        assertEquals(NoteQuestion.Create("Pepe", "Llamar a María"), p("crea una nota Pepe que diga Llamar a María"))
    }
}

class NoteAnswersTest {
    private fun n(title: String, path: String = "Zafiro-Memoria/$title.md") = NoteInfo(path, title, "", 0L)

    private class Fake(
        var found: List<NoteInfo> = emptyList(),
        var body: String? = "texto",
        var create: Boolean? = true,
        var append: Boolean? = true,
    ) : NoteTools {
        val calls = mutableListOf<String>()
        override suspend fun listNotes(limit: Int) = found
        override suspend fun findNotes(name: String, limit: Int) = found
        override suspend fun openNote(path: String, maxChars: Int): String? { calls += "open:$path"; return body }
        override suspend fun searchNotes(query: String, limit: Int) = found
        override suspend fun neighbours(path: String, limit: Int) = found
        override suspend fun createNote(title: String, body: String): Boolean? { calls += "create:$title"; return create }
        override suspend fun appendToNote(path: String, text: String): Boolean? { calls += "append:$path"; return append }
    }

    private fun ans(q: NoteQuestion, t: NoteTools?) = runBlocking { NoteAnswers.answer(q, t) }

    @Test fun listAndEmpty() {
        assertTrue(ans(NoteQuestion.ListRecent, Fake(listOf(n("A"), n("B")))).contains("A, B"))
        assertTrue(ans(NoteQuestion.ListRecent, Fake()).isNotBlank())
    }

    @Test fun openOne() {
        val f = Fake(listOf(n("Ideas")), body = "hola mundo")
        val r = ans(NoteQuestion.Open("ideas"), f)
        assertTrue(r.contains("hola mundo")); assertEquals(listOf("open:Zafiro-Memoria/Ideas.md"), f.calls)
    }

    @Test fun openLongIsClipped() {
        val r = ans(NoteQuestion.Open("x"), Fake(listOf(n("X")), body = "a".repeat(2000)))
        assertTrue(r.length < 650)
    }

    @Test fun openSeveralAsksWhich() {
        val f = Fake(listOf(n("Ideas 1"), n("Ideas 2")))
        val r = ans(NoteQuestion.Open("ideas"), f)
        assertTrue(r.contains("Ideas 1") && r.contains("Ideas 2")); assertTrue(f.calls.isEmpty())
    }

    @Test fun openExactAmongSeveral() {
        val f = Fake(listOf(n("Ideas"), n("Ideas viejas")))
        ans(NoteQuestion.Open("ideas"), f)
        assertEquals(1, f.calls.size)
    }

    @Test fun openNone() {
        assertTrue(ans(NoteQuestion.Open("zzz"), Fake()).contains("zzz"))
    }

    @Test fun createResults() {
        assertTrue(ans(NoteQuestion.Create("T", "b"), Fake(create = true)).contains("Listo"))
        assertTrue(ans(NoteQuestion.Create("T", "b"), Fake(create = false)).contains("No pude"))
        assertTrue(ans(NoteQuestion.Create("T", "b"), Fake(create = null)).contains("No pude"))
    }

    @Test fun appendResolvesFirst() {
        val f = Fake(listOf(n("Compras")))
        assertTrue(ans(NoteQuestion.Append("compras", "huevos"), f).contains("Listo"))
        assertEquals(listOf("append:Zafiro-Memoria/Compras.md"), f.calls)
        assertTrue(ans(NoteQuestion.Append("x", "y"), Fake(listOf(n("X")), append = false)).contains("No pude"))
    }

    @Test fun noToolsOrFailure() {
        assertTrue(ans(NoteQuestion.ListRecent, null).isNotBlank())
        val boom = object : NoteTools by Fake() {
            override suspend fun listNotes(limit: Int): List<NoteInfo> = error("x")
        }
        assertTrue(ans(NoteQuestion.ListRecent, boom).isNotBlank())
    }
}
