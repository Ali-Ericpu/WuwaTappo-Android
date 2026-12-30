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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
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
 * 启动时读取 `filesDir/appearance_asset_v2.json` 的网络下载缓存；缓存缺失或服务端版本变化时，
 * 从 `{assetsHost}/app/asset-json/appearance_asset.json` 拉取并覆盖缓存。内存里按名称和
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
    private var loaded = false
    private val _revision = MutableStateFlow(0L)

    /** 目录内容每次解析成功后递增，供界面在缓存更新后重新解析角色立绘与图片。 */
    val revision: StateFlow<Long> = _revision.asStateFlow()

    private val cacheFile: File get() = File(context.filesDir, "appearance_asset_v2.json")
    private val legacyCacheFile: File get() = File(context.filesDir, "appearance_asset.json")

    fun loadFromDisk() {
        if (loaded) return
        loaded = true
        if (!cacheFile.exists()) return
        val parsed = runCatching { parse(cacheFile.readText()) }
            .onFailure { AppLog.e(TAG, "catalog cache read failed", it) }
            .getOrDefault(false)
        if (parsed) {
            AppLog.i(TAG, "catalog cache loaded: ${charactersById.size} characters")
        } else {
            AppLog.w(TAG, "catalog cache invalid, waiting for remote refresh")
        }
    }

    suspend fun ensure(host: String, assetsJsonTs: Long) = withContext(Dispatchers.IO) {
        loadFromDisk()
        val cachedTs = cache.assetsTs()
        val fresh = cacheFile.exists() && charactersById.isNotEmpty() && cachedTs == assetsJsonTs
        if (fresh) {
            AppLog.d(TAG, "catalog cache hit, ts=$assetsJsonTs")
            return@withContext
        }
        val base = host.trimEnd('/')
        val downloaded = download("$base/app/asset-json/appearance_asset.json?ts=$assetsJsonTs")
            ?: download("$base/app/asset-json/appearance_asset.json")
        if (downloaded == null) {
            AppLog.w(TAG, "remote catalog unavailable, keeping cached data")
            return@withContext
        }
        val parsed = runCatching { parse(downloaded) }
            .onFailure { AppLog.e(TAG, "remote catalog parse failed", it) }
            .getOrDefault(false)
        if (!parsed) {
            AppLog.w(TAG, "remote catalog invalid, keeping cached data")
            return@withContext
        }
        val cached = runCatching { cacheFile.writeText(downloaded) }
            .onFailure { AppLog.e(TAG, "catalog cache write failed", it) }
            .isSuccess
        if (cached) {
            cache.setAssetsTs(assetsJsonTs)
            runCatching { legacyCacheFile.delete() }
        } else {
            AppLog.w(TAG, "remote catalog updated in memory only, ts=$assetsJsonTs")
        }
        AppLog.i(TAG, "remote catalog updated: ${charactersById.size} characters")
        Telemetry.event(
            "catalog.updated",
            "ts" to assetsJsonTs,
            "characters" to charactersById.size,
            "cached" to cached,
        )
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

    private fun parse(text: String): Boolean {
        val root = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return false
        val characterMap = HashMap<String, CharacterArt>()
        val characterIdMap = HashMap<Long, CharacterArt>()
        val accessoryMap = HashMap<String, ArtLayer>()
        val accessoryIdMap = HashMap<Long, ArtLayer>()
        val thumbMap = HashMap<String, String>()
        val thumbIdMap = HashMap<Long, String>()
        val emoteAtlasMap = HashMap<Long, String>()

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
            emoteAtlasMap.putIfAbsent(sourceId, layer.url)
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
        thumbMap.forEach { [name, url] ->
            val role = ROLE_REGEX.find(name)?.groupValues?.getOrNull(1) ?: return@forEach
            val candidate = name.substringAfterLast('_').substringBefore('.')
            val current = fallbackKeys[role]
            if (current == null || candidate < current) {
                fallbackKeys[role] = candidate
                fallbackMap[role] = url
            }
        }
        if (characterMap.isEmpty() && accessoryMap.isEmpty() && thumbMap.isEmpty() && emoteAtlasMap.isEmpty()) {
            return false
        }
        characters = characterMap
        charactersById = characterIdMap
        accessories = accessoryMap
        accessoriesById = accessoryIdMap
        thumbs = thumbMap
        thumbsById = thumbIdMap
        emoteAtlasById = emoteAtlasMap
        roleFallbacks = fallbackMap
        _revision.update { it + 1 }
        return true
    }

    private fun layer(entry: JsonObject?): ArtLayer? {
        if (entry == null) return null
        val raw = entry["url"]?.jsonPrimitive?.contentOrNull.orEmpty()
        if (raw.isBlank()) return null
        return ArtLayer(
            url = resolveCatalogAssetUrl(raw),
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
        val ROLE_REGEX = Regex("role_(\\d{4})_")
    }
}

private const val ASSETS_BASE = "https://mc-wuwatappo.kurogames-global.com/"
private const val TEST_ASSETS_BASE = "https://kurowuwabuddy2602.test.modiarts.com/"

/** 将相对路径和测试 CDN 地址统一到正式资源主机；OSS 等其它绝对地址原样保留。 */
internal fun resolveCatalogAssetUrl(raw: String, assetsBase: String = ASSETS_BASE): String {
    val base = assetsBase.trimEnd('/')
    return when {
        !raw.startsWith("http") -> "$base/${raw.trimStart('/')}"
        raw.startsWith(TEST_ASSETS_BASE) -> "$base/${raw.removePrefix(TEST_ASSETS_BASE)}"
        else -> raw
    }
}