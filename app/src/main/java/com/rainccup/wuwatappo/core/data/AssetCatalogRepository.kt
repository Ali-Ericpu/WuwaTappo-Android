package com.rainccup.wuwatappo.core.data

import android.content.Context
import com.rainccup.wuwatappo.core.diagnostics.AppLog
import com.rainccup.wuwatappo.core.diagnostics.Telemetry
import com.rainccup.wuwatappo.core.model.ArtLayer
import com.rainccup.wuwatappo.core.model.AtlasItem
import com.rainccup.wuwatappo.core.model.BagItem
import com.rainccup.wuwatappo.core.model.CharacterArt
import com.rainccup.wuwatappo.core.model.CharacterFrame
import com.rainccup.wuwatappo.core.network.NetworkModule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File

/**
 * 角色/配饰/表情素材目录。
 *
 * 数据来自 APK 内置的 `appearance_asset.json` 与服务端同名文件，内存里按名称和
 * assetId 建立多张索引，供背包、图鉴、换装、悬浮窗复用。服务端版本通过
 * [CacheRepository.assetsTs] 判断是否需要重新下载。
 */
class AssetCatalogRepository(
    private val context: Context,
    private val client: OkHttpClient,
    private val json: Json,
    private val cache: CacheRepository,
) {
    private var characters: Map<String, CharacterArt> = emptyMap()
    private var charactersById: Map<Long, CharacterArt> = emptyMap()
    private var accessories: Map<String, ArtLayer> = emptyMap()
    private var accessoriesById: Map<Long, ArtLayer> = emptyMap()
    private var thumbs: Map<String, String> = emptyMap()
    private var thumbsById: Map<Long, String> = emptyMap()
    private var emoteAtlasById: Map<Long, String> = emptyMap()
    private var roleFallbacks: Map<String, String> = emptyMap()
    private var bundledLoaded = false
    private var loaded = false

    private val cacheFile: File get() = File(context.filesDir, "appearance_asset.json")

    fun loadFromDisk() {
        if (loaded) return
        loadBundled()
        if (cacheFile.exists()) {
            runCatching { parse(cacheFile.readText(), merge = true) }
        }
        loaded = true
    }

    private fun loadBundled() {
        if (bundledLoaded) return
        bundledLoaded = true
        runCatching {
            context.assets.open("appearance_asset.json").bufferedReader().use { reader ->
                parse(reader.readText(), merge = false)
            }
            AppLog.i(TAG, "bundled catalog loaded: ${charactersById.size} characters")
        }.onFailure { AppLog.e(TAG, "bundled catalog load failed", it) }
    }

    suspend fun ensure(host: String, assetsJsonTs: Long) = withContext(Dispatchers.IO) {
        loadBundled()
        val cachedTs = cache.assetsTs()
        val fresh = charactersById.isNotEmpty() && cachedTs == assetsJsonTs
        if (fresh) {
            AppLog.d(TAG, "catalog cache hit, ts=$assetsJsonTs")
            return@withContext
        }
        val base = host.trimEnd('/')
        val text = download("$base/appearance_asset.json?ts=$assetsJsonTs")
            ?: download("$base/appearance_asset.json")
            ?: cacheFile.takeIf { it.exists() }?.readText()
        if (text != null) {
            parse(text, merge = true)
            runCatching { cacheFile.writeText(text) }
            cache.setAssetsTs(assetsJsonTs)
            AppLog.i(TAG, "remote catalog merged: ${charactersById.size} characters")
            Telemetry.event("catalog.updated", "ts" to assetsJsonTs, "characters" to charactersById.size)
        } else {
            AppLog.w(TAG, "remote catalog unavailable, keeping bundled data")
        }
    }

    fun thumbUrl(name: String?): String? {
        if (name.isNullOrBlank()) return null
        return thumbs[name.lowercase()]
    }

    fun bagImageUrl(item: BagItem): String? =
        thumbsById[item.assetId] ?: thumbUrl(item.assetName)

    fun atlasImageUrl(item: AtlasItem): String? =
        thumbsById[item.assetId] ?: thumbUrl(item.assetName)

    fun rewardImageUrl(assetId: Long, name: String?): String? =
        thumbsById[assetId] ?: thumbUrl(name)

    /** 表情弹幕使用 emote_atlas 素材；服务端的 emote 与 emote_atlas 通过 height_light_id 关联。 */
    fun emoteAtlasImageUrl(assetId: Long): String? = emoteAtlasById[assetId]

    fun characterArt(id: Long?, name: String? = null): CharacterArt? =
        id?.let { charactersById[it] } ?: name?.let { characters[it.lowercase()] }

    fun accessoryArt(id: Long?, name: String? = null): ArtLayer? =
        id?.let { accessoriesById[it] } ?: name?.let { accessories[it.lowercase()] }

    fun characterFallback(name: String?): String? {
        val role = ROLE_REGEX.find(name.orEmpty())?.groupValues?.getOrNull(1) ?: return null
        return roleFallbacks[role]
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

    private fun parse(text: String, merge: Boolean) {
        val root = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return
        val characterMap = if (merge) HashMap(characters) else HashMap()
        val characterIdMap = if (merge) HashMap(charactersById) else HashMap()
        val accessoryMap = if (merge) HashMap(accessories) else HashMap()
        val accessoryIdMap = if (merge) HashMap(accessoriesById) else HashMap()
        val thumbMap = if (merge) HashMap(thumbs) else HashMap()
        val thumbIdMap = if (merge) HashMap(thumbsById) else HashMap()
        val emoteAtlasMap = if (merge) HashMap(emoteAtlasById) else HashMap()

        root["character_skin"]?.jsonObject?.forEach { [assetId, element] ->
            val entry = element as? JsonObject ?: return@forEach
            val full = layer(entry)
            val body1 = layer(entry["body1"] as? JsonObject)
            val head1 = layer(entry["head1"] as? JsonObject)
            val body2 = layer(entry["body2"] as? JsonObject)
            val head2 = layer(entry["head2"] as? JsonObject)
            val body3 = layer(entry["body3"] as? JsonObject)
            val head3 = layer(entry["head3"] as? JsonObject)
            val frames = buildList {
                if (body1 != null || head1 != null) add(CharacterFrame(body1, head1))
                if (body2 != null || head2 != null) add(CharacterFrame(body2, head2))
                if (body3 != null || head3 != null || head1 != null) {
                    add(CharacterFrame(body3, head3 ?: head1))
                }
            }
            val id = assetId.toLongOrNull()
            val name = fileName(full?.url)
            val art = CharacterArt(frames = frames, full = full)
            if (id != null) {
                characterIdMap.putIfAbsent(id, art)
                full?.url?.let { thumbIdMap.putIfAbsent(id, it) }
            }
            if (name != null) {
                characterMap.putIfAbsent(name, art)
                full?.url?.let { thumbMap.putIfAbsent(name, it) }
            }
        }

        root["accessory"]?.jsonObject?.forEach { [assetId, element] ->
            val entry = element as? JsonObject ?: return@forEach
            val layer = layer(entry) ?: return@forEach
            val id = assetId.toLongOrNull()
            if (id != null) {
                accessoryIdMap.putIfAbsent(id, layer)
                thumbIdMap.putIfAbsent(id, layer.url)
            }
            val name = fileName(layer.url) ?: return@forEach
            accessoryMap.putIfAbsent(name, layer)
            thumbMap.putIfAbsent(name, layer.url)
        }

        root["emote"]?.jsonObject?.forEach { [assetId, element] ->
            val entry = element as? JsonObject ?: return@forEach
            val layer = layer(entry) ?: return@forEach
            val id = assetId.toLongOrNull()
            if (id != null) thumbIdMap.putIfAbsent(id, layer.url)
            val name = fileName(layer.url) ?: return@forEach
            thumbMap.putIfAbsent(name, layer.url)
        }

        root["emote_atlas"]?.jsonObject?.forEach { [_, element] ->
            val entry = element as? JsonObject ?: return@forEach
            val layer = layer(entry) ?: return@forEach
            val sourceId = entry["height_light_id"]?.jsonPrimitive?.longOrNull ?: return@forEach
            emoteAtlasMap[sourceId] = layer.url
        }

        listOf("character_skin_atlas", "accessory_atlas", "emote_atlas").forEach { section ->
            root[section]?.jsonObject?.forEach { [assetId, element] ->
                val entry = element as? JsonObject ?: return@forEach
                val layer = layer(entry) ?: return@forEach
                val id = assetId.toLongOrNull()
                if (id != null) thumbIdMap.putIfAbsent(id, layer.url)
                val name = fileName(layer.url) ?: return@forEach
                thumbMap.putIfAbsent(name, layer.url)
            }
        }

        val fallbackMap = HashMap<String, String>()
        val fallbackKeys = HashMap<String, String>()
        thumbMap.forEach { (name, url) ->
            val role = ROLE_REGEX.find(name)?.groupValues?.getOrNull(1) ?: return@forEach
            val candidate = name.substringAfterLast('_').substringBefore('.')
            val current = fallbackKeys[role]
            if (current == null || candidate < current) {
                fallbackKeys[role] = candidate
                fallbackMap[role] = url
            }
        }
        characters = characterMap
        charactersById = characterIdMap
        accessories = accessoryMap
        accessoriesById = accessoryIdMap
        thumbs = thumbMap
        thumbsById = thumbIdMap
        emoteAtlasById = emoteAtlasMap
        roleFallbacks = fallbackMap
    }

    private fun layer(entry: JsonObject?): ArtLayer? {
        if (entry == null) return null
        val raw = entry["url"]?.jsonPrimitive?.contentOrNull.orEmpty()
        if (raw.isBlank()) return null
        val absolute = if (raw.startsWith("http")) raw else ASSETS_BASE + raw.trimStart('/')
        return ArtLayer(
            url = absolute,
            offsetX = entry.int("offset_x"),
            offsetY = entry.int("offset_y"),
            myOffsetX = entry.int("my_offset_x"),
            myOffsetY = entry.int("my_offset_y"),
        )
    }

    private fun JsonObject.int(key: String): Int =
        this[key]?.jsonPrimitive?.intOrNull ?: 0

    private fun fileName(url: String?): String? =
        url?.substringAfterLast('/')?.substringBefore('?')?.lowercase()?.takeIf { it.isNotBlank() }

    private companion object {
        const val TAG = "AssetCatalog"
        const val ASSETS_BASE = "https://mc-wuwatappo.kurogames-global.com/"
        val ROLE_REGEX = Regex("role_(\\d{4})_")
    }
}