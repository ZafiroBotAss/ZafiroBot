package com.dremarc.zafiro.mods

import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.voice.AiActionParser
import kotlinx.serialization.json.JsonPrimitive
import java.util.regex.Pattern
import java.util.regex.PatternSyntaxException

object ModValidator {
    const val AGENT_RUN = "agent.run"
    const val MAX_COMMANDS = 50
    const val MAX_PATTERNS = 10
    const val MAX_STEPS = 10
    const val MAX_PATTERN_LENGTH = 200
    const val MAX_PLANNER_TOOLS = 20
    const val MAX_TEXT = 300
    const val MAX_ARG_TEXT = 500
    const val MAX_ARGS = 10
    const val MAX_SETTINGS = 20
    const val MAX_PERMISSIONS = 20
    const val MAX_I18N_LANGS = 10
    const val MAX_I18N_KEYS = 100
    const val MAX_UNBOUNDED_WILDCARDS = 3

    val ID = Regex("""^[a-z0-9-]{3,40}$""")
    val VERSION = Regex("""^\d{1,4}(?:\.\d{1,4}){0,3}$""")
    private val TOOL_NAME = Regex("""^[a-z0-9_]{2,40}$""")
    private val KEY = Regex("""^[a-zA-Z][a-zA-Z0-9_]{0,30}$""")
    private val LANG = Regex("""^[a-z]{2,3}(?:-[A-Za-z0-9]{2,8})?$""")
    private val GROUP_NAME = Regex("""\(\?<([a-zA-Z][a-zA-Z0-9]*)>""")
    val PLACEHOLDER = Regex("""\{([a-zA-Z][a-zA-Z0-9_]{0,30})\}""")
    private val BACKREFERENCE = Regex("""\\(?:[1-9]|k<)""")
    private val UNBOUNDED_WILDCARD = Regex("""\.[*+]""")

    val allowedActions: Set<String> get() = AiActionParser.ACTIONS

    fun validate(manifest: ModManifest, appVersion: String = ""): List<String> {
        val errors = mutableListOf<String>()
        if (manifest.schema != ModManifest.SCHEMA) errors += tr("Esquema de mod no compatible: {0}", manifest.schema)
        if (!ID.matches(manifest.id)) errors += tr("Identificador no válido: usa de 3 a 40 letras minúsculas, números o guiones.")
        if (!VERSION.matches(manifest.version)) errors += tr("Versión no válida: {0}", manifest.version.take(40))
        if (manifest.name.isBlank() || manifest.name.length > 60) errors += tr("El nombre debe tener entre 1 y 60 caracteres.")
        listOf(manifest.description, manifest.author, manifest.license, manifest.notice, manifest.derivedFrom)
            .firstOrNull { it.length > MAX_TEXT }?.let { errors += tr("Un texto del mod supera los {0} caracteres.", MAX_TEXT) }
        if (manifest.minZafiro.isNotEmpty()) {
            if (!VERSION.matches(manifest.minZafiro)) errors += tr("Versión mínima de Zafiro no válida: {0}", manifest.minZafiro.take(40))
            else if (appVersion.isNotEmpty() && compareVersions(appVersion, manifest.minZafiro) < 0) {
                errors += tr("Este mod necesita Zafiro {0} o posterior.", manifest.minZafiro)
            }
        }
        errors += permissionErrors(manifest)
        errors += commandErrors(manifest)
        errors += toolErrors(manifest)
        errors += otherErrors(manifest)
        return errors.distinct()
    }

    private fun permissionErrors(manifest: ModManifest): List<String> {
        val errors = mutableListOf<String>()
        if (manifest.permissions.size > MAX_PERMISSIONS) errors += tr("Demasiados permisos (máximo {0}).", MAX_PERMISSIONS)
        manifest.parsedPermissions.forEach { permission -> ModPermissions.problem(permission.name)?.let { errors += it } }
        val names = manifest.parsedPermissions.map { it.name }.toSet()
        if (manifest.commands.isNotEmpty() && ModPermissions.VOICE_COMMANDS !in names) {
            errors += tr("Las órdenes de voz necesitan el permiso {0}.", ModPermissions.VOICE_COMMANDS)
        }
        if (manifest.plannerTools.isNotEmpty() && ModPermissions.AI_PLANNER !in names) {
            errors += tr("Las herramientas para la IA necesitan el permiso {0}.", ModPermissions.AI_PLANNER)
        }
        return errors
    }

