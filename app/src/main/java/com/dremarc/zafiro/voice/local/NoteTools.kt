package com.dremarc.zafiro.voice.local

import com.dremarc.zafiro.vault.NoteInfo
import com.dremarc.zafiro.vault.NoteMemory

/** Lo que las órdenes de notas necesitan de la bóveda; se puede sustituir en las pruebas. */
interface NoteTools {
    suspend fun listNotes(limit: Int): List<NoteInfo>
    suspend fun findNotes(name: String, limit: Int): List<NoteInfo>
    suspend fun openNote(path: String, maxChars: Int): String?
    suspend fun searchNotes(query: String, limit: Int): List<NoteInfo>
    suspend fun neighbours(path: String, limit: Int): List<NoteInfo>
    /** true escrita, false rechazada o fallida, null inactivo/secreto/inyección. */
    suspend fun createNote(title: String, body: String): Boolean?
    suspend fun appendToNote(path: String, text: String): Boolean?
}

class NoteMemoryTools(private val memory: NoteMemory) : NoteTools {
    override suspend fun listNotes(limit: Int) = memory.listNotes(limit)
    override suspend fun findNotes(name: String, limit: Int) = memory.findNotes(name, limit)
    override suspend fun openNote(path: String, maxChars: Int) = memory.openNote(path, maxChars)
    override suspend fun searchNotes(query: String, limit: Int) = memory.searchNotes(query, limit)
    override suspend fun neighbours(path: String, limit: Int) = memory.neighbours(path, limit)
    override suspend fun createNote(title: String, body: String) = memory.createNote(title, body)
    override suspend fun appendToNote(path: String, text: String) = memory.appendToNote(path, text)
}
