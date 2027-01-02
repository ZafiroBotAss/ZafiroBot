package com.dremarc.zafiro.system

import com.dremarc.zafiro.i18n.tr

/**
 * Modo de apps sensibles (bancos, billeteras). Mientras una de la lista está en primer plano, Zafiro
 * no lee la pantalla ni hace nada en ella, y no guarda notificaciones suyas. Aquí solo hay decisiones
 * puras (sin Android) para poder probarlas; solo se manejan nombres de paquete.
 */
object SensitiveAppsPolicy {

    /** Zafiro nunca se marca a sí mismo. */
    private val OWN_PREFIXES = listOf("com.dremarc.zafiro", "com.dremarc.grokbot")

    /** Paquetes exactos de bancos y billeteras conocidos (de la tienda oficial; solo los seguros). */
    internal val KNOWN_PACKAGES = setOf(
        "com.paypal.android.p2pmobile",
        "com.google.android.apps.walletnfcrel",
        "com.samsung.android.spay",
        "com.mercadopago.wallet",
        "com.revolut.revolut",
        "com.transferwise.android",
        "com.nu.production",
        "com.bcp.innovacxion.yapeapp",
        "com.bcp.bank.bcp",
        "pe.com.interbank.mobilebanking",
        "com.bbva.nxt_peru",
        "pe.com.scotiabank.blpm.android.client",
        "com.venmo",
        "com.squareup.cash",
        "com.coinbase.android",
        "com.binance.dev",
        "com.robinhood.android",
        "com.chase.sig.android",
        "com.infonow.bofa",
        "com.wf.wellsfargomobile",
        "com.konylabs.capitalone",
    )

    /**
     * Palabras que deben ser TODO un trozo del paquete o una palabra de la etiqueta, o empezar/acabar en
     * él (banco, mybank, mobilebanking, yapeapp): así «wallpaper» no casa con «wallet».
     */
    private val EDGE_WORDS = listOf("bank", "banco", "banca", "banque", "wallet", "billetera", "fintech", "yape")

    /** Marcas que casan dentro de un trozo del paquete (son muy específicas). */
    private val BRAND_WORDS = listOf(
        "interbank", "scotiabank", "credicorp", "bbva", "santander", "nubank", "paypal", "mercadopago", "financiera",
    )

    /** Solo valen como trozo o palabra completa (son cortas y darían falsos positivos dentro de otras). */
    private val EXACT_WORDS = setOf("bcp", "plin", "revolut")

    /** «Caja» sola es una caja de herramientas; con una de estas palabras es una caja municipal o rural. */
    private val CAJA_COMPANIONS = setOf(
        "arequipa", "huancayo", "piura", "trujillo", "cusco", "sullana", "ica", "tacna", "maynas",
        "municipal", "rural", "ahorro", "ahorros", "cooperativa",
    )

    /** Apps del sistema: no se marcan por heurística (sí si están en la lista exacta). */
    private val SYSTEM_PREFIXES = listOf("com.android.", "android.", "com.google.android.gms", "com.google.android.gsf")

    fun normalize(pkg: String?): String = pkg?.trim()?.lowercase().orEmpty()

    /** null o vacío nunca es sensible. Sin distinguir mayúsculas ni espacios, también en [list]. */
    fun isSensitive(pkg: String?, list: Set<String>): Boolean {
        val p = normalize(pkg)
        return p.isNotEmpty() && list.any { normalize(it) == p }
    }

    /** Qué apps instaladas se proponen al primer arranque: lista conocida + heurística (ver reglas arriba). */
    fun defaultsFrom(installed: List<AppEntry>, ownPackage: String? = null): Set<String> =
        installed.filter { looksSensitive(it, ownPackage) }.map { normalize(it.packageName) }.toSet()

    /**
     * Reglas, en orden: (1) ni Zafiro ni navegadores; (2) paquete de la lista conocida; (3) ni apps del
     * sistema; (4) trozos del paquete (separados por . _ -) con las palabras de borde, marcas, «bcp»/«plin»
     * exactos o «caja…» larga; (5) palabras de la etiqueta con las mismas reglas.
     */
    internal fun looksSensitive(app: AppEntry, ownPackage: String?): Boolean {
        val pkg = normalize(app.packageName)
        if (pkg.isEmpty()) return false
        if (OWN_PREFIXES.any { pkg == it || pkg.startsWith("$it.") } || (ownPackage != null && pkg == ownPackage.lowercase())) return false
        if (AllowedAppsPolicy.isBrowser(pkg)) return false
        if (pkg in KNOWN_PACKAGES) return true
        if (SYSTEM_PREFIXES.any { pkg.startsWith(it) }) return false
        val segments = pkg.split('.', '_', '-').filter { it.isNotEmpty() }
        if (segments.any(::wordMatches) || segments.any { it.startsWith("caja") && it.length > 6 }) return true
        val words = TextNormalizer.tokens(app.label)
        if (words.any(::wordMatches)) return true
        return words.contains("caja") && words.any { it in CAJA_COMPANIONS }
    }

    private fun wordMatches(word: String): Boolean =
        word in EXACT_WORDS ||
            EDGE_WORDS.any { word.startsWith(it) || word.endsWith(it) } ||
            BRAND_WORDS.any { word.contains(it) }

    /**
     * ¿Hay que negarse a leer o tocar la pantalla? Decide por el paquete del primer plano ahora mismo:
     * un [flag] viejo (p. ej. tras quitar la app de la lista) no bloquea si el paquete actual no es sensible.
     * Solo sin paquete conocido manda el [flag]. Mientras la lista inicial no esté hecha ([seeded] false)
     * se bloquea también lo que la política de finanzas ya reconoce, por prudencia.
     */
    fun shouldBlock(foregroundPkg: String?, list: Set<String>, flag: Boolean = false, seeded: Boolean = true): Boolean {
        if (normalize(foregroundPkg).isEmpty()) return flag
        return isSensitive(foregroundPkg, list) || (!seeded && ScreenActionPolicy.isFinance(foregroundPkg))
    }

    /** ¿Se ignora una notificación de [pkg]? Mismo criterio que la pantalla (WhatsApp también, si se lista). */
    fun shouldIgnoreNotification(pkg: String?, list: Set<String>, seeded: Boolean = true): Boolean =
        shouldBlock(pkg, list, flag = false, seeded = seeded)

    /** Lo que se dice cuando una orden iría dentro de una app sensible. */
    fun refusal(app: String): String = tr("Zafiro no toca esa app ({0}). Es una app sensible.", app)

    /** La lista inicial: solo se hace una vez y sin perder lo que el usuario ya añadió. null = no hacer nada. */
    fun seedPlan(initialized: Boolean, stored: Set<String>, installed: List<AppEntry>, ownPackage: String? = null): Set<String>? {
        if (initialized || installed.isEmpty()) return null
        return stored.map(::normalize).filter { it.isNotEmpty() }.toSet() + defaultsFrom(installed, ownPackage)
    }
}
