package com.dremarc.zafiro.overlay

import android.content.Context
import android.provider.Settings

class OrbPrefs(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = prefs.getBoolean(KEY_ORB, true)
        set(value) = prefs.edit().putBoolean(KEY_ORB, value).apply()

    fun canDraw(): Boolean = runCatching { Settings.canDrawOverlays(app) }.getOrDefault(false)

    private companion object {
        const val PREFS = "voice"
        const val KEY_ORB = "orb_overlay"
    }
}
