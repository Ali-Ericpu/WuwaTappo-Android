package com.rainccup.wuwatappo.core.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.first

/**
 * 素材/名称字典的版本标记，用于判断服务端 JSON 是否需要重新下载。
 */
class CacheRepository(private val dataStore: DataStore<Preferences>) {

    suspend fun assetsTs(): Long = dataStore.data.first()[PrefKeys.assetsTs] ?: 0L

    suspend fun setAssetsTs(value: Long) {
        dataStore.edit { it[PrefKeys.assetsTs] = value }
    }

    suspend fun dictTs(): Long = dataStore.data.first()[PrefKeys.dictTs] ?: 0L

    suspend fun setDictTs(value: Long) {
        dataStore.edit { it[PrefKeys.dictTs] = value }
    }
}