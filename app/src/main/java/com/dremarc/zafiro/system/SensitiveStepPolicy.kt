package com.dremarc.zafiro.system

import java.text.Normalizer

object TextNormalizer {
    private val MARKS = Regex("\\p{Mn}+")
    private val NON_WORD = Regex("[^\\p{L}\\p{N}]+")

    fun normalize(text: String?): String {
        if (text.isNullOrBlank()) return ""
        return Normalizer.normalize(text, Normalizer.Form.NFD).replace(MARKS, "").lowercase().trim()
    }

    fun tokens(text: String?): List<String> =
        normalize(text).split(NON_WORD).filter { it.isNotEmpty() }
}

enum class SensitiveReason { SENSITIVE_WORD, DIALER_APP, FINANCE_APP, UNKNOWN_TARGET_IN_SENSITIVE_APP, BLOCKED_APP }

data class SensitiveDecision(val requiresConfirmation: Boolean, val reason: SensitiveReason? = null, val matched: String? = null)

object SensitiveStepPolicy {

    private val WORDS = listOf(
        "enviar", "envia", "envie", "enviarlo", "enviala", "pagar", "paga", "pague", "pago", "comprar", "compra",
        "compre", "publicar", "publica", "publique", "eliminar", "elimina", "elimine", "borrar", "borra",
        "transferir", "transfiere", "transferencia", "suscribirse", "suscribir", "donar", "llamar", "reservar",
        "confirmar compra", "confirmar pago", "finalizar compra", "realizar pedido", "hacer pedido", "pedir ahora",
        "vaciar papelera", "desinstalar", "restablecer", "formatear",
        "send", "pay", "buy", "purchase", "checkout", "post", "publish", "delete", "remove", "erase", "transfer",
        "subscribe", "donate", "call", "order now", "place order", "confirm purchase", "confirm payment",
        "buy now", "pay now", "tweet", "uninstall", "reset", "factory reset", "share",
        "envie", "pagamento", "excluir", "apagar", "transferencia", "finalizar pedido", "assinar", "ligar",
        "compartilhar",
        "envoyer", "payer", "acheter", "publier", "supprimer", "effacer", "transferer", "virement", "commander",
        "valider la commande", "confirmer l achat", "s abonner", "appeler", "partager",
    )

    private val PHRASES: List<List<String>> = WORDS.map { TextNormalizer.tokens(it) }.filter { it.isNotEmpty() }.distinct()
        .sortedByDescending { it.size }

    private val DIALER_PACKAGES = setOf(
        "com.android.dialer",
        "com.google.android.dialer",
        "com.samsung.android.dialer",
        "com.android.phone",
        "com.android.server.telecom",
        "com.android.incallui",
        "com.samsung.android.incallui",
        "com.miui.voip",
    )

    private val SENSITIVE_APP_HINTS = listOf(
        "whatsapp", "telegram", "messenger", "messaging", "mms", "sms", "signal", "instagram", "facebook",
        "twitter", "tiktok", "musically", "snapchat", "linkedin", "discord", "slack", "outlook", "mail",
        "amazon", "mercadolibre", "aliexpress", "temu", "shein", "rappi", "ubereats", "pedidosya", "ebay",
        "android.vending", "threads", "reddit", "youtube",
    )

    fun isDialer(packageName: String?): Boolean {
        val pkg = packageName?.lowercase() ?: return false
        return pkg in DIALER_PACKAGES || pkg.contains("dialer") || pkg.contains("incallui")
    }

    fun isSensitiveApp(packageName: String?): Boolean {
        val pkg = packageName?.lowercase() ?: return false
        return isDialer(pkg) || ScreenActionPolicy.isFinance(pkg) || SENSITIVE_APP_HINTS.any { pkg.contains(it) }
    }

    fun matchSensitiveWord(text: String?): String? {
        val tokens = TextNormalizer.tokens(text)
        if (tokens.isEmpty()) return null
        for (phrase in PHRASES) {
            if (containsSequence(tokens, phrase)) return phrase.joinToString(" ")
        }
        return null
    }

    fun decide(targetText: String?, packageName: String?, modelMessage: String? = null): SensitiveDecision {
        if (!ScreenActionPolicy.isScreenActionAllowed(packageName)) {
            return SensitiveDecision(true, SensitiveReason.BLOCKED_APP)
        }
        if (isDialer(packageName)) return SensitiveDecision(true, SensitiveReason.DIALER_APP)
        if (ScreenActionPolicy.isFinance(packageName)) return SensitiveDecision(true, SensitiveReason.FINANCE_APP)
        matchSensitiveWord(targetText)?.let { return SensitiveDecision(true, SensitiveReason.SENSITIVE_WORD, it) }
        matchSensitiveWord(modelMessage)?.let { return SensitiveDecision(true, SensitiveReason.SENSITIVE_WORD, it) }
        if (targetText.isNullOrBlank() && isSensitiveApp(packageName)) {
            return SensitiveDecision(true, SensitiveReason.UNKNOWN_TARGET_IN_SENSITIVE_APP)
        }
        return SensitiveDecision(false)
    }

    fun decideAt(
        elements: List<ScreenElement>,
        relX: Int,
        relY: Int,
        packageName: String?,
        modelMessage: String? = null,
    ): SensitiveDecision {
        val target = ScreenElements.elementAt(elements, relX, relY)?.label
        return decide(target, packageName, modelMessage)
    }

    private fun containsSequence(tokens: List<String>, phrase: List<String>): Boolean {
        if (phrase.size > tokens.size) return false
        for (i in 0..tokens.size - phrase.size) {
            var ok = true
            for (j in phrase.indices) {
                if (tokens[i + j] != phrase[j]) { ok = false; break }
            }
            if (ok) return true
        }
        return false
    }
}
