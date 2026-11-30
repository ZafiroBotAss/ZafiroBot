package com.dremarc.zafiro.data.extensions

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

interface ExtensionsRepository {
    val data: StateFlow<ExtensionsData>
    fun update(change: (ExtensionsData) -> ExtensionsData)
}

/** Cifrado: guarda tokens de los servidores MCP. No entra en la copia de seguridad. */
class ExtensionsStore(context: Context) : ExtensionsRepository {
    // Si el Keystore falla o el archivo está dañado, se empieza de cero en vez de cerrar la app.
    private val prefs: SharedPreferences = try {
        open(context)
    } catch (e: Exception) {
        context.deleteSharedPreferences(FILE)
        open(context)
    }
    private val json = Json { ignoreUnknownKeys = true }
    private val state = MutableStateFlow(load())
    override val data: StateFlow<ExtensionsData> = state.asStateFlow()

    @Synchronized
    override fun update(change: (ExtensionsData) -> ExtensionsData) {
        val updated = change(state.value)
        state.value = updated
        prefs.edit().putString(KEY, json.encodeToString(updated)).apply()
    }

    private fun load(): ExtensionsData {
        val raw = prefs.getString(KEY, null) ?: return ExtensionsData()
        return runCatching { json.decodeFromString<ExtensionsData>(raw) }.getOrElse {
            // Se aparta lo ilegible para que el próximo guardado no lo pierda.
            prefs.edit().putString("${KEY}_bak", raw).apply()
            ExtensionsData()
        }
    }

    private companion object {
        const val FILE = "zafiro_extensions"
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
