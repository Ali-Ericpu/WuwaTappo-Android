package com.rainccup.wuwatappo.core.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.rainccup.wuwatappo.core.model.Appearance
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class AppearanceRepository(private val dataStore: DataStore<Preferences>) {

    fun appearance(userId: Long): Flow<Appearance?> = dataStore.data.map { prefs ->
        val characterId = prefs[PrefKeys.appearanceCharacterId(userId)] ?: 0L
        val accessoryId = prefs[PrefKeys.appearanceAccessoryId(userId)] ?: 0L
        if (characterId == 0L && accessoryId == 0L) {
            null
        } else {
            Appearance(
                characterId = characterId,
                characterName = prefs[PrefKeys.appearanceCharacterName(userId)].orEmpty(),
                accessoryId = accessoryId,
                accessoryName = prefs[PrefKeys.appearanceAccessoryName(userId)].orEmpty(),
                emoteIds = prefs[PrefKeys.appearanceEmotes(userId)]
                    ?.split(',')
                    ?.mapNotNull { it.toLongOrNull() }
                    ?: emptyList(),
            )
        }
    }

    suspend fun save(userId: Long, appearance: Appearance?) {
        dataStore.edit { prefs ->
            if (appearance == null) {
                prefs.remove(PrefKeys.appearanceCharacterId(userId))
                prefs.remove(PrefKeys.appearanceCharacterName(userId))
                prefs.remove(PrefKeys.appearanceAccessoryId(userId))
                prefs.remove(PrefKeys.appearanceAccessoryName(userId))
                prefs.remove(PrefKeys.appearanceEmotes(userId))
            } else {
                prefs[PrefKeys.appearanceCharacterId(userId)] = appearance.characterId
                prefs[PrefKeys.appearanceCharacterName(userId)] = appearance.characterName
                prefs[PrefKeys.appearanceAccessoryId(userId)] = appearance.accessoryId
                prefs[PrefKeys.appearanceAccessoryName(userId)] = appearance.accessoryName
                prefs[PrefKeys.appearanceEmotes(userId)] = appearance.emoteIds.joinToString(",")
            }
        }
    }
}
