package com.dremarc.zafiro.data.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.security.SecureRandom

/**
 * Clave del puente con Claude Code (zafiro://) y su interruptor, en EncryptedSharedPreferences
 * como el resto de secretos. Nace apagado; la clave se genera en el teléfono y nunca viaja en el código.
 */
class BridgeTokenStore private constructor(context: Context) {

    private val prefs: SharedPreferences = open(context)

    var enabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, false)
        set(value) {
            prefs.edit().putBoolean(KEY_ENABLED, value).apply()
            if (value) token()
        }

    /** Clave actual; se crea la primera vez que se pide. */
    @Synchronized
    fun token(): String =
        prefs.getString(KEY_TOKEN, null)?.takeIf { it.isNotBlank() } ?: regenerate()

    /** Cambia la clave: la que tenga configurada el servidor MCP deja de valer. */
    @Synchronized
    fun regenerate(): String = generate(SecureRandom()).also { prefs.edit().putString(KEY_TOKEN, it).apply() }

    companion object {
        private const val FILE_NAME = "zafiro_bridge_prefs"
        private const val KEY_TOKEN = "bridge_token"
        private const val KEY_ENABLED = "bridge_enabled"
        private const val TOKEN_BYTES = 24

        @Volatile private var instance: BridgeTokenStore? = null

        fun get(context: Context): BridgeTokenStore =
            instance ?: synchronized(this) {
                instance ?: BridgeTokenStore(context.applicationContext).also { instance = it }
            }

        /** 24 bytes aleatorios en hexadecimal (48 caracteres, seguros dentro de un enlace). */
        internal fun generate(random: SecureRandom): String {
            val bytes = ByteArray(TOKEN_BYTES).also(random::nextBytes)
            return bytes.joinToString("") { "%02x".format(it) }
        }

        private fun open(context: Context): SharedPreferences = try {
            create(context)
        } catch (e: Exception) {
            context.deleteSharedPreferences(FILE_NAME)
            create(context)
        }

        private fun create(context: Context): SharedPreferences {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            return EncryptedSharedPreferences.create(
                context,
                FILE_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            )
        }
    }
}
