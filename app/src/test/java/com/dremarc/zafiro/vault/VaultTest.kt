package com.dremarc.zafiro.vault

import com.dremarc.zafiro.agent.ActionGate
import com.dremarc.zafiro.agent.InMemoryAuditLog
import com.dremarc.zafiro.agent.InMemoryLedgerStore
import com.dremarc.zafiro.agent.OnceLedger
import com.dremarc.zafiro.memory.MemoryItem
import com.dremarc.zafiro.memory.MemoryKind
import com.dremarc.zafiro.memory.MemorySource
import com.dremarc.zafiro.memory.MemoryStatus
import com.dremarc.zafiro.reminders.Repeat
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

private val ZONE: ZoneId = ZoneId.of("UTC")

private fun at(text: String): Long = LocalDateTime.parse(text).atZone(ZONE).toInstant().toEpochMilli()

class VaultAccessTest {
    private fun rejects(path: String) {
        try {
            VaultPath.normalize(path)
            fail("accepted $path")
        } catch (_: VaultPathException) {
        }
    }

    @Test
    fun rejectsEscapingPaths() {
        listOf("../x.md", "Zafiro/../../x", "/etc/passwd", "a\\..\\b", "Zafiro/Historial/../../../x").forEach(::rejects)
    }

    @Test
    fun normalizesHarmlessPaths() {
        assertEquals("Zafiro/a.md", VaultPath.normalize("./Zafiro//a.md"))
        assertEquals("", VaultPath.normalize(""))
    }

    @Test
    fun inMemoryVaultCannotEscape() = runBlocking {
        val vault = InMemoryVault()
        try {
            vault.writeText("../evil.md", "x")
            fail()
        } catch (_: VaultPathException) {
        }
        assertEquals(emptyList<VaultEntry>(), vault.list(""))
    }

    @Test
    fun guardedVaultWritesOnlyInsideZafiro() = runBlocking {
        val inner = InMemoryVault()
        inner.writeText("Notas/mia.md", "original")
        val vault = GuardedVault(inner)
        for (bad in listOf("Notas/mia.md", "Zafiro", "ZafiroX/a.md", "Zafiro/../Notas/mia.md", "a.md")) {
            try {
                vault.writeText(bad, "pwned")
                fail("wrote $bad")
            } catch (_: VaultPathException) {
            }
            try {
                vault.delete(bad)
                fail("deleted $bad")
            } catch (_: VaultPathException) {
            }
        }
        assertEquals("original", vault.readText("Notas/mia.md"))
        vault.writeText("Zafiro/Historial/a.md", "ok")
        assertEquals("ok", vault.readText("Zafiro/Historial/a.md"))
        assertTrue(vault.delete("Zafiro/Historial/a.md"))
    }

    @Test
    fun listsDirectoriesAndFiles() = runBlocking {
        val vault = InMemoryVault()
        vault.writeText("Zafiro/Memoria/a.md", "1")
        vault.writeText("Zafiro/Pendientes.md", "2")
        val entries = vault.list("Zafiro").associateBy { it.name }
        assertTrue(entries.getValue("Memoria").isDirectory)
        assertFalse(entries.getValue("Pendientes.md").isDirectory)
        assertEquals(listOf("a.md"), vault.list("Zafiro/Memoria").map { it.name })
        assertNotNull(vault.modifiedAt("Zafiro/Pendientes.md"))
    }

    @Test
    fun writerGoesThroughGateAndAudit() = runBlocking {
        val audit = InMemoryAuditLog()
        val gate = ActionGate(OnceLedger(InMemoryLedgerStore()), audit)
        val vault = GuardedVault(InMemoryVault())
        val writer = VaultWriter(vault, gate)
        assertTrue(writer.write("Zafiro/x.md", "hola"))
        assertEquals("hola", vault.readText("Zafiro/x.md"))
        assertEquals(1, audit.entries().count { it.action == "vault.write" })
        assertFalse(writer.write("Notas/x.md", "no"))
    }