    private fun commandErrors(manifest: ModManifest): List<String> {
        val errors = mutableListOf<String>()
        if (manifest.commands.size > MAX_COMMANDS) errors += tr("Demasiadas órdenes (máximo {0}).", MAX_COMMANDS)
        manifest.commands.forEach { command ->
            if (command.patterns.isEmpty() || command.patterns.size > MAX_PATTERNS) {
                errors += tr("Cada orden necesita entre 1 y {0} patrones.", MAX_PATTERNS)
            }
            command.patterns.forEach { pattern -> patternProblem(pattern)?.let { errors += it } }
            val groups = command.patterns.map(::groupNames)
            val shared = groups.reduceOrNull { a, b -> a intersect b } ?: emptySet()
            errors += stepErrors(command.steps, shared)
        }
        return errors
    }

    private fun toolErrors(manifest: ModManifest): List<String> {
        val errors = mutableListOf<String>()
        if (manifest.plannerTools.size > MAX_PLANNER_TOOLS) errors += tr("Demasiadas herramientas para la IA (máximo {0}).", MAX_PLANNER_TOOLS)
        manifest.plannerTools.forEach { tool ->
            if (!TOOL_NAME.matches(tool.name)) errors += tr("Nombre de herramienta no válido: {0}", tool.name.take(40))
            if (tool.description.isBlank() || tool.description.length > MAX_TEXT) {
                errors += tr("La descripción de {0} debe tener entre 1 y {1} caracteres.", tool.name.take(40), MAX_TEXT)
            }
            if (tool.args.size > MAX_ARGS || tool.args.keys.any { !KEY.matches(it) } || tool.args.values.any { it.length > 60 }) {
                errors += tr("Argumentos no válidos en {0}.", tool.name.take(40))
            }
            if (tool.steps.isNotEmpty()) errors += stepErrors(tool.steps, tool.args.keys)
        }
        if (manifest.plannerTools.map { it.name }.toSet().size != manifest.plannerTools.size) {
            errors += tr("Hay herramientas con el mismo nombre.")
        }
        return errors
    }

    private fun otherErrors(manifest: ModManifest): List<String> {
        val errors = mutableListOf<String>()
        if (manifest.settings.size > MAX_SETTINGS || manifest.settings.any {
                !KEY.matches(it.key) || it.label.length > 80 || it.default.length > MAX_ARG_TEXT || it.type !in SETTING_TYPES
            }
        ) errors += tr("Ajustes del mod no válidos.")
        if (manifest.i18n.size > MAX_I18N_LANGS || manifest.i18n.any { (lang, table) ->
                !LANG.matches(lang) || table.size > MAX_I18N_KEYS || table.any { (k, v) -> k.length > MAX_TEXT || v.length > MAX_TEXT }
            }
        ) errors += tr("Traducciones del mod no válidas.")
        when (manifest.entry.type) {
            ModEntry.ENTRY_BUILTIN -> Unit
            ModEntry.ENTRY_MCP -> {
                val host = mcpHost(manifest.entry.url)
                val granted = manifest.parsedPermissions.mapNotNull { ModPermissions.host(it.name) }
                if (host == null || host !in granted) errors += tr("Un mod MCP necesita una dirección https y su permiso network: correspondiente.")
            }
            else -> errors += tr("Tipo de entrada desconocido: {0}", manifest.entry.type.take(20))
        }
        return errors
    }

