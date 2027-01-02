package com.dremarc.zafiro.data.storage

import android.content.Context
import com.dremarc.zafiro.data.localai.LocalAi
import com.dremarc.zafiro.data.localai.LocalAiSpec
import com.dremarc.zafiro.data.voice.VoskDownloader
import com.dremarc.zafiro.data.voice.VoskSpec
import com.dremarc.zafiro.i18n.tr
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

/** Lista lo que ocupa espacio en este teléfono y enlaza la limpieza con Android. */
object StorageCatalog {
    private const val PREFS = "storage_clean"
    private const val KEY_LAST = "last_auto_clean"

    fun items(context: Context): List<StorageItem> {
        val app = context.applicationContext
        val files = app.filesDir
        val localAi = File(files, "local-ai")
        val list = mutableListOf<StorageItem>()

        list += StorageItem(
            "cache", tr("Caché temporal"),
            listOfNotNull(app.cacheDir, app.externalCacheDir), true, StorageRisk.SAFE_CACHE,
            tr("Descargas a medias y archivos temporales. Se vuelve a crear sola."), keepRoots = true,
        )
        LocalAiSpec.MODELS.forEach { spec ->
            val model = File(localAi, "models/${spec.file}")
            if (model.exists()) {
                list += StorageItem(
                    "local-model-${spec.id}", tr("IA local: modelo {0}", spec.label),
                    listOf(model, File(localAi, "models/${spec.file}.ok")), true, StorageRisk.REDOWNLOADABLE,
                    tr("Se puede volver a bajar (unos {0} MB).", spec.size / (1L shl 20)),
                )
            }
        }
        list += StorageItem(
            "local-engine", tr("IA local: motor"),
            localAi.listFiles()?.filter { it.name.startsWith("engine-") || it.name == "tmp" }.orEmpty(),
            true, StorageRisk.REDOWNLOADABLE,
            tr("Se puede volver a bajar (unos {0} MB).", LocalAiSpec.ENGINE_SIZE / (1L shl 20)),
        )
        list += StorageItem(
            "vosk", tr("Voz sin conexión (Vosk)"), listOf(File(files, "vosk")), true, StorageRisk.REDOWNLOADABLE,
            tr("Se puede volver a bajar (unos {0} MB).", (VoskSpec.MODEL_SIZE + VoskSpec.ENGINE_SIZE) / (1L shl 20)),
        )
        list += StorageItem(
            "linux", tr("Linux y Claude Code"), listOf(File(files, "linux")), true, StorageRisk.REDOWNLOADABLE,
            tr("Se puede volver a instalar. Borra también lo que hayas guardado dentro de Linux. Reinicia Zafiro después."),
        )
        list += StorageItem(
            "generated", tr("Imágenes generadas"), listOf(File(files, "generated")), true, StorageRisk.REDOWNLOADABLE,
            tr("Las conversaciones que las muestran dejarán de verlas."), keepRoots = true,
        )
        list += StorageItem(
            "thumbs", tr("Miniaturas de fotos"), listOf(File(files, "thumbs")), true, StorageRisk.REDOWNLOADABLE,
            tr("Las fotos adjuntas se verán como tarjeta con icono."), keepRoots = true,
        )
        val databases = app.getDatabasePath("zafiro.db").parentFile
        list += StorageItem(
            "databases", tr("Conversaciones y bases de datos"), listOfNotNull(databases), false, StorageRisk.USER_DATA,
        )
        list += StorageItem(
            "whatsapp", tr("WhatsApp guardado"), listOf(app.noBackupFilesDir), false, StorageRisk.USER_DATA,
        )
        list += StorageItem(
            "user-files", tr("Recordatorios, memoria y mods"),
            listOf("reminders", "memory", "context", "agent", "mods", "lang").map { File(files, it) },
            false, StorageRisk.USER_DATA,
        )
        // Lo que no está en ninguna lista: así nada queda sin contar.
        val claimed = setOf("local-ai", "vosk", "linux", "generated", "thumbs", "reminders", "memory", "context", "agent", "mods", "lang")
        val others = files.listFiles()?.filter { it.name !in claimed }.orEmpty() +
            (app.dataDir.listFiles()?.filter { it.name !in setOf("files", "cache", "databases", "no_backup") }.orEmpty()) +
            (localAi.listFiles()?.filter { it.name != "tmp" && !it.name.startsWith("engine-") && it.name != "models" }.orEmpty()) +
            (File(localAi, "models").listFiles()?.filter { f -> LocalAiSpec.MODELS.none { f.name == it.file || f.name == it.file + ".ok" } }.orEmpty())
        list += StorageItem("other", tr("Otros datos de la app"), others, false, StorageRisk.USER_DATA)
        return list
    }

    fun apkBytes(context: Context): Long = runCatching {
        val info = context.applicationInfo
        File(info.sourceDir).length() + (info.splitSourceDirs?.sumOf { File(it).length() } ?: 0L)
    }.getOrDefault(0L)

    /** Borrado confirmado por el usuario. Usa las rutas propias de la app para que su estado se actualice. */
    fun delete(context: Context, item: StorageItem): Long {
        val app = context.applicationContext
        return when (item.id) {
            "vosk" -> {
                val size = StorageUsage.measure(listOf(item)).sumOf { it.bytes }
                VoskDownloader.shared(app).delete()
                size
            }
            else -> StorageCleaner.deleteItem(item).also {
                if (item.id.startsWith("local-")) runCatching { LocalAi.shared(app).cancelDownload() }
            }
        }
    }

    /** ¿Hay una descarga en marcha que no conviene pisar? */
    fun localAiBusy(context: Context): Boolean =
        runCatching { LocalAi.shared(context.applicationContext).state.value.step != null }.getOrDefault(false)

    private fun layout(app: Context): CleanLayout {
        return CleanLayout(
            filesDir = app.filesDir,
            cacheDir = app.cacheDir,
            activeEngineDir = "engine-${LocalAiSpec.ENGINE_VERSION}",
            knownModelFiles = LocalAiSpec.MODELS.map { it.file }.toSet(),
            activeVoskModel = VoskSpec.MODEL_NAME,
        )
    }

    /**
     * Limpieza diaria en segundo plano: llamar una vez al arrancar (ZafiroApplication.onCreate). No hace nada si
     * ya corrió en las últimas 24 h. No lanza excepciones.
     */
    fun autoClean(context: Context) {
        val app = context.applicationContext
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (now - prefs.getLong(KEY_LAST, 0L) < StorageCleaner.DAY_MS) return
        prefs.edit().putLong(KEY_LAST, now).apply()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching {
                val installed = runCatching {
                    app.packageManager.getPackageInfo(app.packageName, 0).longVersionCode
                }.getOrDefault(Long.MAX_VALUE)
                StorageCleaner.autoClean(layout(app), now) { apk ->
                    val archive = runCatching { app.packageManager.getPackageArchiveInfo(apk.path, 0) }.getOrNull()
                    archive == null || archive.longVersionCode <= installed
                }
            }
        }
    }
}
