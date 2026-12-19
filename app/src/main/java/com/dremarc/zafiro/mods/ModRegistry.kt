package com.dremarc.zafiro.mods

import com.dremarc.zafiro.voice.AiActionParser
import com.dremarc.zafiro.voice.VoiceCommand
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.text.Normalizer
import java.util.regex.Matcher
import java.util.regex.Pattern

interface VoiceMods {
    fun match(heard: String): VoiceCommand.ModMacro?
    fun plannerTools(): String
    fun resolveTool(action: String, args: JsonObject): VoiceCommand?

    object None : VoiceMods {
        override fun match(heard: String): VoiceCommand.ModMacro? = null
        override fun plannerTools(): String = ""
        override fun resolveTool(action: String, args: JsonObject): VoiceCommand? = null
    }
}

data class InstalledMod(
    val manifest: ModManifest,
    val trust: TrustLevel,
    val enabled: Boolean,
    val granted: Set<String>,
    val settings: Map<String, String> = emptyMap(),
) {
    val id: String get() = manifest.id
    fun has(permission: String): Boolean = permission in granted
}

data class ModsSnapshot(
    val globalEnabled: Boolean = true,
    val mods: List<InstalledMod> = emptyList(),
) {
    val active: List<InstalledMod> get() = if (globalEnabled) mods.filter { it.enabled }.sortedBy { it.id } else emptyList()
}

class ModRegistry(private val snapshot: () -> ModsSnapshot) : VoiceMods {

    private class CompiledCommand(val modId: String, val patterns: List<Pattern>, val steps: List<ModStep>)

    private class Compiled(val source: ModsSnapshot, val commands: List<CompiledCommand>, val tools: Map<String, PlannerTool>, val prompt: String)

    @Volatile private var cache: Compiled? = null

    private fun compiled(): Compiled {
        val current = snapshot()
        cache?.takeIf { it.source === current }?.let { return it }
        val active = current.active
        val commands = active.filter { it.has(ModPermissions.VOICE_COMMANDS) }.flatMap { mod ->
            mod.manifest.commands.mapNotNull { command ->
                val patterns = command.patterns.mapNotNull(::compile)
                if (patterns.size != command.patterns.size) null else CompiledCommand(mod.id, patterns, command.steps)
            }
        }
        val plannerMods = active.filter { it.has(ModPermissions.AI_PLANNER) }
        val tools = plannerMods.flatMap { mod -> mod.manifest.plannerTools.filter { it.steps.isNotEmpty() }.map { "${mod.id}.${it.name}" to it } }.toMap()
        val prompt = buildPrompt(plannerMods)
        return Compiled(current, commands, tools, prompt).also { cache = it }
    }

    override fun match(heard: String): VoiceCommand.ModMacro? {
        val text = normalize(heard) ?: return null
        val candidates = listOf(text, fold(text)).distinct()
        for (command in compiled().commands) {
            for (pattern in command.patterns) {
                for (candidate in candidates) {
                    val values = groupsOf(pattern, candidate) ?: continue
                    val steps = command.steps.mapNotNull { toCommand(it, values) }
                    if (steps.size == command.steps.size) return VoiceCommand.ModMacro(command.modId, steps)
                }
            }
        }
        return null
    }

    override fun plannerTools(): String = compiled().prompt

    override fun resolveTool(action: String, args: JsonObject): VoiceCommand? {
        val tool = compiled().tools[action] ?: return null
        val values = tool.args.keys.associateWith { key -> (args[key] as? JsonPrimitive)?.content.orEmpty() }
        val steps = tool.steps.map { toCommand(it, values) ?: return null }
        return VoiceCommand.ModMacro(action.substringBefore('.'), steps)
    }

    private fun buildPrompt(mods: List<InstalledMod>): String {
        val out = StringBuilder()
        for (mod in mods) {
            for (tool in mod.manifest.plannerTools) {
                val args = tool.args.entries.joinToString(", ", "{", "}") { (k, v) -> "\"$k\": ${oneLine(v, 60)}" }
                val line = "${mod.id}.${tool.name} $args  (${oneLine(tool.description, ModValidator.MAX_TEXT)})\n"
                if (out.length + line.length > AiActionParser.MAX_MOD_TOOLS_CHARS) return out.toString()
                out.append(line)
            }
        }
        return out.toString()
    }

    companion object {
        const val MAX_INPUT = 300
        const val MAX_VALUE = 120
        const val MATCH_BUDGET = 200_000

        fun compile(pattern: String): Pattern? {
            if (ModValidator.patternProblem(pattern) != null) return null
            return runCatching { Pattern.compile(pattern, Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE) }.getOrNull()
        }

        fun normalize(heard: String): String? {
            val text = heard.trim().trimEnd('.', '!', '?', '¡', '¿', ',', ' ').trimStart('¡', '¿', ' ')
            return text.takeIf { it.isNotEmpty() && it.length <= MAX_INPUT }
        }

        fun groupsOf(pattern: Pattern, text: String): Map<String, String>? {
            val matcher = pattern.matcher(BudgetedText(text, MATCH_BUDGET))
            val matched = try {
                matcher.matches()
            } catch (e: BudgetExceeded) {
                false
            }
            if (!matched) return null
            return ModValidator.groupNames(pattern.pattern()).associateWith { name -> sanitize(groupValue(matcher, name)) }
        }

        private fun groupValue(matcher: Matcher, name: String): String =
            runCatching { matcher.group(name) }.getOrNull()?.toString().orEmpty()

        fun sanitize(value: String): String =
            value.filterNot { it.isISOControl() || it == '{' || it == '}' }.trim().take(MAX_VALUE)

        fun interpolate(template: String, values: Map<String, String>): String =
            ModValidator.PLACEHOLDER.replace(template) { match -> values[match.groupValues[1]] ?: "" }

        fun toCommand(step: ModStep, values: Map<String, String>): VoiceCommand? {
            if (step.action !in AiActionParser.ACTIONS) return null
            val args = step.args.mapValues { (_, value) -> interpolateElement(value, values) }
            return AiActionParser.fromAction(step.action, JsonObject(args))
        }

        private fun interpolateElement(value: JsonElement, values: Map<String, String>): JsonElement {
            val primitive = value as? JsonPrimitive ?: return JsonPrimitive("")
            return if (primitive.isString) JsonPrimitive(interpolate(primitive.content, values)) else primitive
        }

        private fun oneLine(text: String, max: Int): String =
            text.replace(Regex("""\s+"""), " ").filterNot { it.isISOControl() }.trim().take(max)

        private fun fold(text: String): String = buildString(text.length) {
            for (c in text) append(Normalizer.normalize(c.toString(), Normalizer.Form.NFD)[0].lowercaseChar())
        }
    }

    private class BudgetExceeded : RuntimeException() {
        override fun fillInStackTrace(): Throwable = this
    }

    private class BudgetedText(private val text: CharSequence, private val budget: Int) : CharSequence {
        private var used = 0

        override val length: Int get() = text.length

        override fun get(index: Int): Char {
            if (++used > budget) throw BudgetExceeded()
            return text[index]
        }

        override fun subSequence(startIndex: Int, endIndex: Int): CharSequence = text.subSequence(startIndex, endIndex)

        override fun toString(): String = text.toString()
    }
}
