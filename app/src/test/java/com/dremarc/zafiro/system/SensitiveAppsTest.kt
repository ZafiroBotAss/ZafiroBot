package com.dremarc.zafiro.system

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SensitiveAppsTest {

    private fun app(label: String, pkg: String) = AppEntry(label, pkg)

    @Test
    fun isSensitiveIgnoresCaseSpacesAndBlank() {
        val list = setOf("com.bank.app", " Com.Wallet.App ")
        assertTrue(SensitiveAppsPolicy.isSensitive("COM.BANK.APP", list))
        assertTrue(SensitiveAppsPolicy.isSensitive("  com.bank.app ", list))
        assertTrue(SensitiveAppsPolicy.isSensitive("com.wallet.app", list))
        assertFalse(SensitiveAppsPolicy.isSensitive("com.other", list))
        assertFalse(SensitiveAppsPolicy.isSensitive(null, list))
        assertFalse(SensitiveAppsPolicy.isSensitive("   ", list))
        assertFalse(SensitiveAppsPolicy.isSensitive("", setOf("")))
        assertFalse(SensitiveAppsPolicy.isSensitive("com.bank.app", emptySet()))
    }

    @Test
    fun knownPackagesAreDetected() {
        val installed = listOf(
            app("PayPal", "com.paypal.android.p2pmobile"),
            app("Google Wallet", "com.google.android.apps.walletnfcrel"),
            app("Samsung Wallet", "com.samsung.android.spay"),
            app("Mercado Pago", "com.mercadopago.wallet"),
            app("Revolut", "com.revolut.revolut"),
            app("Wise", "com.transferwise.android"),
            app("Nu", "com.nu.production"),
            app("Yape", "com.bcp.innovacxion.yapeapp"),
        )
        assertEquals(installed.map { it.packageName }.toSet(), SensitiveAppsPolicy.defaultsFrom(installed))
    }

    @Test
    fun heuristicsMatchByPackageSegmentOrLabelWord() {
        val installed = listOf(
            app("Banca Móvil", "com.acme.movil"),
            app("Mi Banco", "com.foo.app"),
            app("Billetera Pro", "com.pro.app"),
            app("Caja Huancayo", "pe.caja.hu"),
            app("Tu app", "pe.com.mybank.mobilebanking"),
            app("Otra", "com.tienda.cryptowallet"),
            app("Plin", "pe.com.plin"),
            app("BBVA", "pe.com.xyz.app"),
            app("Tu dinero", "com.fintech.dinero"),
            app("Cuenta", "pe.com.cajaarequipa.app"),
        )
        assertEquals(installed.map { it.packageName }.toSet(), SensitiveAppsPolicy.defaultsFrom(installed))
    }

    @Test
    fun falsePositiveGuards() {
        val installed = listOf(
            app("Wallpaper", "com.wall.paper"),
            app("Caja de herramientas", "com.tools.box"),
            app("Plinko", "com.game.plinko"),
            app("Revolution", "com.game.revolution"),
            app("Payslip", "com.hr.payslip"),
            app("Wallet", "com.android.walletapp"),
            app("Banco del sistema", "android.bank.system"),
            app("Chrome", "com.android.chrome"),
            app("Firefox", "org.mozilla.firefox"),
            app("Mi navegador", "com.acme.browser.bank"),
            app("Zafiro", "com.dremarc.zafiro"),
            app("Zafiro banco", "com.dremarc.zafiro.debug"),
            app("Spotify", "com.spotify.music"),
            app("Ajustes", "com.samsung.android.settings"),
            app("", ""),
        )
        assertEquals(emptySet<String>(), SensitiveAppsPolicy.defaultsFrom(installed, ownPackage = "com.dremarc.zafiro"))
    }

    @Test
    fun ownPackageIsNeverFlaggedEvenIfNamedLikeABank() {
        val installed = listOf(app("Mi Banco", "com.custom.bank"))
        assertEquals(emptySet<String>(), SensitiveAppsPolicy.defaultsFrom(installed, ownPackage = "com.custom.bank"))
    }

    @Test
    fun defaultsAreLowercasePackagesOnly() {
        val d = SensitiveAppsPolicy.defaultsFrom(listOf(app("PayPal", "Com.PayPal.Android.P2PMobile")))
        assertEquals(setOf("com.paypal.android.p2pmobile"), d)
    }

    @Test
    fun seedHappensOnceAndKeepsWhatTheUserAdded() {
        val installed = listOf(app("PayPal", "com.paypal.android.p2pmobile"), app("Spotify", "com.spotify.music"))
        assertEquals(
            setOf("com.paypal.android.p2pmobile"),
            SensitiveAppsPolicy.seedPlan(false, emptySet(), installed),
        )
        assertEquals(
            setOf("com.mine", "com.paypal.android.p2pmobile"),
            SensitiveAppsPolicy.seedPlan(false, setOf(" Com.Mine "), installed),
        )
        // Ya hecha: no se toca lo que el usuario quitó.
        assertNull(SensitiveAppsPolicy.seedPlan(true, emptySet(), installed))
        // Sin lista de apps (consulta fallida): se reintenta otro día.
        assertNull(SensitiveAppsPolicy.seedPlan(false, emptySet(), emptyList()))
    }

    @Test
    fun shouldBlockFollowsTheLivePackage() {
        val list = setOf("com.bank.app")
        assertTrue(SensitiveAppsPolicy.shouldBlock("com.bank.app", list))
        assertTrue(SensitiveAppsPolicy.shouldBlock(" COM.BANK.APP", list))
        assertFalse(SensitiveAppsPolicy.shouldBlock("com.spotify.music", list))
        assertFalse(SensitiveAppsPolicy.shouldBlock("com.bank.app", emptySet()))
    }

    @Test
    fun staleFlagDoesNotBlockWhenTheLivePackageIsClean() {
        val list = setOf("com.bank.app")
        assertFalse(SensitiveAppsPolicy.shouldBlock("com.spotify.music", list, flag = true))
        // Se quitó la app de la lista estando dentro: manda el paquete actual.
        assertFalse(SensitiveAppsPolicy.shouldBlock("com.bank.app", emptySet(), flag = true))
    }

    @Test
    fun unknownPackageFallsBackToTheFlag() {
        assertTrue(SensitiveAppsPolicy.shouldBlock(null, emptySet(), flag = true))
        assertTrue(SensitiveAppsPolicy.shouldBlock("  ", emptySet(), flag = true))
        assertFalse(SensitiveAppsPolicy.shouldBlock(null, emptySet(), flag = false))
    }

    @Test
    fun beforeSeedingKnownFinanceAppsAreBlockedToo() {
        assertTrue(SensitiveAppsPolicy.shouldBlock("com.bcp.bank.bcp", emptySet(), seeded = false))
        assertFalse(SensitiveAppsPolicy.shouldBlock("com.bcp.bank.bcp", emptySet(), seeded = true))
        assertFalse(SensitiveAppsPolicy.shouldBlock("com.spotify.music", emptySet(), seeded = false))
    }

    @Test
    fun notificationsOfSensitiveAppsAreIgnored() {
        val list = setOf("com.bank.app", "com.whatsapp")
        assertTrue(SensitiveAppsPolicy.shouldIgnoreNotification("com.bank.app", list))
        // Si el usuario lista WhatsApp, también se ignoran sus notificaciones.
        assertTrue(SensitiveAppsPolicy.shouldIgnoreNotification("com.whatsapp", list))
        assertFalse(SensitiveAppsPolicy.shouldIgnoreNotification("com.spotify.music", list))
        assertFalse(SensitiveAppsPolicy.shouldIgnoreNotification("", list))
        assertFalse(SensitiveAppsPolicy.shouldIgnoreNotification(null, list))
    }

    @Test
    fun notificationFilterDropsSensitivePackages() {
        val sensitive = setOf("com.bank.app")
        assertFalse(NotificationFilter.accept("com.bank.app", "com.dremarc.zafiro", false, false, "msg", sensitive))
        assertTrue(NotificationFilter.accept("com.whatsapp", "com.dremarc.zafiro", false, false, "msg", sensitive))
        assertTrue(NotificationFilter.accept("com.bank.app", "com.dremarc.zafiro", false, false, "msg"))
    }

    @Test
    fun sensitiveAppCanNeverBeAllowedForControl() {
        val list = setOf("com.acme.notes")
        assertFalse(AllowedAppsPolicy.canBeAllowed("com.acme.notes", sensitive = list))
        assertTrue(AllowedAppsPolicy.canBeAllowed("com.acme.notes"))
        assertEquals(AppAccess.SENSITIVE, AllowedAppsPolicy.access("COM.ACME.NOTES", setOf("com.acme.notes"), sensitive = list))
        assertEquals(emptySet<String>(), AllowedAppsPolicy.normalize(listOf("com.acme.notes"), sensitive = list))
        assertEquals(AppAccess.ALLOWED, AllowedAppsPolicy.access("com.acme.notes", setOf("com.acme.notes")))
    }

    @Test
    fun voiceRefusalText() {
        assertEquals("Zafiro no toca esa app (Mi Banco). Es una app sensible.", SensitiveAppsPolicy.refusal("Mi Banco"))
    }
}
