package com.dremarc.zafiro.memory

object PrivacyFilter {
    const val MASK = "[secreto]"

    private val privateBlock = Regex("(?is)<private>.*?</private>")
    private val labelled = Regex("(?i)\\b(contrase(?:ñ|n)a|password|passwd|clave|pin|cvv|token|secret|api[_ -]?key)\\b(\\s*(?:es|is|:|=)\\s*)(\\S+)")
    private val prefixed = Regex("\\b(?:sk-[A-Za-z0-9_\\-]{16,}|AIza[0-9A-Za-z_\\-]{30,}|gh[pousr]_[A-Za-z0-9]{20,}|xox[abprs]-[A-Za-z0-9\\-]{10,}|AKIA[0-9A-Z]{16})")
    private val telegram = Regex("\\b\\d{8,10}:[A-Za-z0-9_\\-]{30,}")
    private val bearer = Regex("(?i)\\bbearer\\s+[A-Za-z0-9._\\-]{16,}")
    private val hex = Regex("\\b[0-9a-fA-F]{32,}\\b")
    private val longToken = Regex("[A-Za-z0-9+/_\\-]{40,}={0,2}")
    private val card = Regex("(?<![\\d-])(?:\\d[ -]?){12,18}\\d(?![\\d-])")

    fun redact(text: String): String {
        var result = privateBlock.replace(text, MASK)
        result = labelled.replace(result) { "${it.groupValues[1]}${it.groupValues[2]}$MASK" }
        result = telegram.replace(result, MASK)
        result = prefixed.replace(result, MASK)
        result = bearer.replace(result, MASK)
        result = hex.replace(result, MASK)
        result = longToken.replace(result) { if (looksLikeSecret(it.value)) MASK else it.value }
        result = card.replace(result) { if (luhn(it.value)) MASK else it.value }
        return result
    }

    fun containsSecret(text: String): Boolean = redact(text) != text

    private fun looksLikeSecret(token: String): Boolean =
        token.any { it.isDigit() } && token.any { it.isUpperCase() } && token.any { it.isLowerCase() }

    private fun luhn(raw: String): Boolean {
        val digits = raw.filter { it.isDigit() }.map { it - '0' }
        if (digits.size !in 13..19) return false
        var sum = 0
        digits.reversed().forEachIndexed { index, digit ->
            var value = digit
            if (index % 2 == 1) {
                value *= 2
                if (value > 9) value -= 9
            }
            sum += value
        }
        return sum % 10 == 0
    }
}
