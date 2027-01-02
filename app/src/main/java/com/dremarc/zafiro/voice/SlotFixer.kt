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
    /** Lista de apps: puede tardar (PackageManager), por eso suspende y el llamador la calcula fuera del hilo principal. */
    private val appList: suspend () -> List<Pair<String, String>>,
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
        val names = artists()
        val whole = choose(slot, names, byFirstName = false) { command.copy(query = it) }
        if (whole is SlotOutcome.Ask || (whole is SlotOutcome.Ready && whole.command != command)) return whole
        // «Luciérnagas de 1000J»: solo el artista (lo que va tras «de») se corrige por sonido; el título no se toca.
        val split = MusicQuery.split(slot, names)
        val artist = split.artist ?: return whole
        val head = split.artistPrefix
        pair(artist)?.let { return SlotOutcome.Ready(command.copy(query = head + it)) }
        return choose(artist, names, byFirstName = false) { command.copy(query = head + it) }
    }

    private suspend fun person(slot: String, rebuild: (String) -> VoiceCommand): SlotOutcome {
        roles(slot)?.let { return SlotOutcome.Ready(rebuild(it)) }
        pair(slot)?.let { return SlotOutcome.Ready(rebuild(it)) }
        return choose(slot, contactNames(), byFirstName = true, rebuild = rebuild)
    }

    private suspend fun app(command: VoiceCommand.OpenApp): SlotOutcome {
        val apps = appList()
        if (apps.isEmpty()) return SlotOutcome.Ready(command)
        return when (val match = AppMatcher.resolve(command.name, apps)) {
            is AppMatch.Found -> SlotOutcome.Ready(command)
            // Varias apps posibles («club»: Claude o Club Penguin): se pregunta, nunca se elige una.
            is AppMatch.Ambiguous -> {
                val options = match.options.map { it.first }.distinct().take(MAX_SPOKEN)
                SlotOutcome.Ask(tr("¿Quisiste decir {0}?", options.joinToString(" o ")), options) { command.copy(name = it) }
            }
            // App conocida que no está instalada: se deja tal cual y la respuesta dice que no la tiene.
            AppMatch.None -> if (AppAliases.likely(command.name) != null) {
                SlotOutcome.Ready(command)
            } else {
                choose(command.name, apps.map { it.first }, byFirstName = false) { command.copy(name = it) }
            }
        }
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
        .replace(MARKS, "").trim().replace(WS, " ")

    private companion object {
        val MARKS = Regex("\\p{Mn}+")
        val WS = Regex("\\s+")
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
