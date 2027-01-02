package com.dremarc.zafiro.voice.local

import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.vault.NoteInfo

/**
 * Cumple las órdenes de notas. El texto de una nota es DATO: se muestra tal cual (ya censurado por
 * NoteMemory.openNote) y nunca se interpreta como orden. La respuesta es local (LocalAsk): no va a ninguna IA en la nube.
 */
object NoteAnswers {
    const val MAX_SHOWN = 600
    private const val LIST_LIMIT = 8
    private const val PICK_LIMIT = 5

    suspend fun answer(q: NoteQuestion, tools: NoteTools?): String {
        if (tools == null) return tr("Las notas no están activas. Actívalas en Ajustes.")
        return runCatching { run(q, tools) }.getOrElse { tr("No pude leer tus notas ahora.") }
    }

    private suspend fun run(q: NoteQuestion, t: NoteTools): String = when (q) {
        NoteQuestion.ListRecent -> {
            val notes = t.listNotes(LIST_LIMIT)
            if (notes.isEmpty()) tr("No tienes notas todavía.") else tr("Tus últimas notas: {0}.", names(notes))
        }
        is NoteQuestion.Search -> {
            val notes = t.searchNotes(q.query, PICK_LIMIT)
            if (notes.isEmpty()) tr("No encontré notas sobre {0}.", q.query) else tr("Encontré estas notas: {0}.", names(notes))
        }
        is NoteQuestion.Open -> when (val r = resolve(q.name, t)) {
            is Pick.One -> {
                val body = t.openNote(r.note.path, MAX_SHOWN)
                if (body.isNullOrBlank()) tr("No pude abrir la nota {0}.", r.note.title) else tr("{0}: {1}", r.note.title, clip(body))
            }
            is Pick.Many -> tr("Tengo varias notas con ese nombre: {0}. ¿Cuál quieres?", names(r.notes))
            Pick.None -> tr("No encontré la nota {0}.", q.name)
        }
        is NoteQuestion.Related -> when (val r = resolve(q.name, t)) {
            is Pick.One -> {
                val notes = t.neighbours(r.note.path, PICK_LIMIT)
                if (notes.isEmpty()) tr("La nota {0} no tiene notas relacionadas.", r.note.title)
                else tr("Relacionadas con {0}: {1}.", r.note.title, names(notes))
            }
            is Pick.Many -> tr("Tengo varias notas con ese nombre: {0}. ¿Cuál quieres?", names(r.notes))
            Pick.None -> tr("No encontré la nota {0}.", q.name)
        }
        is NoteQuestion.Create -> when (t.createNote(q.title, q.body)) {
            true -> tr("Listo, creé la nota {0}.", q.title)
            false -> tr("No pude crear la nota {0}.", q.title)
            null -> tr("No pude crear la nota: las notas no están activas o el texto no es seguro.")
        }
        is NoteQuestion.Append -> when (val r = resolve(q.name, t)) {
            is Pick.One -> when (t.appendToNote(r.note.path, q.text)) {
                true -> tr("Listo, agregué el texto a la nota {0}.", r.note.title)
                false -> tr("No pude agregar a la nota {0}.", r.note.title)
                null -> tr("No pude agregar a la nota: las notas no están activas o el texto no es seguro.")
            }
            is Pick.Many -> tr("Tengo varias notas con ese nombre: {0}. ¿Cuál quieres?", names(r.notes))
            Pick.None -> tr("No encontré la nota {0}.", q.name)
        }
    }

    private sealed interface Pick {
        data class One(val note: NoteInfo) : Pick
        data class Many(val notes: List<NoteInfo>) : Pick
        data object None : Pick
    }

    /** Una sola coincidencia (o una exacta) se usa; si hay varias se pregunta, no se adivina. */
    private suspend fun resolve(name: String, t: NoteTools): Pick {
        val found = t.findNotes(name, PICK_LIMIT)
        if (found.isEmpty()) return Pick.None
        if (found.size == 1) return Pick.One(found[0])
        val key = NoteQuestions.fold(name).trim()
        val exact = found.filter { NoteQuestions.fold(it.title).trim() == key }
        return if (exact.size == 1) Pick.One(exact[0]) else Pick.Many(found)
    }

    private fun names(notes: List<NoteInfo>) = notes.joinToString(", ") { it.title }
    private fun clip(s: String): String {
        val t = s.trim()
        return if (t.length <= MAX_SHOWN) t else t.take(MAX_SHOWN).trimEnd() + "…"
    }
}
