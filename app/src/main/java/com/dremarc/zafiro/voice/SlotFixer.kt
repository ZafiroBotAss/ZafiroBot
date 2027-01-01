package com.dremarc.zafiro.voice

import com.dremarc.zafiro.data.voice.Correction
import com.dremarc.zafiro.i18n.tr
import java.text.Normalizer

/** Lo que pasa con una orden después de corregir su nombre por sonido. */
internal sealed interface SlotOutcome {
    /** La orden (quizá con el nombre corregido) sigue su camino. */
    data class Ready(val command: VoiceCommand) : SlotOutcome

    /** Hay duda entre varios nombres: se pregunta y la respuesta elige uno. */
    data class Ask(val question: String, val options: List<String>, val rebuild: (String) -> VoiceCommand) : SlotOutcome
}

/**
 * Corrige por sonido SOLO el nombre que pidió la persona (artista, contacto, app), después de interpretar la orden.
 * Nunca toca cuerpos de mensajes, recordatorios ni búsquedas web. Lo exacto y las parejas escritas a mano ganan.
 * Los datos salen de funciones para poder probarlo sin Android.
 */
internal class SlotFixer(
    private val artists: () -> List<String>,
    private val pairs: () -> List<Correction>,
    private val roles: (String) -> String?,
    private val contactNames: suspend () -> List<String>,
    private val appList: () -> List<Pair<String, String>>,
) {
    suspend fun fix(command: VoiceCommand): SlotOutcome = when (command) {
        is VoiceCommand.PlayMusic -> music(command)
        is VoiceCommand.Call -> if (command.number != null || isNumber(command.target)) {
            SlotOutcome.Ready(command)
        } else {
            person(command.target) { command.copy(target = it) }
        }
        is VoiceCommand.SendMessage -> if (command.number != null || isNumber(command.contact)) {
            SlotOutcome.Ready(command)
        } else {
            person(command.contact) { command.copy(contact = it) }
        }
        is VoiceCommand.OpenApp -> app(command)
        else -> SlotOutcome.Ready(command)
    }

    private fun music(command: VoiceCommand.PlayMusic): SlotOutcome {
        val slot = command.query
        if (slot.isBlank()) return SlotOutcome.Ready(command)
        pair(slot)?.let { return SlotOutcome.Ready(command.copy(query = it)) }
        return choose(slot, artists(), byFirstName = false) { command.copy(query = it) }
    }

    private suspend fun person(slot: String, rebuild: (String) -> VoiceCommand): SlotOutcome {
        roles(slot)?.let { return SlotOutcome.Ready(rebuild(it)) }
        pair(slot)?.let { return SlotOutcome.Ready(rebuild(it)) }
        return choose(slot, contactNames(), byFirstName = true, rebuild = rebuild)
    }

    private fun app(command: VoiceCommand.OpenApp): SlotOutcome {
        val apps = appList()
        // Solo si la búsqueda normal de apps no encuentra nada.
        if (apps.isEmpty() || AppMatcher.resolve(command.name, apps) != AppMatch.None) return SlotOutcome.Ready(command)
        return choose(command.name, apps.map { it.first }, byFirstName = false) { command.copy(name = it) }
    }

    private fun choose(slot: String, names: List<String>, byFirstName: Boolean, rebuild: (String) -> VoiceCommand): SlotOutcome {
        if (names.isEmpty()) return SlotOutcome.Ready(rebuild(slot))
        val candidates = names.distinct().map { NameResolver.Candidate(it) }
        return when (val found = NameResolver.resolve(slot, candidates, byFirstName)) {
            is NameResolver.Resolution.Sure -> SlotOutcome.Ready(rebuild(found.name))
            is NameResolver.Resolution.Doubt -> {
                val options = found.names.take(MAX_SPOKEN)
                SlotOutcome.Ask(tr("¿Quisiste decir {0}?", options.joinToString(" o ")), options, rebuild)
            }
            NameResolver.Resolution.None -> SlotOutcome.Ready(rebuild(slot))
        }
    }

    private fun pair(slot: String): String? = pairs().firstOrNull { fold(it.heard) == fold(slot) }?.meant

    private fun isNumber(text: String) = text.any(Char::isDigit) && text.all { it.isDigit() || it in "+ -()" }

    private fun fold(text: String): String = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "").trim().replace(Regex("\\s+"), " ")

    private companion object {
        const val MAX_SPOKEN = 3
    }
}

/** Cómo se lee la respuesta a «¿Quisiste decir A o B?». */
internal object NameAnswer {
    sealed interface Result
    data class Picked(val name: String) : Result
    data object Again : Result
    data object NotAnAnswer : Result

    private val ordinals = listOf("primer" to 0, "segund" to 1, "tercer" to 2)

    fun pick(heard: String, options: List<String>): Result {
        if (options.isEmpty()) return NotAnAnswer
        val said = heard.lowercase()
        ordinals.firstOrNull { (word, index) -> said.contains(word) && index < options.size }?.let { return Picked(options[it.second]) }
        if (CommandParser.affirmation(heard) == true) return if (options.size == 1) Picked(options[0]) else Again
        val found = NameResolver.resolve(heard, options.map { NameResolver.Candidate(it) }, byFirstName = true)
        return if (found is NameResolver.Resolution.Sure) Picked(found.name) else NotAnAnswer
    }
}
