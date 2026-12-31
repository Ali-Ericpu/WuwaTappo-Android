package com.rainccup.wuwatappo.core.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.rainccup.wuwatappo.core.diagnostics.AppLog
import com.rainccup.wuwatappo.core.diagnostics.Telemetry
import com.rainccup.wuwatappo.core.model.LootRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * 保存开箱或合成获得的物品，供背包页的「掉落记录」查看。
 *
 * 记录独立存放在 `filesDir/loot_history.json`，不再与设置/会话共用 DataStore 文件，
 * 也不限制条数。写入时先写临时文件再原子替换，避免进程被杀导致文件损坏。
 * 旧版本保存在 DataStore `loot_history` key 中的记录会在首次读取时迁移过来，
 * 迁移成功后删除旧 key。
 */
class LootHistoryRepository(
    private val file: File,
    private val json: Json,
    private val legacy: LegacySource? = null,
) {
    constructor(
        context: Context,
        dataStore: DataStore<Preferences>,
        json: Json,
    ) : this(
        file = File(context.filesDir, FILE_NAME),
        json = json,
        legacy = LegacySource(
            read = { dataStore.data.first()[PrefKeys.lootHistory] },
            clear = { dataStore.edit { it.remove(PrefKeys.lootHistory) } },
        ),
    )

    private val mutex = Mutex()
    private val _records = MutableStateFlow<List<LootRecord>>(emptyList())
    private var loaded = false

    /** 每次订阅先加载磁盘内容（只加载一次），随后跟随内存中的最新列表。 */
    val records: Flow<List<LootRecord>> = flow {
        mutex.withLock { ensureLoadedLocked() }
        emitAll(_records)
    }

    suspend fun add(record: LootRecord) {
        mutex.withLock {
            ensureLoadedLocked()
            val next = listOf(record) + _records.value
            runCatching {
                withContext(Dispatchers.IO) { persistFile(next) }
            }.onFailure {
                AppLog.w(TAG, "persist loot history failed", it)
            }
            _records.value = next
        }
        Telemetry.event(
            "loot.recorded",
            "type" to record.assetType,
            "rarity" to record.rarity,
            "source" to record.source.name,
        )
    }

    suspend fun clear() {
        mutex.withLock {
            ensureLoadedLocked()
            runCatching {
                withContext(Dispatchers.IO) { persistFile(emptyList()) }
            }.onFailure {
                AppLog.w(TAG, "clear loot history file failed", it)
            }
            _records.value = emptyList()
            runCatching { legacy?.clear?.invoke() }
        }
        Telemetry.event("loot.cleared")
    }

    /** 调用方必须已持有 [mutex]。 */
    private suspend fun ensureLoadedLocked() {
        if (loaded) return
        val restored = withContext(Dispatchers.IO) {
            readFromFile() ?: run {
                val legacyRecords = readLegacy()
                val persisted = legacyRecords != null && runCatching {
                    persistFile(legacyRecords)
                }.onFailure {
                    AppLog.w(TAG, "migrate loot history failed", it)
                }.isSuccess
                if (persisted) {
                    runCatching { legacy?.clear?.invoke() }
                        .onFailure { AppLog.w(TAG, "clear legacy loot history failed", it) }
                }
                legacyRecords.orEmpty()
            }
        }
        _records.value = restored
        loaded = true
    }

    private suspend fun readLegacy(): List<LootRecord>? {
        val source = legacy ?: return null
        val raw = runCatching { source.read() }.getOrElse {
            AppLog.w(TAG, "read legacy loot history failed", it)
            return null
        }
        if (raw.isNullOrBlank()) return emptyList()
        return decode(raw)
    }

    /** 文件存在时直接读取；旧版 DataStore 迁移仅在文件缺失时执行。 */
    private fun readFromFile(): List<LootRecord>? {
        if (!file.exists()) return null
        val text = runCatching { file.readText() }.getOrElse {
            AppLog.w(TAG, "read loot history file failed", it)
            return emptyList()
        }
        return decode(text)
    }

    private fun decode(raw: String): List<LootRecord> {
        if (raw.isBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<LootRecord>>(raw) }
            .getOrElse {
                AppLog.w(TAG, "decode loot history failed", it)
                emptyList()
            }
    }

    private fun persistFile(records: List<LootRecord>) {
        val text = json.encodeToString(records)
        val parent = file.parentFile
        parent?.mkdirs()
        val temp = File(parent, "${file.name}.tmp")
        temp.writeText(text)
        try {
            try {
                Files.move(
                    temp.toPath(),
                    file.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
            } catch (_: IOException) {
                Files.move(
                    temp.toPath(),
                    file.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                )
            }
        } catch (error: Exception) {
            temp.delete()
            throw error
        }
    }

    data class LegacySource(
        val read: suspend () -> String?,
        val clear: suspend () -> Unit,
    )

    private companion object {
        const val TAG = "LootHistory"
        const val FILE_NAME = "loot_history.json"
    }
}
