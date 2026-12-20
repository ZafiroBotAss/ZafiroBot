package com.dremarc.zafiro.data.voice

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.provider.Settings

object MicPermission {
    /** Tras pedir el permiso: denegado y sin opción de volver a preguntar, solo queda Ajustes del sistema. */
    fun isPermanentlyDenied(granted: Boolean, canAskAgain: Boolean): Boolean = !granted && !canAskAgain

    fun activityOf(context: Context): Activity? {
        var current: Context? = context
        while (current is ContextWrapper) {
            if (current is Activity) return current
            current = current.baseContext
        }
        return null
    }

    fun openAppSettings(context: Context): Boolean = runCatching {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }.isSuccess

    fun onDenied(context: Context) {
        val activity = activityOf(context) ?: return
        val canAsk = androidx.core.app.ActivityCompat.shouldShowRequestPermissionRationale(
            activity,
            android.Manifest.permission.RECORD_AUDIO,
        )
        if (isPermanentlyDenied(granted = false, canAskAgain = canAsk)) openAppSettings(context)
    }
}
