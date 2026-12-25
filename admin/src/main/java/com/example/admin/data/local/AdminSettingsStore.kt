package com.example.admin.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.adminDataStore by preferencesDataStore(name = "blast_admin_prefs")

enum class AdminLanguage(val code: String) {
    SYSTEM("system"),
    ARABIC("ar"),
    ENGLISH("en"),
}

data class AdminSettings(
    val customRelayUrl: String = "",
    val language: AdminLanguage = AdminLanguage.SYSTEM,
)

class AdminSettingsStore(private val context: Context) {
    private object Keys {
        val CUSTOM_RELAY_URL = stringPreferencesKey("custom_relay_url")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
    }

    val settings: Flow<AdminSettings> = context.adminDataStore.data.map { prefs ->
        AdminSettings(
            customRelayUrl = prefs[Keys.CUSTOM_RELAY_URL].orEmpty(),
            language = AdminLanguage.entries.firstOrNull {
                it.code == prefs[Keys.APP_LANGUAGE]
            } ?: AdminLanguage.SYSTEM,
        )
    }

    suspend fun setCustomRelayUrl(url: String) {
        context.adminDataStore.edit { it[Keys.CUSTOM_RELAY_URL] = url.trim() }
    }

    suspend fun setLanguage(language: AdminLanguage) {
        context.adminDataStore.edit { it[Keys.APP_LANGUAGE] = language.code }
    }
}