    private fun stepErrors(steps: List<ModStep>, variables: Set<String>): List<String> {
        val errors = mutableListOf<String>()
        if (steps.isEmpty() || steps.size > MAX_STEPS) errors += tr("Cada orden necesita entre 1 y {0} pasos.", MAX_STEPS)
        steps.forEach { step ->
            when {
                step.action == AGENT_RUN -> errors += tr("La acción agent.run llegará en una versión futura de Zafiro.")
                step.action !in allowedActions -> errors += tr("Acción desconocida: {0}", step.action.take(40))
            }
            if (step.args.size > MAX_ARGS || step.args.keys.any { !KEY.matches(it) }) {
                errors += tr("Argumentos no válidos en {0}.", step.action.take(40))
            }
            step.args.values.forEach { value ->
                val primitive = value as? JsonPrimitive
                if (primitive == null) {
                    errors += tr("Los argumentos solo pueden ser textos, números o booleanos.")
                } else if (primitive.isString) {
                    if (primitive.content.length > MAX_ARG_TEXT) errors += tr("Un argumento supera los {0} caracteres.", MAX_ARG_TEXT)
                    PLACEHOLDER.findAll(primitive.content).map { it.groupValues[1] }.filterNot { it in variables }.forEach {
                        errors += tr("La variable {0} no existe en todos los patrones de la orden.", "{$it}")
                    }
                }
            }
        }
        return errors
    }

    fun patternProblem(pattern: String): String? {
        if (pattern.isBlank()) return tr("Hay un patrón vacío.")
        if (pattern.length > MAX_PATTERN_LENGTH) return tr("Un patrón supera los {0} caracteres.", MAX_PATTERN_LENGTH)
        if (BACKREFERENCE.containsMatchIn(pattern)) return tr("Los patrones no pueden usar referencias hacia atrás.")
        if (hasNestedQuantifier(pattern) || UNBOUNDED_WILDCARD.findAll(pattern).count() > MAX_UNBOUNDED_WILDCARDS) {
            return tr("Patrón peligroso (cuantificadores anidados): {0}", pattern.take(60))
        }
        return try {
            Pattern.compile(pattern)
            null
        } catch (e: PatternSyntaxException) {
            tr("Patrón no válido: {0}", pattern.take(60))
        }
    }

    fun groupNames(pattern: String): Set<String> = GROUP_NAME.findAll(pattern).map { it.groupValues[1] }.toSet()

    internal fun hasNestedQuantifier(pattern: String): Boolean {
        val stack = ArrayDeque<Boolean>()
        var inClass = false
        var i = 0
        fun markTop() {
            if (stack.isNotEmpty()) stack[stack.lastIndex] = true
        }
        while (i < pattern.length) {
            val c = pattern[i]
            if (c == '\\') {
                i += 2
                continue
            }
            if (inClass) {
                if (c == ']') inClass = false
                i++
                continue
            }
            when (c) {
                '[' -> inClass = true
                '(' -> stack.addLast(false)
                ')' -> {
                    val inner = stack.removeLastOrNull() ?: false
                    val next = pattern.getOrNull(i + 1)
                    val repeated = next == '*' || next == '+' || (next == '{' && isRepeatingBrace(pattern, i + 1))
                    if (inner && repeated) return true
                    if (inner || repeated || next == '?') markTop()
                }
                '*', '+' -> markTop()
                '{' -> if (isRepeatingBrace(pattern, i)) markTop()
                '?' -> if (i > 0 && pattern[i - 1] != '(' && pattern[i - 1] !in "*+?}") markTop()
            }
            i++
        }
        return false
    }

    private fun isRepeatingBrace(pattern: String, start: Int): Boolean {
        val match = BRACE.find(pattern, start)?.takeIf { it.range.first == start } ?: return false
        val low = match.groupValues[1].toIntOrNull() ?: return false
        val comma = match.groupValues[2].isNotEmpty()
        val high = match.groupValues[3].toIntOrNull()
        return if (!comma) low > 1 else high == null || high > 1
    }

    private val BRACE = Regex("""\{(\d+)(,?)(\d*)\}""")

    fun compareVersions(a: String, b: String): Int {
        val left = a.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val right = b.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(left.size, right.size)) {
            val diff = left.getOrElse(i) { 0 } - right.getOrElse(i) { 0 }
            if (diff != 0) return diff
        }
        return 0
    }

    private fun mcpHost(url: String): String? {
        if (!url.startsWith("https://")) return null
        val host = url.removePrefix("https://").substringBefore('/').substringBefore('?').substringBefore('#')
        if ('@' in host || ':' in host) return null
        return ModPermissions.host(ModPermissions.NETWORK_PREFIX + host.lowercase())
    }

    private val SETTING_TYPES = setOf("string", "boolean", "number")
}
