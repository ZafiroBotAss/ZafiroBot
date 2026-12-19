package com.dremarc.zafiro.mods

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.dremarc.zafiro.i18n.tr
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

interface ModRepository {
    val state: StateFlow<ModsSnapshot>
    fun install(bytes: ByteArray, pinnedSha256: String? = null): Result<InstalledMod>
    fun enable(id: String, granted: Set<String>)
    fun disable(id: String)
    fun setGlobalEnabled(enabled: Boolean)
    fun setSetting(id: String, key: String, value: String)
    fun uninstall(id: String)
}

@Serializable
data class ModRecord(
    val id: String,
    val version: String,
    val trust: String = TrustLevel.LOCAL.name,
    val enabled: Boolean = false,
    val granted: List<String> = emptyList(),
    val settings: Map<String, String> = emptyMap(),
)

@Serializable
data class ModsData(
    val globalEnabled: Boolean = true,
    val mods: List<ModRecord> = emptyList(),
)

object ModGrants {
    fun required(manifest: ModManifest): Set<String> =
        manifest.parsedPermissions.filterNot { it.optional }.map { it.name }.toSet()

    fun sanitize(manifest: ModManifest, granted: Set<String>): Set<String> {
        val declared = manifest.parsedPermissions.map { it.name }.toSet()
        return (granted intersect declared) + required(manifest)
    }
}

class ModStore(context: Context) : ModRepository {
    private val root = File(context.filesDir, "mods")
    private val appVersion: String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    }.getOrDefault("")
    private val prefs: SharedPreferences = try {
        open(context)
    } catch (e: Exception) {
        context.deleteSharedPreferences(FILE)
        open(context)
    }
    private val json = Json { ignoreUnknownKeys = true }
    private val manifests = HashMap<String, ModManifest?>()
    private var data: ModsData = loadData()
    private val snapshot = MutableStateFlow(build(data))
    override val state: StateFlow<ModsSnapshot> = snapshot.asStateFlow()

    @Synchronized
    override fun install(bytes: ByteArray, pinnedSha256: String?): Result<InstalledMod> = runCatching {
        val pkg = ModArchive.read(bytes, appVersion).getOrThrow()
        val trust = ModTrust.evaluate(bytes, pkg.manifestBytes, pkg.signature, pinnedSha256)
        val id = pkg.manifest.id
        val previous = data.mods.firstOrNull { it.id == id }
        ModArchive.extract(pkg, root)
        manifests["$id/${pkg.manifest.version}"] = pkg.manifest
        File(root, id).listFiles()?.filter { it.name != pkg.manifest.version }?.forEach { it.deleteRecursively() }
        val record = ModRecord(id, pkg.manifest.version, trust.name, enabled = false, settings = previous?.settings.orEmpty())
        save(data.copy(mods = data.mods.filterNot { it.id == id } + record))
        snapshot.value.mods.first { it.id == id }
    }

    @Synchronized
    override fun enable(id: String, granted: Set<String>) = edit(id) { record, manifest ->
        record.copy(enabled = true, granted = ModGrants.sanitize(manifest, granted).sorted())
    }

    @Synchronized
    override fun disable(id: String) = edit(id) { record, _ -> record.copy(enabled = false) }

    @Synchronized
    override fun setGlobalEnabled(enabled: Boolean) = save(data.copy(globalEnabled = enabled))

    @Synchronized
    override fun setSetting(id: String, key: String, value: String) = edit(id) { record, manifest ->
        if (manifest.settings.none { it.key == key }) record
        else record.copy(settings = record.settings + (key to value.take(ModValidator.MAX_ARG_TEXT)))
    }

    @Synchronized
    override fun uninstall(id: String) {
        if (!ModValidator.ID.matches(id)) return
        File(root, id).deleteRecursively()
        save(data.copy(mods = data.mods.filterNot { it.id == id }))
    }

    private fun edit(id: String, change: (ModRecord, ModManifest) -> ModRecord) {
        val manifest = snapshot.value.mods.firstOrNull { it.id == id }?.manifest ?: return
        save(data.copy(mods = data.mods.map { if (it.id == id) change(it, manifest) else it }))
    }

    private fun save(updated: ModsData) {
        data = updated
        snapshot.value = build(updated)
        prefs.edit().putString(KEY, json.encodeToString(updated)).apply()
    }

    private fun build(source: ModsData): ModsSnapshot =
        ModsSnapshot(source.globalEnabled, source.mods.mapNotNull(::load))

    private fun load(record: ModRecord): InstalledMod? {
        val manifest = manifests.getOrPut("${record.id}/${record.version}") { readManifest(record) } ?: return null
        val stored = runCatching { TrustLevel.valueOf(record.trust) }.getOrDefault(TrustLevel.LOCAL)
        return InstalledMod(
            manifest = manifest,
            trust = ModTrust.effective(stored),
            enabled = record.enabled,
            granted = ModGrants.sanitize(manifest, record.granted.toSet()),
            settings = record.settings,
        )
    }

    private fun readManifest(record: ModRecord): ModManifest? {
        if (!ModValidator.ID.matches(record.id) || !ModValidator.VERSION.matches(record.version)) return null
        val file = File(File(File(root, record.id), record.version), ModManifest.FILE_NAME)
        val text = runCatching { file.takeIf { it.length() <= ModArchive.MAX_MANIFEST_BYTES }?.readText() }.getOrNull() ?: return null
        val manifest = ModManifest.parse(text).getOrNull() ?: return null
        return manifest.takeIf { it.id == record.id && ModValidator.validate(it, appVersion).isEmpty() }
    }

    private fun loadData(): ModsData {
        val raw = prefs.getString(KEY, null) ?: return ModsData()
        return runCatching { json.decodeFromString<ModsData>(raw) }.getOrElse {
            prefs.edit().putString("${KEY}_bak", raw).apply()
            ModsData()
        }
    }

    private companion object {
        const val FILE = "zafiro_mods"
        const val KEY = "data"

        fun open(context: Context): SharedPreferences = EncryptedSharedPreferences.create(
            context,
            FILE,
            MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }
}

fun installErrorMessage(error: Throwable): String =
    (error as? ModInstallException)?.message ?: tr("No se pudo instalar el mod.")
