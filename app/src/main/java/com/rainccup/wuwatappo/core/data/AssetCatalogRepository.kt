package com.rainccup.wuwatappo.core.data

import android.content.Context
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

class AssetCatalogRepository(
    private val context: Context,
    private val client: OkHttpClient,
    private val json: Json,
    private val cache: CacheRepository,
) {
    private var byFileName: Map<String, String> = emptyMap()

    private val cacheFile: File get() = File(context.filesDir, "appearance_asset.json")

    fun loadFromDisk() {
        if (byFileName.isNotEmpty() || !cacheFile.exists()) return
        runCatching { parse(cacheFile.readText()) }
    }

    suspend fun ensure(host: String, assetsJsonTs: Long) = withContext(Dispatchers.IO) {
        val cachedTs = cache.assetsTs()
        val fresh = byFileName.isNotEmpty() && cachedTs == assetsJsonTs
        if (fresh) return@withContext
        val base = host.trimEnd('/')
        val text = download("$base/appearance_asset.json?ts=$assetsJsonTs")
            ?: download("$base/appearance_asset.json")
            ?: cacheFile.takeIf { it.exists() }?.readText()
        if (text != null) {
            parse(text)
            runCatching { cacheFile.writeText(text) }
            cache.setAssetsTs(assetsJsonTs)
        }
    }

    fun thumbUrl(name: String?): String? {
        if (name.isNullOrBlank()) return null
        return byFileName[name.lowercase()]
    }

    fun bagImageUrl(item: BagItem): String? = thumbUrl(item.assetName)

    fun characterFallback(name: String?): String? {
        val role = ROLE_REGEX.find(name.orEmpty())?.groupValues?.getOrNull(1) ?: return null
        val prefix = "role_${role}_"
        return byFileName.entries
            .filter { it.key.startsWith(prefix) }
            .minByOrNull { it.key.substringAfterLast('_').substringBefore('.') }
            ?.value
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
        val names = HashMap<String, String>()
        root.values.forEach { typeElement ->
            val entries = typeElement as? JsonObject ?: return@forEach
            entries.values.forEach { entryElement ->
                val entry = entryElement as? JsonObject ?: return@forEach
                val raw = entry["url"]?.jsonPrimitive?.content.orEmpty()
                if (raw.isBlank()) return@forEach
                val absolute = if (raw.startsWith("http")) raw else OSS_BASE + raw.trimStart('/')
                val fileName = absolute.substringAfterLast('/').substringBefore('?').lowercase()
                if (fileName.isNotBlank()) names[fileName] = absolute
            }
        }
        byFileName = names
    }

    private companion object {
        const val OSS_BASE = "https://kuro-wuwa-buddy-2602-cn.cn-shenzhen.oss.aliyuncs.com/"
        val ROLE_REGEX = Regex("role_(\\d{4})_")
    }
}
