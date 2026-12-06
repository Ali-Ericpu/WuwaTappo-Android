package com.rainccup.wuwatappo.core.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class SettingsRepository(private val dataStore: DataStore<Preferences>) {

    val darkTheme: Flow<Boolean> = dataStore.data.map { it[PrefKeys.darkTheme] ?: false }

    val autoClaim: Flow<Boolean> = dataStore.data.map { it[PrefKeys.autoClaim] ?: false }

    suspend fun setDarkTheme(enabled: Boolean) {
        dataStore.edit { it[PrefKeys.darkTheme] = enabled }
    }

    suspend fun setAutoClaim(enabled: Boolean) {
        dataStore.edit { it[PrefKeys.autoClaim] = enabled }
    }
}
