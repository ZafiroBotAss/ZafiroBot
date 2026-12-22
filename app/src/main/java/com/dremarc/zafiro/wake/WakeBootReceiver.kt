package com.dremarc.zafiro.wake

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Al encender el teléfono o actualizar Zafiro, vuelve a escuchar «Zafiro» si lo tenías activado. */
class WakeBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            runCatching { WakeWord.startIfEnabled(context) }
        }
    }
}
