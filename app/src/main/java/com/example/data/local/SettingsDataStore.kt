package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "blast_spam_prefs")

enum class AppLanguage(val code: String) {
    SYSTEM("system"),
    ARABIC("ar"),
    ENGLISH("en"),
}

data class BlastSettings(
    val notificationsEnabled: Boolean = true,
    val showMessagePreview: Boolean = true,
    val customRelayUrl: String = "",
    val language: AppLanguage = AppLanguage.SYSTEM,
)

class SettingsDataStore(private val context: Context) {
    private object Keys {
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val SHOW_MESSAGE_PREVIEW = booleanPreferencesKey("show_message_preview")
        val CUSTOM_RELAY_URL = stringPreferencesKey("custom_relay_url")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
    }

    val settings: Flow<BlastSettings> = context.dataStore.data.map { prefs ->
        BlastSettings(
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            showMessagePreview = prefs[Keys.SHOW_MESSAGE_PREVIEW] ?: true,
            customRelayUrl = prefs[Keys.CUSTOM_RELAY_URL].orEmpty(),
            language = AppLanguage.entries.firstOrNull {
                it.code == prefs[Keys.APP_LANGUAGE]
            } ?: AppLanguage.SYSTEM,
        )
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun setShowMessagePreview(show: Boolean) {
        context.dataStore.edit { it[Keys.SHOW_MESSAGE_PREVIEW] = show }
    }

    suspend fun setCustomRelayUrl(url: String) {
        context.dataStore.edit { it[Keys.CUSTOM_RELAY_URL] = url.trim() }
    }

    suspend fun setAppLanguage(language: AppLanguage) {
        context.dataStore.edit { it[Keys.APP_LANGUAGE] = language.code }
    }
}
