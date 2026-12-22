package com.dremarc.zafiro.system

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AllowedAppsPolicyTest {

    @Test
    fun emptyListAllowsNothing() {
        assertEquals(AppAccess.NOT_IN_LIST, AllowedAppsPolicy.access("com.google.android.youtube", emptySet()))
        assertEquals(AppAccess.NO_APP, AllowedAppsPolicy.access(null, setOf("com.google.android.youtube")))
        assertEquals(AppAccess.NO_APP, AllowedAppsPolicy.access("  ", emptySet()))
    }

    @Test
    fun listedAppIsAllowed() {
        assertEquals(AppAccess.ALLOWED, AllowedAppsPolicy.access("com.google.android.youtube", setOf("com.google.android.youtube")))
        assertEquals(AppAccess.ALLOWED, AllowedAppsPolicy.access("Com.Google.Android.YouTube", setOf(" com.google.android.youtube ")))
    }

    @Test
    fun blockedAppsStayBlockedEvenIfListed() {
        listOf(
            "com.bcp.bank.bcp",
            "com.bcp.innovacxion.yapeapp",
            "com.x8bit.bitwarden",
            "com.google.android.gm",
            "com.android.permissioncontroller",
            "com.dremarc.grokbot",
        ).forEach { pkg ->
            assertFalse(pkg, AllowedAppsPolicy.canBeAllowed(pkg))
            assertEquals(pkg, AppAccess.BLOCKED, AllowedAppsPolicy.access(pkg, setOf(pkg)))
        }
        assertEquals(AppAccess.BLOCKED, AllowedAppsPolicy.access("org.custom", setOf("org.custom"), ownPackage = "org.custom"))
    }

    @Test
    fun securityScreensOfSettingsAreBlocked() {
        val settings = setOf("com.android.settings")
        assertEquals(AppAccess.ALLOWED, AllowedAppsPolicy.access("com.android.settings", settings, windowClass = "DisplaySettings"))
        assertEquals(
            AppAccess.BLOCKED,
            AllowedAppsPolicy.access("com.android.settings", settings, windowClass = "com.android.settings.SecuritySettings"),
        )
    }

    @Test
    fun normalizeDropsBlockedAndBlankEntries() {
        assertEquals(
            setOf("com.google.android.youtube"),
            AllowedAppsPolicy.normalize(listOf("com.google.android.youtube", "", "com.paypal.android.p2pmobile", " COM.GOOGLE.ANDROID.YOUTUBE ")),
        )
        assertTrue(AllowedAppsPolicy.canBeAllowed("com.spotify.music"))
    }

    @Test
    fun browsersAndTheGoogleAppCannotBeControlled() {
        val installed = setOf("com.acme.web")
        for (pkg in listOf("com.android.chrome", "com.google.android.googlequicksearchbox", "org.x.mybrowser", "com.acme.web")) {
            assertFalse(pkg, AllowedAppsPolicy.canBeAllowed(pkg, browsers = installed))
            assertEquals(pkg, AppAccess.BLOCKED, AllowedAppsPolicy.access(pkg, setOf(pkg), browsers = installed))
        }
    }
}
