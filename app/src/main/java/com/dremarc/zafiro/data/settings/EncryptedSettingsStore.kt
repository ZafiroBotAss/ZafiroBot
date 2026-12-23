package com.dremarc.zafiro.data.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.domain.model.FreeProvider
import com.dremarc.zafiro.domain.model.FreeProviderSettings
import com.dremarc.zafiro.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/**
 * Settings persisted in EncryptedSharedPreferences (AES-256 GCM values, SIV keys).
 * The API key is never hardcoded: the user pastes it on the Settings screen.
 */
class EncryptedSettingsStore(context: Context) : SettingsRepository, VoiceKeyStore {

    private val prefs: SharedPreferences = openPrefs(context).also { migrateLegacy(context, it) }
    private val state = MutableStateFlow(read())

    override val settings: StateFlow<AppSettings> = state.asStateFlow()

    override var elevenLabsKey: String
        get() = prefs.getString(KEY_ELEVENLABS, null).orEmpty()
        set(value) = prefs.edit().putString(KEY_ELEVENLABS, value.trim()).apply()

    override fun save(settings: AppSettings) {
        val editor = prefs.edit()
            .putString(KEY_API_KEY, settings.apiKey.trim())
            .putString(KEY_MODEL, settings.model.trim())
            .putString(KEY_SYSTEM_PROMPT, settings.systemPrompt)
            .putBoolean(KEY_WEB_SEARCH, settings.webSearchEnabled)
            .putBoolean(KEY_GOOGLE, settings.googleEnabled)
            .putBoolean(KEY_DARK_THEME, settings.darkTheme)
            .putBoolean(KEY_FREE_AI, settings.freeAiEnabled)
            .putBoolean(KEY_TERMINAL_KEYS, settings.terminalKeys)
            .putString(KEY_CUSTOM_PROVIDERS, CustomProvidersCodec.encode(settings.customProviders))
            .putString(KEY_ENGINE, settings.engine)
            .putBoolean(KEY_EXTENSIONS, settings.extensionsEnabled)
            .putString(KEY_TELEGRAM_TOKEN, settings.telegramToken.trim())
            .putString(KEY_TELEGRAM_CHAT, settings.telegramChatId.trim())
            .putString(KEY_TELEGRAM_CONTACTS, settings.telegramContacts)
        for (provider in FreeProvider.values()) {
            val free = settings.freeAi[provider] ?: FreeProviderSettings()
            editor.putString(freeKeyName(provider), FreeKeysCodec.encode(free.apiKeys))
                .putString(freeModelName(provider), free.model.trim())
        }
        editor.apply()
        state.value = settings
    }

    private fun read(): AppSettings = AppSettings(
        apiKey = prefs.getString(KEY_API_KEY, null).orEmpty(),
        model = prefs.getString(KEY_MODEL, null)?.takeIf { it.isNotBlank() }
            ?: AppSettings.DEFAULT_MODEL,
        systemPrompt = prefs.getString(KEY_SYSTEM_PROMPT, null)
            ?.replace("Eres Z4firo,", "Eres Zafiro,")
            ?: AppSettings.DEFAULT_SYSTEM_PROMPT,
        webSearchEnabled = prefs.getBoolean(KEY_WEB_SEARCH, false),
        googleEnabled = prefs.getBoolean(KEY_GOOGLE, false),
        freeAiEnabled = prefs.getBoolean(KEY_FREE_AI, false),
        freeAi = FreeProvider.values().associateWith { provider ->
            FreeProviderSettings(
                apiKeys = FreeKeysCodec.decode(prefs.getString(freeKeyName(provider), null)),
                model = prefs.getString(freeModelName(provider), null).orEmpty(),
            )
        },
        customProviders = CustomProvidersCodec.decode(prefs.getString(KEY_CUSTOM_PROVIDERS, null)),
        darkTheme = prefs.getBoolean(KEY_DARK_THEME, false),
        terminalKeys = prefs.getBoolean(KEY_TERMINAL_KEYS, false),
        engine = prefs.getString(KEY_ENGINE, null).orEmpty(),
        extensionsEnabled = prefs.getBoolean(KEY_EXTENSIONS, false),
        telegramToken = prefs.getString(KEY_TELEGRAM_TOKEN, null).orEmpty(),
        telegramChatId = prefs.getString(KEY_TELEGRAM_CHAT, null).orEmpty(),
        telegramContacts = prefs.getString(KEY_TELEGRAM_CONTACTS, null).orEmpty(),
    )

    private companion object {
        const val FILE_NAME = "zafiro_secure_prefs"
        /** Nombre usado antes de la 1.7.0; solo para migrar. */
        val LEGACY_FILE_NAME = "gro" + "kbot_secure_prefs"
        const val KEY_API_KEY = "anthropic_api_key"
        const val KEY_ELEVENLABS = "elevenlabs_api_key"
        const val KEY_MODEL = "model_id"
        const val KEY_SYSTEM_PROMPT = "system_prompt"
        const val KEY_WEB_SEARCH = "web_search_enabled"
        const val KEY_GOOGLE = "google_connectors"
        /** Clave nueva con la 1.23: el oscuro anterior era el valor por defecto, y Arena claro pasa a serlo para todos. */
        const val KEY_DARK_THEME = "dark_theme_arena"
        const val KEY_FREE_AI = "free_ai_enabled"
        const val KEY_TERMINAL_KEYS = "terminal_keys"
        const val KEY_ENGINE = "chat_engine"
        const val KEY_CUSTOM_PROVIDERS = "custom_providers"
        const val KEY_EXTENSIONS = "extensions_enabled"
        const val KEY_TELEGRAM_TOKEN = "telegram_bot_token"
        const val KEY_TELEGRAM_CHAT = "telegram_default_chat"
        const val KEY_TELEGRAM_CONTACTS = "telegram_contacts"

        fun freeKeyName(provider: FreeProvider): String = "free_${provider.name.lowercase()}_key"

        fun freeModelName(provider: FreeProvider): String = "free_${provider.name.lowercase()}_model"

        /**
         * Keystore can fail on some devices (corrupted key or file). In that case the
         * encrypted file is discarded and recreated; the user simply re-enters the key.
         */
        fun openPrefs(context: Context): SharedPreferences = try {
            createEncrypted(context, FILE_NAME)
        } catch (e: Exception) {
            context.deleteSharedPreferences(FILE_NAME)
            createEncrypted(context, FILE_NAME)
        }

        /** Copia los ajustes y claves guardados antes de la 1.7.0 y borra el fichero antiguo. */
        fun migrateLegacy(context: Context, target: SharedPreferences) {
            val legacy = File(context.applicationInfo.dataDir, "shared_prefs/$LEGACY_FILE_NAME.xml")
            if (!legacy.exists()) return
            // Si falla, el fichero antiguo se queda y se reintenta en la próxima apertura.
            runCatching {
                if (target.all.isEmpty()) {
                    val editor = target.edit()
                    createEncrypted(context, LEGACY_FILE_NAME).all.forEach { (key, value) ->
                        when (value) {
                            is String -> editor.putString(key, value)
                            is Boolean -> editor.putBoolean(key, value)
                        }
                    }
                    check(editor.commit())
                }
                context.deleteSharedPreferences(LEGACY_FILE_NAME)
            }
        }

        fun createEncrypted(context: Context, name: String): SharedPreferences {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            return EncryptedSharedPreferences.create(
                context,
                name,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            )
        }
    }
}
