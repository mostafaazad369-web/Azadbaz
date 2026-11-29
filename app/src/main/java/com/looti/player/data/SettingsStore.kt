package com.looti.player.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "looti_settings")

class SettingsStore(private val context: Context) {
    private val ageConfirmedKey = booleanPreferencesKey("age_confirmed")
    private val adminPinHashKey = stringPreferencesKey("admin_pin_hash")

    val ageConfirmed: Flow<Boolean> = context.settingsDataStore.data.map { preferences ->
        preferences[ageConfirmedKey] ?: false
    }

    suspend fun setAgeConfirmed(confirmed: Boolean) {
        context.settingsDataStore.edit { it[ageConfirmedKey] = confirmed }
    }

    /**
     * Stores only a precomputed password hash, never a plaintext PIN.
     * Production setup must use a per-install random salt and a slow KDF
     * such as PBKDF2 or scrypt before persisting the value.
     */
    suspend fun saveAdminPinHash(encodedHash: String) {
        require(encodedHash.isNotBlank())
        context.settingsDataStore.edit { it[adminPinHashKey] = encodedHash }
    }

    val hasAdminPin: Flow<Boolean> = context.settingsDataStore.data.map { preferences ->
        !preferences[adminPinHashKey].isNullOrBlank()
    }
}
