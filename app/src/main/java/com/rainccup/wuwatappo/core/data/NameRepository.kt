package com.rainccup.wuwatappo.core.data

import android.content.Context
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
    }

    suspend fun ensure(host: String, assetsJsonTs: Long) = withContext(Dispatchers.IO) {
        val cachedTs = cache.dictTs()
        val fresh = characters.isNotEmpty() && cachedTs == assetsJsonTs
        if (fresh) return@withContext
        val base = host.trimEnd('/')
        val text = download("$base/app/dict/zh.json?t=${assetsJsonTs / 1000}")
            ?: download("$base/app/dict/zh.json")
            ?: cacheFile.takeIf { it.exists() }?.readText()
        if (text != null) {
            parse(text)
            runCatching { cacheFile.writeText(text) }
            cache.setDictTs(assetsJsonTs)
        }
    }

    fun bagName(item: BagItem): String? = when {
        item.assetType.startsWith("character") -> characters[item.roleId]
        item.assetType.startsWith("accessory") -> accessories[item.assetCode]
        item.assetType.startsWith("emote") -> emoteName(item.assetCode, item.assetName)
        else -> null
    }

    fun atlasName(item: AtlasItem): String? = when {
        item.assetType.startsWith("character") -> characters[roleFromName(item.assetName)]
        item.assetType.startsWith("accessory") -> accessories[item.assetCode]
        item.assetType.startsWith("emote") -> emoteName(item.assetCode, item.assetName)
        else -> null
    }

    fun presetName(characterName: String?): String? = characters[roleFromName(characterName)]

    fun characterNameForRole(role: String?): String? = role?.let { characters[it] }

    fun accessoryName(assetName: String?): String? {
        val key = assetName.orEmpty().substringBeforeLast('.').removePrefix("accessory_")
        return accessories[key]
    }

    fun rewardName(assetType: String, assetName: String?): String? = when {
        assetType.startsWith("character") -> characters[roleFromName(assetName)]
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

    private fun roleFromName(name: String?): String? =
        ROLE_REGEX.find(name.orEmpty())?.groupValues?.getOrNull(1)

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
        val ROLE_REGEX = Regex("role_(\\d{4})_")
    }
}
