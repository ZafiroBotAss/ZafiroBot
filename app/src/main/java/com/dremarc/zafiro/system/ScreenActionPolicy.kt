package com.dremarc.zafiro.system

enum class BlockReason { UNKNOWN_APP, ZAFIRO, GOOGLE_PERSONAL, PASSWORD_MANAGER, FINANCE, SYSTEM_SECURITY }

object ScreenActionPolicy {

    private val OWN_PREFIXES = listOf("com.dremarc.zafiro", "com.dremarc.grokbot")

    private val GOOGLE_PERSONAL = setOf(
        "com.google.android.gm",
        "com.google.android.gm.lite",
        "com.google.android.calendar",
        "com.google.android.apps.docs",
        "com.google.android.apps.docs.editors.docs",
        "com.google.android.apps.docs.editors.sheets",
        "com.google.android.apps.docs.editors.slides",
        "com.google.android.apps.photos",
        "com.google.android.apps.photosgo",
        "com.google.android.contacts",
        "com.google.android.keep",
        "com.google.android.apps.tachyon",
        "com.android.contacts",
        "com.samsung.android.app.contacts",
        "com.samsung.android.calendar",
    )

    private val PASSWORD_MANAGERS = setOf(
        "com.x8bit.bitwarden",
        "com.bitwarden.authenticator",
        "com.agilebits.onepassword",
        "com.onepassword.android",
        "com.lastpass.lpandroid",
        "com.dashlane",
        "com.callpod.android_apps.keeper",
        "keepass2android.keepass2android",
        "keepass2android.keepass2android_nonet",
        "com.kunzisoft.keepass.free",
        "com.kunzisoft.keepass.libre",
        "proton.android.pass",
        "com.google.android.gms",
        "com.google.android.apps.authenticator2",
        "com.azure.authenticator",
        "com.authy.authy",
        "io.enpass.app",
        "com.samsung.android.samsungpass",
        "com.samsung.android.samsungpassautofill",
        "com.duosecurity.duomobile",
        "com.siber.roboform",
        "com.okta.android.auth",
        "com.twofasapp",
        "com.beemdevelopment.aegis",
        "com.yubico.yubioath",
        "org.shadowice.flocke.andotp",
    )

    private val FINANCE = setOf(
        "com.bcp.bank.bcp",
        "com.bcp.innovacxion.yapeapp",
        "com.bcp.bank.tlc",
        "pe.com.interbank.mobilebanking",
        "com.bbva.nxt_peru",
        "pe.com.scotiabank.blpm.android.client",
        "com.paypal.android.p2pmobile",
        "com.mercadopago.wallet",
        "com.google.android.apps.walletnfcrel",
        "com.google.android.apps.nbu.paisa.user",
        "com.samsung.android.spay",
        "com.revolut.revolut",
        "com.binance.dev",
        "com.coinbase.android",
        "com.squareup.cash",
        "com.venmo",
        "com.zellepay.zelle",
        "com.nu.production",
        "com.wise.android",
        "com.transferwise.android",
        "com.chase.sig.android",
        "com.konylabs.capitalone",
        "com.infonow.bofa",
        "com.wf.wellsfargomobile",
        "com.citi.citimobile",
        "com.usaa.mobile.android.usaa",
        "com.americanexpress.android.acctsvcs.us",
        "com.discoverfinancial.mobile",
        "com.robinhood.android",
        "br.com.intermedium",
        "com.itau",
        "com.bradesco",
        "com.nequi.mobileapp",
    )

    private val FINANCE_CONTAINS = listOf(
        "bank", "banco", "banca", "wallet", "interbank", "yape", "bbva", "scotiabank", "bcp", "paypal",
        "mercadopago", "fintech", "crypto", "banque", "sparkasse", "capitalone", "wellsfargo", "santander",
        "nequi", "banbif", "cajaarequipa", "cajahuancayo", "cajapiura", "cajatrujillo", "cajacusco",
    )
    private val FINANCE_EDGE = listOf("pay", "plin")

    private val SECURITY_PACKAGES = setOf(
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.android.certinstaller",
        "com.android.keychain",
        "com.android.vpndialogs",
        "com.android.managedprovisioning",
        "com.samsung.android.biometrics.app.setting",
        "com.android.credentialmanager",
    )

    private val SETTINGS_PACKAGES = setOf("com.android.settings", "com.samsung.android.settings", "com.miui.securitycenter")

