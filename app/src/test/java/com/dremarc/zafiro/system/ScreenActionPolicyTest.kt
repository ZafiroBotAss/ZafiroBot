package com.dremarc.zafiro.system

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenActionPolicyTest {

    @Test
    fun unknownPackageIsNeverAllowed() {
        assertFalse(ScreenActionPolicy.isScreenActionAllowed(null))
        assertFalse(ScreenActionPolicy.isScreenActionAllowed("  "))
        assertEquals(BlockReason.UNKNOWN_APP, ScreenActionPolicy.blockReason(null))
    }

    @Test
    fun blocksZafiroItself() {
        assertEquals(BlockReason.ZAFIRO, ScreenActionPolicy.blockReason("com.dremarc.zafiro"))
        assertEquals(BlockReason.ZAFIRO, ScreenActionPolicy.blockReason("com.dremarc.grokbot"))
        assertEquals(BlockReason.ZAFIRO, ScreenActionPolicy.blockReason("com.dremarc.grokbot.test"))
        assertEquals(BlockReason.ZAFIRO, ScreenActionPolicy.blockReason("org.custom.build", ownPackage = "org.custom.build"))
        assertNull(ScreenActionPolicy.blockReason("com.dremarc.other"))
    }

    @Test
    fun blocksGooglePersonalDataApps() {
        listOf(
            "com.google.android.gm",
            "com.google.android.calendar",
            "com.google.android.apps.docs",
            "com.google.android.apps.docs.editors.docs",
            "com.google.android.apps.photos",
            "com.google.android.contacts",
        ).forEach { assertEquals(it, BlockReason.GOOGLE_PERSONAL, ScreenActionPolicy.blockReason(it)) }
    }

    @Test
    fun blocksPasswordManagers() {
        listOf(
            "com.x8bit.bitwarden",
            "com.agilebits.onepassword",
            "com.lastpass.lpandroid",
            "com.google.android.gms",
            "org.example.keepassdx",
        ).forEach { assertEquals(it, BlockReason.PASSWORD_MANAGER, ScreenActionPolicy.blockReason(it)) }
    }

    @Test
    fun blocksBankingAndPaymentsByListAndHeuristics() {
        listOf(
            "com.bcp.bank.bcp",
            "com.bcp.innovacxion.yapeapp",
            "pe.com.interbank.mobilebanking",
            "com.bbva.nxt_peru",
            "pe.com.scotiabank.blpm.android.client",
            "com.example.mibanco",
            "com.acme.plinapp",
            "com.acme.wallet",
            "net.one97.paytm",
            "com.samsung.android.samsungpay",
            "com.paypal.android.p2pmobile",
        ).forEach { assertEquals(it, BlockReason.FINANCE, ScreenActionPolicy.blockReason(it)) }
    }

    @Test
    fun blocksMoreBanksPasswordManagersAndAuthenticators() {
        listOf(
            "com.chase.sig.android", "com.konylabs.capitalone", "com.infonow.bofa", "br.com.intermedium",
            "com.nequi.MobileApp", "io.enpass.app", "com.samsung.android.samsungpass", "com.duosecurity.duomobile",
            "com.bcp.bank.bcp", "com.bcp.innovacxion.yapeapp", "pe.com.interbank.mobilebanking", "com.bbva.nxt_peru",
            "pe.com.scotiabank.blpm.android.client", "pe.cajaarequipa.movil", "com.acme.authenticator",
            "com.acme.passwordsafe",
        ).forEach { assertFalse(it, ScreenActionPolicy.isScreenActionAllowed(it)) }
    }

    @Test
    fun unidentifiedSettingsScreensAreProtected() {
        fun unknown(cls: String?, title: String? = null, pkg: String = "com.android.settings") =
            ScreenActionPolicy.isUnknownSettingsScreen(pkg, cls, title)
        assertTrue(unknown(null))
        assertTrue(unknown("android.app.AlertDialog", "Wi-Fi"))
        assertTrue(unknown("com.android.settings.SubSettings"))
        assertFalse(unknown("com.android.settings.SubSettings", "Wi-Fi"))
        assertFalse(unknown("com.android.settings.Settings"))
        assertFalse(unknown(null, pkg = "com.whatsapp"))
    }

    @Test
    fun allowsOrdinaryApps() {
        listOf(
            "com.whatsapp",
            "com.spotify.music",
            "com.android.chrome",
            "com.google.android.youtube",
            "com.google.android.apps.maps",
            "com.android.settings",
            "com.instagram.android",
            "com.google.android.apps.messaging",
        ).forEach { assertTrue(it, ScreenActionPolicy.isScreenActionAllowed(it)) }
        assertFalse(ScreenActionPolicy.isFinance("com.google.android.apps.maps"))
        assertFalse(ScreenActionPolicy.isFinance("com.android.display"))
    }

    @Test
    fun blocksSystemSecurityScreens() {
        assertEquals(BlockReason.SYSTEM_SECURITY, ScreenActionPolicy.blockReason("com.android.permissioncontroller"))
        assertEquals(
            BlockReason.SYSTEM_SECURITY,
            ScreenActionPolicy.blockReason("com.android.settings", windowClass = "com.android.settings.password.ChooseLockGeneric"),
        )
        assertEquals(
            BlockReason.SYSTEM_SECURITY,
            ScreenActionPolicy.blockReason("com.android.settings", windowClass = "com.android.settings.SubSettings", windowTitle = "Seguridad y privacidad"),
        )
        assertEquals(
            BlockReason.SYSTEM_SECURITY,
            ScreenActionPolicy.blockReason("com.android.settings", windowTitle = "Contraseñas y cuentas"),
        )
        assertTrue(
            ScreenActionPolicy.isScreenActionAllowed("com.android.settings", windowClass = "com.android.settings.SubSettings", windowTitle = "Wi-Fi"),
        )
        assertTrue(ScreenActionPolicy.isScreenActionAllowed("com.whatsapp", windowTitle = "Security"))
    }
}
