package com.dremarc.zafiro.agent

import java.security.MessageDigest
import java.text.Normalizer

enum class ApprovalTier { TRIVIAL, LOW, MEDIUM, HIGH }

enum class ActionRisk(val tier: ApprovalTier, val outward: Boolean) {
    READ(ApprovalTier.TRIVIAL, false),
    WRITE_INTERNAL(ApprovalTier.LOW, false),
    OUTWARD_MESSAGE(ApprovalTier.MEDIUM, true),
    DESTRUCTIVE(ApprovalTier.HIGH, true),
    MONEY_OR_CREDENTIALS(ApprovalTier.HIGH, true),
}

class AgentAction(
    name: String,
    args: Map<String, String> = emptyMap(),
    val risk: ActionRisk,
    summary: String = "",
    scope: String = "",
    val dedupeWindowMillis: Long? = null,
) {
    val name: String = name.trim().lowercase()
    val args: Map<String, String> = args.toMap()
    val summary: String = Redaction.redact(summary)
    val scope: String = scope.trim().lowercase()
    val fingerprint: String = Fingerprint.of(this.name, this.args)
    val permissionKey: String = if (this.scope.isEmpty()) this.name else "${this.name}:${this.scope}"
}

object Fingerprint {
    fun of(name: String, args: Map<String, String>): String {
        val canonical = StringBuilder()
        append(canonical, normalize(name).lowercase())
        args.entries
            .map { normalize(it.key).lowercase() to normalize(it.value) }
            .sortedWith(compareBy({ it.first }, { it.second }))
            .forEach { (key, value) ->
                append(canonical, key)
                append(canonical, value)
            }
        return sha256(canonical.toString())
    }

    fun sha256(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    private fun append(out: StringBuilder, part: String) {
        out.append(part.length).append(':').append(part).append(';')
    }

    private fun normalize(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFC).trim().replace(WHITESPACE, " ")

    private val WHITESPACE = Regex("\\s+")
}

object ActionClassifier {
    private val money = setOf(
        "pay", "payment", "transfer", "purchase", "buy", "order", "checkout", "invoice", "refund",
        "password", "credential", "credentials", "token", "secret", "key", "oauth", "login", "wallet",
    )
    private val destructive = setOf(
        "delete", "remove", "trash", "drop", "reset", "merge", "wipe", "format", "revoke", "rebase",
        "apply", "share", "uninstall", "kill", "clear", "purge", "overwrite", "force",
    )
    private val outward = setOf(
        "send", "post", "reply", "publish", "comment", "forward", "invite", "sms", "call", "dm",
        "tweet", "notify", "broadcast", "email", "whatsapp", "telegram",
    )
    private val write = setOf(
        "create", "update", "edit", "write", "add", "set", "save", "rename", "move", "label",
        "archive", "mark", "copy", "insert", "append", "put", "patch", "toggle", "enable", "disable",
    )
    private val read = setOf(
        "get", "list", "read", "search", "fetch", "view", "show", "find", "describe", "query",
        "check", "status", "count", "lookup", "open",
    )

    fun infer(name: String): ActionRisk {
        val words = name
            .replace(Regex("([a-z0-9])([A-Z])"), "$1 $2")
            .lowercase()
            .split(Regex("[^a-z0-9]+"))
            .filter { it.isNotEmpty() }
            .toSet()
        return when {
            words.any { it in money } -> ActionRisk.MONEY_OR_CREDENTIALS
            words.any { it in destructive } -> ActionRisk.DESTRUCTIVE
            words.any { it in outward } -> ActionRisk.OUTWARD_MESSAGE
            words.any { it in write } -> ActionRisk.WRITE_INTERNAL
            words.any { it in read } -> ActionRisk.READ
            else -> ActionRisk.DESTRUCTIVE
        }
    }
}

object Redaction {
    private val patterns = listOf(
        Regex("""(?i)\b(bearer|token|password|clave|secret|apikey|api_key)\b\s*[:=]?\s*\S+"""),
        Regex("""https?://\S+"""),
        Regex("""[\w.+-]+@[\w-]+(\.[\w-]+)+"""),
        Regex("""\b[A-Za-z0-9_:\-]{24,}\b"""),
        Regex("""\+?\d[\d\s\-()]{6,}\d"""),
    )

    fun redact(text: String, max: Int = 100): String {
        var result = text.replace(Regex("\\s+"), " ").trim()
        patterns.forEach { result = it.replace(result, "[oculto]") }
        return if (result.length > max) result.take(max - 1) + "…" else result
    }
}
