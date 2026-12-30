package com.rainccup.wuwatappo.core.data

import android.content.Context
import com.rainccup.wuwatappo.core.diagnostics.AppLog
import com.rainccup.wuwatappo.core.diagnostics.Telemetry
import com.rainccup.wuwatappo.core.model.AtlasItem
import com.rainccup.wuwatappo.core.model.BagItem
import com.rainccup.wuwatappo.core.network.NetworkModule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File

/**
 * 中文名称字典。
 *
 * 素材接口只返回文件名/assetCode，界面展示的中文名从 `dict_zh.json` 查询：
 * 角色按 roleId、配饰/表情按 assetCode 或文件名匹配。字典优先读缓存，缺失时下载。
 */
class NameRepository(
    private val context: Context,
    private val client: OkHttpClient,
    private val json: Json,
    private val cache: CacheRepository,
) {
    private var characters: Map<String, String> = emptyMap()
    private var accessories: Map<String, String> = emptyMap()
    private var emotes: Map<String, String> = emptyMap()

    private val cacheFile: File get() = File(context.filesDir, "dict_zh.json")

    fun loadFromDisk() {
        if (characters.isNotEmpty() || !cacheFile.exists()) return
        runCatching { parse(cacheFile.readText()) }
        AppLog.d(TAG, "name dictionary loaded from cache")
    }

    suspend fun ensure(host: String, assetsJsonTs: Long) = withContext(Dispatchers.IO) {
        val cachedTs = cache.dictTs()
        val fresh = characters.isNotEmpty() && cachedTs == assetsJsonTs
        if (fresh) {
            AppLog.d(TAG, "name dictionary cache hit, ts=$assetsJsonTs")
            return@withContext
        }
        val base = host.trimEnd('/')
        val text = download("$base/app/dict/zh.json?t=${assetsJsonTs / 1000}")
            ?: download("$base/app/dict/zh.json")
            ?: cacheFile.takeIf { it.exists() }?.readText()
        if (text != null) {
            parse(text)
            runCatching { cacheFile.writeText(text) }
            cache.setDictTs(assetsJsonTs)
            AppLog.i(TAG, "name dictionary updated, characters=${characters.size}")
            Telemetry.event("names.updated", "characters" to characters.size)
        } else {
            AppLog.w(TAG, "name dictionary unavailable, keeping cached data")
        }
    }

    fun bagName(item: BagItem): String? = when {
        item.assetType.startsWith("character") ->
            resolveCharacterNameFromDict(characters, item.assetName, item.roleId)
        item.assetType.startsWith("accessory") -> accessories[item.assetCode]
        item.assetType.startsWith("emote") -> emoteName(item.assetCode, item.assetName)
        else -> null
    }

    fun atlasName(item: AtlasItem): String? = when {
        item.assetType.startsWith("character") ->
            // 史诗稀有度角色在字典中有独立全名键，必须优先于 roleId 回退。
            resolveCharacterNameFromDict(characters, item.assetName)

        item.assetType.startsWith("accessory") -> accessories[item.assetCode]
        item.assetType.startsWith("emote") -> emoteName(item.assetCode, item.assetName)
        else -> null
    }

    fun presetName(characterName: String?): String? =
        resolveCharacterNameFromDict(characters, characterName)

    fun characterNameForRole(role: String?): String? = role?.let { characters[it] }

    fun accessoryName(assetName: String?): String? {
        val key = assetName.orEmpty().substringBeforeLast('.').removePrefix("accessory_")
        return accessories[key]
    }

    fun rewardName(assetType: String, assetName: String?): String? = when {
        assetType.startsWith("character") ->
            resolveCharacterNameFromDict(characters, assetName)
        assetType.startsWith("emote") -> emoteName("", assetName.orEmpty())
        assetType.startsWith("accessory") -> accessoryName(assetName)
        else -> null
    }

    private fun emoteName(code: String, fileName: String): String? {
        emotes[code]?.let { return it }
        emotes[fileName]?.let { return it }
        val key = fileName.substringBeforeLast('.').split('_').lastOrNull() ?: return null
        return emotes[key]
    }

    private fun download(url: String): String? = runCatching {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", NetworkModule.USER_AGENT)
            .build()
        client.newCall(request).execute().use { response ->
            if (response.isSuccessful) response.body.string() else null
        }
    }.getOrNull()

    private fun parse(text: String) {
        val root = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return
        characters = flatten(root["character"] as? JsonObject)
        accessories = flatten(root["accessory"] as? JsonObject)
        emotes = flatten(root["emote"] as? JsonObject)
    }

    private fun flatten(obj: JsonObject?): Map<String, String> {
        if (obj == null) return emptyMap()
        val result = HashMap<String, String>(obj.size)
        obj.forEach { [key, element] ->
            val value = runCatching { element.jsonPrimitive.content }.getOrNull()
            if (!value.isNullOrBlank()) result[key] = value
        }
        return result
    }

    private companion object {
        const val TAG = "NameRepository"
    }
}

/**
 * 角色名解析：字典中的完整资产名键（如 `role_1209_1007.png`）优先于 roleId 基础名。
 * 兼容调用方传入带/不带扩展名的资产名；都匹配不到时才按 4 位 roleId 回退。
 */
internal fun resolveCharacterNameFromDict(
    characters: Map<String, String>,
    assetName: String?,
    roleId: String? = null,
): String? {
    val name = assetName?.trim().orEmpty()
    if (name.isNotEmpty()) {
        val base = name.substringBeforeLast('.')
        characters[name]?.let { return it }
        characters[base]?.let { return it }
        characters["$base.png"]?.let { return it }
    }
    roleId?.trim()?.takeIf { it.isNotEmpty() }?.let { role ->
        characters[role]?.let { return it }
    }
    val role = ROLE_REGEX.find(name)?.groupValues?.getOrNull(1) ?: return null
    return characters[role]
}

private val ROLE_REGEX = Regex("role_(\\d{4})_")
