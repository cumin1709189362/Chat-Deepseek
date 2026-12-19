package com.teosinte.chatdeepseek.data.settings

import android.content.Context
import androidx.datastore.core.IOException
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext

private val Context.settingsDataStore by preferencesDataStore(name = "chat_settings")

/**
 * 非敏感设置保存在 Preferences DataStore；API Key 由 [ApiKeyStore] 独立加密保存。
 * 两者合并为同一个 [AppSettings] 流，ViewModel 无需了解存储细节。
 */
class SettingsRepository(
    context: Context,
    private val apiKeyStore: ApiKeyStore = AndroidApiKeyStore(context),
) {
    private val appContext = context.applicationContext
    private val storedApiKey = MutableStateFlow(apiKeyStore.read())

    private val preferences: Flow<Preferences> = appContext.settingsDataStore.data
        .catch { error ->
            if (error is IOException) {
                emit(emptyPreferences())
            } else {
                throw error
            }
        }

    val settings: Flow<AppSettings> = combine(preferences, storedApiKey) { prefs, apiKey ->
        AppSettings(
            apiKey = apiKey,
            defaultPrompt = AppSettings.resolveDefaultPrompt(prefs[KEY_DEFAULT_PROMPT]),
            webSearchEnabled = prefs[KEY_WEB_SEARCH] ?: true,
            thinkingEnabled = prefs[KEY_THINKING] ?: false,
        )
    }.distinctUntilChanged()

    suspend fun saveApiKey(trimmedApiKey: String) {
        withContext(Dispatchers.IO) { apiKeyStore.save(trimmedApiKey) }
        storedApiKey.value = trimmedApiKey
    }

    suspend fun clearApiKey() {
        withContext(Dispatchers.IO) { apiKeyStore.clear() }
        storedApiKey.value = null
    }

    suspend fun saveDefaultPrompt(prompt: String) {
        appContext.settingsDataStore.edit { prefs ->
            prefs[KEY_DEFAULT_PROMPT] = prompt.trim()
        }
    }

    suspend fun setWebSearchEnabled(enabled: Boolean) {
        appContext.settingsDataStore.edit { prefs ->
            prefs[KEY_WEB_SEARCH] = enabled
        }
    }

    suspend fun setThinkingEnabled(enabled: Boolean) {
        appContext.settingsDataStore.edit { prefs ->
            prefs[KEY_THINKING] = enabled
        }
    }

    private companion object {
        val KEY_DEFAULT_PROMPT = stringPreferencesKey("default_prompt")
        val KEY_WEB_SEARCH = booleanPreferencesKey("web_search_enabled")
        val KEY_THINKING = booleanPreferencesKey("thinking_enabled")
    }
}
