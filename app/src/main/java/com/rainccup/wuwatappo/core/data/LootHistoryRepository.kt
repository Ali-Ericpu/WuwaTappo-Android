package com.rainccup.wuwatappo.core.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.rainccup.wuwatappo.core.diagnostics.AppLog
import com.rainccup.wuwatappo.core.diagnostics.Telemetry
import com.rainccup.wuwatappo.core.model.LootRecord
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * 保存最近开箱或合成获得的物品，供背包页的「掉落记录」查看。
 *
 * 使用 DataStore 单 key 存 JSON，避免为少量记录引入 Room；最多保留 100 条。
 */
class LootHistoryRepository(
    private val dataStore: DataStore<Preferences>,
    private val json: Json,
) {
    val records: Flow<List<LootRecord>> = dataStore.data.map { preferences ->
        val raw = preferences[PrefKeys.lootHistory].orEmpty()
        if (raw.isBlank()) return@map emptyList()
        runCatching { json.decodeFromString<List<LootRecord>>(raw) }
            .getOrElse {
                AppLog.w(TAG, "decode loot history failed", it)
                emptyList()
            }
    }

    suspend fun add(record: LootRecord) {
        dataStore.edit { preferences ->
            val old = preferences[PrefKeys.lootHistory].orEmpty()
            val current = runCatching { json.decodeFromString<List<LootRecord>>(old) }
                .getOrDefault(emptyList())
            val next = (listOf(record) + current).take(MAX_RECORDS)
            preferences[PrefKeys.lootHistory] = json.encodeToString(next)
        }
        Telemetry.event(
            "loot.recorded",
            "type" to record.assetType,
            "rarity" to record.rarity,
            "source" to record.source.name,
        )
    }

    suspend fun clear() {
        dataStore.edit { it.remove(PrefKeys.lootHistory) }
        Telemetry.event("loot.cleared")
    }

    private companion object {
        const val TAG = "LootHistory"
        const val MAX_RECORDS = 100
    }
}