    private val SECURITY_CLASS_HINTS = listOf(
        "security", "password", "lock", "biometric", "fingerprint", "face", "credential", "encrypt",
        "deviceadmin", "admin", "account", "trust", "privacy", "accessibility", "pin", "pattern",
        "usb", "developer", "permission", "installunknown", "specialaccess", "notificationaccess",
    )

    private val SECURITY_TITLE_HINTS = listOf(
        "segur", "contrase", "bloqueo", "huella", "biometr", "privacidad", "cuentas", "administrador",
        "security", "password", "screen lock", "fingerprint", "privacy", "accounts", "device admin",
        "senha", "privacidade", "contas", "impress", "securite", "mot de passe", "verrouill", "empreinte",
        "confidentialite", "comptes", "accesibilidad", "accessibility", "acessibilidade", "accessibilite",
        "credencial", "credential", "desarrollador", "developer", "permis", "permiss",
    )

    fun isScreenActionAllowed(
        packageName: String?,
        windowClass: String? = null,
        windowTitle: String? = null,
        ownPackage: String? = null,
    ): Boolean = blockReason(packageName, windowClass, windowTitle, ownPackage) == null

    fun blockReason(
        packageName: String?,
        windowClass: String? = null,
        windowTitle: String? = null,
        ownPackage: String? = null,
    ): BlockReason? {
        val pkg = packageName?.trim()?.lowercase()
        if (pkg.isNullOrEmpty()) return BlockReason.UNKNOWN_APP
        if (isOwn(pkg, ownPackage)) return BlockReason.ZAFIRO
        if (pkg in GOOGLE_PERSONAL) return BlockReason.GOOGLE_PERSONAL
        if (pkg in PASSWORD_MANAGERS || isPasswordManagerLike(pkg)) return BlockReason.PASSWORD_MANAGER
        if (isFinance(pkg)) return BlockReason.FINANCE
        if (pkg in SECURITY_PACKAGES) return BlockReason.SYSTEM_SECURITY
        if (pkg in SETTINGS_PACKAGES && isSecurityScreen(windowClass, windowTitle)) return BlockReason.SYSTEM_SECURITY
        return null
    }

    fun isFinance(packageName: String?): Boolean {
        val pkg = packageName?.trim()?.lowercase()
        if (pkg.isNullOrEmpty()) return false
        if (pkg in FINANCE) return true
        val segments = pkg.split('.', '_', '-').filter { it.isNotEmpty() }
        return segments.any { seg ->
            FINANCE_CONTAINS.any { seg.contains(it) } ||
                FINANCE_EDGE.any { seg.startsWith(it) || seg.endsWith(it) }
        }
    }

    /**
     * Pantalla de Ajustes que no se puede identificar (sin clase, un diálogo genérico o una subpantalla
     * sin título). Quien toca la pantalla la trata como protegida.
     */
    fun isUnknownSettingsScreen(packageName: String?, windowClass: String?, windowTitle: String?): Boolean {
        if (packageName?.trim()?.lowercase() !in SETTINGS_PACKAGES) return false
        if (windowClass.isNullOrBlank() || windowClass.startsWith("android.")) return true
        return windowClass.endsWith("SubSettings") && windowTitle.isNullOrBlank()
    }

    fun isSecurityScreen(windowClass: String?, windowTitle: String? = null): Boolean {
        val cls = windowClass?.lowercase()?.substringAfterLast('.').orEmpty()
        if (cls.isNotEmpty() && SECURITY_CLASS_HINTS.any { cls.contains(it) }) return true
        val title = TextNormalizer.normalize(windowTitle)
        return title.isNotEmpty() && SECURITY_TITLE_HINTS.any { title.contains(it) }
    }

    private fun isPasswordManagerLike(pkg: String): Boolean =
        pkg.contains("bitwarden") || pkg.contains("onepassword") || pkg.contains("1password") ||
            pkg.contains("lastpass") || pkg.contains("keepass") || pkg.contains("password") ||
            pkg.contains("authenticator") || pkg.contains("enpass") || pkg.contains("nordpass")

    private fun isOwn(pkg: String, ownPackage: String?): Boolean =
        OWN_PREFIXES.any { pkg == it || pkg.startsWith("$it.") } ||
            (ownPackage != null && pkg == ownPackage.lowercase())
}
