package com.dremarc.zafiro.system

import android.content.Context
import android.content.Intent

/** Aplicaciones con icono de lanzador (visibles gracias al bloque `<queries>` del manifiesto). */
class InstalledApps(private val context: Context) {

    fun list(): List<AppEntry> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, 0)
            .map { AppEntry(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }

    fun search(query: String, limit: Int = 5): List<AppEntry> = AppSearch.search(query, list(), limit)

    fun launchIntent(packageName: String): Intent? =
        context.packageManager.getLaunchIntentForPackage(packageName)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Abre la mejor coincidencia para [name]; devuelve la aplicación abierta o null. */
    fun launchByName(name: String): AppEntry? {
        val match = search(name, 1).firstOrNull() ?: return null
        val intent = launchIntent(match.packageName) ?: return null
        context.startActivity(intent)
        return match
    }
}
