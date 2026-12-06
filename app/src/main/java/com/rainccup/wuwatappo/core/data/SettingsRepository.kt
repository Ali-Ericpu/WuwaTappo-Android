package com.rainccup.wuwatappo.core.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class SettingsRepository(private val dataStore: DataStore<Preferences>) {

    val darkTheme: Flow<Boolean> = dataStore.data.map { it[PrefKeys.darkTheme] ?: false }

    val autoClaim: Flow<Boolean> = dataStore.data.map { it[PrefKeys.autoClaim] ?: false }

    val overlayEnabled: Flow<Boolean> = dataStore.data.map { it[PrefKeys.overlayEnabled] ?: false }

    val randomCharacter: Flow<Boolean> = dataStore.data.map { it[PrefKeys.randomCharacter] ?: false }

    val randomAccessory: Flow<Boolean> = dataStore.data.map { it[PrefKeys.randomAccessory] ?: false }

    val randomScope: Flow<String> = dataStore.data.map { it[PrefKeys.randomScope] ?: SCOPE_BAG }

    val alwaysShowChest: Flow<Boolean> = dataStore.data.map { it[PrefKeys.alwaysShowChest] ?: false }

    val showClickCount: Flow<Boolean> = dataStore.data.map { it[PrefKeys.showClickCount] ?: true }

    suspend fun setDarkTheme(enabled: Boolean) {
        dataStore.edit { it[PrefKeys.darkTheme] = enabled }
    }

    suspend fun setAutoClaim(enabled: Boolean) {
        dataStore.edit { it[PrefKeys.autoClaim] = enabled }
    }

    suspend fun setOverlayEnabled(enabled: Boolean) {
        dataStore.edit { it[PrefKeys.overlayEnabled] = enabled }
    }

    suspend fun setRandomCharacter(enabled: Boolean) {
        dataStore.edit { it[PrefKeys.randomCharacter] = enabled }
    }

    suspend fun setRandomAccessory(enabled: Boolean) {
        dataStore.edit { it[PrefKeys.randomAccessory] = enabled }
    }

    suspend fun setRandomScope(scope: String) {
        dataStore.edit { it[PrefKeys.randomScope] = scope }
    }

    suspend fun setAlwaysShowChest(enabled: Boolean) {
        dataStore.edit { it[PrefKeys.alwaysShowChest] = enabled }
    }

    suspend fun setShowClickCount(enabled: Boolean) {
        dataStore.edit { it[PrefKeys.showClickCount] = enabled }
    }

    companion object {
        const val SCOPE_BAG = "bag"
        const val SCOPE_PRESETS = "presets"
    }
}