    @Test
    fun proposalWriterWritesOnlyUnderPropuestas() = runBlocking {
        val inner = InMemoryVault()
        val gate = ActionGate(OnceLedger(InMemoryLedgerStore()), InMemoryAuditLog())
        val proposals = ProposalWriter(VaultWriter(GuardedVault(inner), gate), clock = { 0L }, zone = { ZONE })
        val path = proposals.propose("Ideas ../x", "Notas/Ideas.md", "motivo", "texto")
        assertEquals("Zafiro/Propuestas/Ideas .. x.md", path)
        assertTrue(path!!.startsWith("Zafiro/Propuestas/"))
        assertTrue(inner.readText(path)!!.contains("[[Notas/Ideas]]"))
        assertNull(inner.readText("Notas/Ideas.md"))
    }
}

class ConversationNoteTest {
    private val turns = listOf(
        NoteTurn(true, "hola", at("2026-11-20T11:57:00")),
        NoteTurn(false, "Qué tal\n## no encabezado", at("2026-11-20T11:58:00")),
    )

    @Test
    fun rendersFrontmatterAndTurns() {
        val text = ConversationNote.render("fca76c12-04a3", "Abrir 'Obsidian'", turns, ZONE)
        assertTrue(text.startsWith("---\ntags: [zafiro, historial]\nfecha: 2026-11-20\nconversacion: fca76c12\ntitulo: 'Abrir ''Obsidian'''\n---\n# Abrir 'Obsidian'"))
        assertTrue(text.contains("## 11:57 · Tú\n\nhola\n"))
        assertTrue(text.contains("## 11:58 · Zafiro\n\nQué tal\n\\## no encabezado\n"))
    }

    @Test
    fun renderIsIdempotent() {
        assertEquals(ConversationNote.render("abc", "t", turns, ZONE), ConversationNote.render("abc", "t", turns, ZONE))
    }

    @Test
    fun fileNameIsSafeAndMatchesId() {
        val name = ConversationNote.fileName("fca76c12-04a3", "¿Qué/es: esto?", at("2026-11-20T11:57:00"), ZONE)
        assertEquals("2026-11-20 - ¿Qué es esto (fca76c12).md", name)
        assertTrue(ConversationNote.matchesId(name, "fca76c12-04a3"))
        assertFalse(ConversationNote.matchesId(name, "other"))
        assertEquals("Zafiro/Historial/$name", ConversationNote.path("fca76c12-04a3", "¿Qué/es: esto?", at("2026-11-20T11:57:00"), ZONE))
    }
}

class PendingNotesTest {
    @Test
    fun parsesAndRendersRoundTrip() {
        val line = "- [ ] Comprar pan 🔁 every day ⏰ 2026-12-21 09:30 <!--zid:abc-1-->"
        val parsed = PendingNotes.parseLine(line, ZONE) as PendingLine.Task
        assertEquals("abc-1", parsed.id)
        assertEquals("Comprar pan", parsed.fields.title)
        assertEquals(at("2026-12-21T09:30:00"), parsed.fields.dueAt)
        assertEquals(Repeat.DAILY, parsed.fields.repeat)
        assertFalse(parsed.fields.done)
        assertEquals(line, PendingNotes.render("", parsed.id, parsed.fields, ZONE))
    }

    @Test
    fun doneAndPlainLines() {
        val done = PendingNotes.parseLine("- [x] Pagar luz <!--zid:z-->", ZONE) as PendingLine.Task
        assertTrue(done.fields.done)
        assertNull(done.fields.dueAt)
        assertEquals("- [x] Pagar luz <!--zid:z-->", PendingNotes.render("", "z", done.fields, ZONE))
        assertTrue(PendingNotes.parseLine("Texto suelto", ZONE) is PendingLine.Other)
    }

    @Test
    fun ignoresTasksInsideCodeFences() {
        val lines = PendingNotes.parse("```\n- [ ] no soy tarea\n```\n- [ ] sí soy", ZONE)
        assertEquals(1, lines.count { it is PendingLine.Task })
    }

