package com.rainccup.wuwatappo.core.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.LruCache
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.network.NetworkModule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest

class ImageRepository(
    private val context: Context,
    private val client: OkHttpClient,
) {
    private val memory = object : LruCache<String, Bitmap>(48 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    fun cached(url: String): Bitmap? = memory.get(url)

    fun clearMemory() = memory.evictAll()

    fun clearCache() {
        memory.evictAll()
        runCatching { cacheDir().deleteRecursively() }
    }

    suspend fun load(url: String): Bitmap? {
        memory.get(url)?.let { return it }
        val disk = File(cacheDir(), hash(url))
        if (disk.exists()) {
            decode(disk.readBytes())?.let {
                memory.put(url, it)
                return it
            }
            disk.delete()
        }
        for (candidate in candidates(url)) {
            repeat(2) { attempt ->
                val bytes = fetch(candidate)
                if (bytes != null) {
                    decode(bytes)?.let { bitmap ->
                        memory.put(url, bitmap)
                        withContext(Dispatchers.IO) {
                            runCatching {
                                disk.parentFile?.mkdirs()
                                disk.writeBytes(bytes)
                            }
                        }
                        return bitmap
                    }
                }
                delay(220L * (attempt + 1))
            }
        }
        return null
    }

    suspend fun exportToGallery(url: String, baseName: String): Boolean =
        withContext(Dispatchers.IO) {
            val bytes = fetchAny(url) ?: return@withContext false
            val bitmap = decode(bytes) ?: return@withContext false
            val fileName = "wuwa_${baseName}_${System.currentTimeMillis()}.png"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                exportScoped(bitmap, fileName)
            } else {
                exportLegacy(bitmap, fileName)
            }
        }

    private fun exportScoped(bitmap: Bitmap, fileName: String): Boolean {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/${albumName()}")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return false
        val written = resolver.openOutputStream(uri)?.use { output ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
        } ?: false
        if (!written) {
            resolver.delete(uri, null, null)
            return false
        }
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        return true
    }

    @Suppress("DEPRECATION")
    private fun exportLegacy(bitmap: Bitmap, fileName: String): Boolean {
        val dir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
            albumName(),
        )
        if (!dir.exists() && !dir.mkdirs()) return false
        val file = File(dir, fileName)
        val written = runCatching {
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }.getOrDefault(false)
        if (written) {
            MediaScannerConnection.scanFile(
                context,
                arrayOf(file.absolutePath),
                arrayOf("image/png"),
                null,
            )
        }
        return written
    }

    private suspend fun fetchAny(url: String): ByteArray? {
        for (candidate in candidates(url)) {
            fetch(candidate)?.let { return it }
        }
        return null
    }

    private fun candidates(url: String): List<String> {
        val list = arrayListOf(url)
        val fileName = url.substringBefore('?').substringAfterLast('/')
        val base = when {
            url.contains("/character/") -> url.substringBefore("/character/")
            url.contains("/accessory/") -> url.substringBefore("/accessory/")
            url.contains("/emote/") -> url.substringBefore("/emote/")
            else -> null
        }
        if (base != null && fileName.isNotBlank()) {
            when {
                url.contains("/character_atlas/") -> list += "$base/character/$fileName"
                url.contains("/character/") -> list += "$base/character_atlas/$fileName"
                url.contains("/accessory_atlas/") -> list += "$base/accessory/$fileName"
                url.contains("/accessory/") -> list += "$base/accessory_atlas/$fileName"
                url.contains("/emote_atlas/") -> list += "$base/emote/$fileName"
                url.contains("/emote/") -> list += "$base/emote_atlas/$fileName"
            }
        }
        return list
    }

    private suspend fun fetch(url: String): ByteArray? = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", NetworkModule.USER_AGENT)
                .header("Accept", "image/avif,image/webp,image/png,image/*,*/*;q=0.8")
                .build()
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) response.body?.bytes() else null
            }
        }.getOrNull()
    }

    private fun decode(bytes: ByteArray): Bitmap? = runCatching {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        var sample = 1
        while (options.outWidth / sample > 900 || options.outHeight / sample > 900) sample *= 2
        BitmapFactory.decodeByteArray(
            bytes,
            0,
            bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sample },
        )
    }.getOrNull()

    private fun cacheDir() = File(context.cacheDir, "images")

    private fun hash(url: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(url.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun albumName(): String = context.getString(R.string.export_album_name)
}