    @Test
    fun serializePreservesUnknownLinesExactly() {
        val text = "# Mis cosas\n\n> nota **libre** ~~x~~\n- [ ] a <!--zid:1-->\n- vieta normal\n  - [ ] anidada\n"
        assertEquals(text, PendingNotes.serialize(PendingNotes.parse(text, ZONE)))
    }
}

private class FakePending : PendingPort {
    val tasks = LinkedHashMap<String, TaskFields>()
    var next = 0
    override fun all() = tasks.map { AppTask(it.key, it.value) }
    override fun get(id: String) = tasks[id]?.let { AppTask(id, it) }
    override suspend fun create(fields: TaskFields): String? = "n${next++}".also { tasks[it] = fields }
    override fun edit(id: String, fields: TaskFields): Boolean {
        tasks[id] = fields
        return true
    }

    override fun delete(id: String) {
        tasks.remove(id)
    }
}

class PendingSyncTest {
    private val port = FakePending()
    private fun sync(text: String?, fileTime: Long = 100, appTime: Long = 50, snaps: Map<String, TaskFields> = emptyMap()) =
        runBlocking { PendingSync.sync(text, fileTime, appTime, port, snaps, ZONE) }

    private fun fields(title: String, due: String? = null, done: Boolean = false) =
        TaskFields(title, due?.let { at(it) }, Repeat.NONE, done)

    @Test
    fun writesAppTasksIntoNewFile() {
        port.tasks["a"] = fields("Llamar", "2026-12-21T09:00:00")
        val out = sync(null)
        assertTrue(out.text.startsWith(PendingNotes.HEADER))
        assertTrue(out.text.contains("- [ ] Llamar ⏰ 2026-12-21 09:00 <!--zid:a-->"))
        assertEquals(fields("Llamar", "2026-12-21T09:00:00"), out.snapshots["a"])
    }

    @Test
    fun adoptsLinesTheUserAdded() {
        val out = sync("# P\n- [ ] Comprar leche ⏰ 2026-12-22 18:00\n- [x] ya hecho sin id\n- [ ] \nTexto libre\n")
        assertEquals(1, out.created)
        assertEquals("Comprar leche", port.tasks.getValue("n0").title)
        assertEquals(at("2026-12-22T18:00:00"), port.tasks.getValue("n0").dueAt)
        assertTrue(out.text.contains("- [ ] Comprar leche ⏰ 2026-12-22 18:00 <!--zid:n0-->"))
        assertTrue(out.text.contains("- [x] ya hecho sin id\n"))
        assertTrue(out.text.contains("Texto libre"))
        assertEquals(1, port.tasks.size)
    }

    @Test
    fun userEditInFileWinsWhenAppUnchanged() {
        val original = fields("Llamar", "2026-12-21T09:00:00")
        port.tasks["a"] = original
        val out = sync("- [ ] Llamar a Ana ⏰ 2026-12-21 10:00 <!--zid:a-->\n", snaps = mapOf("a" to original))
        assertEquals("Llamar a Ana", port.tasks.getValue("a").title)
        assertEquals(at("2026-12-21T10:00:00"), port.tasks.getValue("a").dueAt)
        assertEquals(1, out.updatedInApp)
    }

    @Test
    fun checkingInFileCompletesTask() {
        val original = fields("Llamar")
        port.tasks["a"] = original
        sync("- [x] Llamar <!--zid:a-->\n", snaps = mapOf("a" to original))
        assertTrue(port.tasks.getValue("a").done)
    }

    @Test
    fun appChangeIsWrittenBackWhenFileUnchanged() {
        val original = fields("Llamar")
        port.tasks["a"] = fields("Llamar", "2026-12-25T08:00:00")
        val out = sync("- [ ] Llamar <!--zid:a-->\n", snaps = mapOf("a" to original))
        assertTrue(out.text.contains("- [ ] Llamar ⏰ 2026-12-25 08:00 <!--zid:a-->"))
        assertEquals(fields("Llamar"), fields("Llamar"))
    }

    @Test
    fun conflictIsLastWriteWins() {
        val original = fields("Llamar")
        port.tasks["a"] = fields("Llamar app")
        val fileWins = sync("- [ ] Llamar archivo <!--zid:a-->\n", fileTime = 200, appTime = 100, snaps = mapOf("a" to original))
        assertEquals("Llamar archivo", port.tasks.getValue("a").title)
        assertEquals(1, fileWins.updatedInApp)

        port.tasks["a"] = fields("Llamar app")
        val appWins = sync("- [ ] Llamar archivo <!--zid:a-->\n", fileTime = 100, appTime = 200, snaps = mapOf("a" to original))
        assertEquals("Llamar app", port.tasks.getValue("a").title)
        assertTrue(appWins.text.contains("Llamar app"))
    }

    @Test
    fun preservesUnknownLinesAndOrder() {
        val original = fields("A")
        port.tasks["a"] = original
        val text = "# Título\n\n> cita\n- [ ] A <!--zid:a-->\n```\n- [ ] código\n```\n- viñeta\n"
        val out = sync(text, snaps = mapOf("a" to original))
        assertEquals(text, out.text)
        assertFalse(out.changed)
    }

    @Test
    fun lineRemovedByUserDeletesUnchangedTask() {
        val original = fields("A")
        port.tasks["a"] = original
        val out = sync("# P\n", snaps = mapOf("a" to original))
        assertEquals(1, out.deletedInApp)
        assertTrue(port.tasks.isEmpty())
    }

    @Test
    fun lineRemovedButChangedInAppIsRestored() {
        port.tasks["a"] = fields("A cambiada")
        val out = sync("# P\n", snaps = mapOf("a" to fields("A")))
        assertTrue(port.tasks.containsKey("a"))
        assertTrue(out.text.contains("<!--zid:a-->"))
    }

    @Test
    fun missingFileNeverDeletesTasks() {
        val original = fields("A")
        port.tasks["a"] = original
        sync(null, snaps = mapOf("a" to original))
        assertTrue(port.tasks.containsKey("a"))
    }

    @Test
    fun secondPassIsStable() {
        port.tasks["a"] = fields("A", "2026-12-21T09:00:00")
        val first = sync(null)
        val second = sync(first.text, snaps = first.snapshots)
        assertEquals(first.text, second.text)
        assertFalse(second.changed)
    }
}

class MemoryExportTest {
    private fun mem(id: String, text: String, status: MemoryStatus = MemoryStatus.ACTIVE, source: MemorySource = MemorySource.USER, tags: List<String> = emptyList()) =
        MemoryItem(id, MemoryKind.SEMANTIC, text, tags, source, createdAt = 0, status = status)

    @Test
    fun exportsOnlyActiveNonObsidian() = runBlocking {
        val inner = InMemoryVault()
        val gate = ActionGate(OnceLedger(InMemoryLedgerStore()), InMemoryAuditLog())
        val vault = GuardedVault(inner)
        val items = listOf(
            mem("11111111", "Mi gato es Pelusa", tags = listOf("gato")),
            mem("22222222", "Pelusa duerme mucho", tags = listOf("gato")),
            mem("33333333", "cuarentena", status = MemoryStatus.QUARANTINED),
            mem("44444444", "de mis notas", source = MemorySource.OBSIDIAN),
        )
        MemoryExport.export(vault, VaultWriter(vault, gate), items, ZONE)
        val names = inner.list(VaultLayout.MEMORY).map { it.name }
        assertEquals(3, names.size)
        assertTrue(names.contains("Índice.md"))
        val note = inner.readText("${VaultLayout.MEMORY}/${MemoryExport.noteName(items[0])}.md")!!
        assertTrue(note.contains("[[${MemoryExport.noteName(items[1])}]]"))
        assertTrue(inner.readText("${VaultLayout.MEMORY}/Índice.md")!!.contains("[[${MemoryExport.noteName(items[0])}]]"))
        MemoryExport.export(vault, VaultWriter(vault, gate), items.drop(1), ZONE)
        assertEquals(2, inner.list(VaultLayout.MEMORY).size)
    }
}
