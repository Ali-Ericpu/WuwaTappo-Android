package com.rainccup.wuwatappo.core.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.rainccup.wuwatappo.core.diagnostics.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import androidx.core.net.toUri

/** 一次 GitHub Release 中可供 Android 端安装的更新。 */
data class UpdateRelease(
    val version: String,
    val notes: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val sha256: String?,
)

enum class InstallResult { Started, NeedPermission }

/**
 * 从 GitHub Release 检查并下载 self-hosted APK。
 *
 * 使用独立的 OkHttpClient，不能复用 NetworkModule.client：后者会给请求附加游戏
 * 账号的 Bearer token，不应该发送到 GitHub。
 */
class UpdateChecker(
    context: Context,
    private val json: Json,
) {
    private val context = context.applicationContext
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(300, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    suspend fun checkForUpdate(currentVersion: String): UpdateRelease? = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(LATEST_RELEASE_URL)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "WuwaTappo-Android")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("GitHub API HTTP ${response.code}")
            val root = (json.parseToJsonElement(response.body.string()) as? JsonObject)
                ?: throw IOException("GitHub API 返回格式错误")
            val tag = (root["tag_name"] as? JsonPrimitive)?.content?.trim() ?: return@withContext null
            val version = tag.removePrefix("v")
            if (!isNewerVersion(version, currentVersion)) return@withContext null
            val asset = (root["assets"] as? JsonArray)
                ?.mapNotNull { it as? JsonObject }
                ?.firstOrNull {
                    (it["name"] as? JsonPrimitive)?.content?.endsWith(".apk", ignoreCase = true) == true
                }
                ?: return@withContext null
            val downloadUrl = (asset["browser_download_url"] as? JsonPrimitive)?.content ?: return@withContext null
            val notes = (root["body"] as? JsonPrimitive)?.content.orEmpty()
            val size = (asset["size"] as? JsonPrimitive)?.content?.toLongOrNull() ?: 0L
            val digest = (asset["digest"] as? JsonPrimitive)?.content
            val sha256 = digest
                ?.substringAfter(':', digest)
                ?.takeIf { it.length == 64 }
                ?.lowercase()
            AppLog.i(TAG, "update available: $version")
            UpdateRelease(version, notes, downloadUrl, size, sha256)
        }
    }

    private fun safeVersion(version: String): String =
        version.filter { it.isLetterOrDigit() || it == '.' || it == '-' }

    private fun targetFile(release: UpdateRelease): File =
        File(File(context.filesDir, "updates"), "update-${safeVersion(release.version)}.apk")

    /** 服务重启后仍可复用已下载的更新包，避免重复走慢速 GitHub 下载。 */
    fun cachedApk(release: UpdateRelease): File? = targetFile(release).takeIf { file ->
        file.exists() && (release.sizeBytes <= 0 || file.length() == release.sizeBytes)
    }

    suspend fun download(release: UpdateRelease, onProgress: (Int) -> Unit): File =
        withContext(Dispatchers.IO) {
            val dir = File(context.filesDir, "updates").apply { mkdirs() }
            val target = targetFile(release)
            val part = File(dir, "${target.name}.part")
            target.delete()
            part.delete()
            val call = client.newCall(
                Request.Builder()
                    .url(release.downloadUrl)
                    .header("User-Agent", "WuwaTappo-Android")
                    .build(),
            )
            try {
                call.execute().use { response ->
                    if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                    val total = response.body.contentLength().takeIf { it > 0 } ?: release.sizeBytes
                    val digest = MessageDigest.getInstance("SHA-256")
                    response.body.byteStream().use { input ->
                        part.outputStream().use { output ->
                            val buffer = ByteArray(64 * 1024)
                            var downloaded = 0L
                            var lastPercent = -1
                            while (true) {
                                ensureActive()
                                val read = input.read(buffer)
                                if (read < 0) break
                                output.write(buffer, 0, read)
                                digest.update(buffer, 0, read)
                                downloaded += read
                                if (total > 0) {
                                    val percent = (downloaded * 100 / total).toInt().coerceIn(0, 100)
                                    if (percent != lastPercent) {
                                        lastPercent = percent
                                        onProgress(percent)
                                    }
                                }
                            }
                        }
                    }
                    val actual = digest.digest().joinToString("") { "%02x".format(it) }
                    if (!release.sha256.isNullOrBlank() && !actual.equals(release.sha256, true)) {
                        throw IOException("SHA-256 校验失败")
                    }
                    if (!part.renameTo(target)) {
                        part.copyTo(target, overwrite = true)
                        part.delete()
                    }
                    onProgress(100)
                    AppLog.i(TAG, "update downloaded: ${target.name}")
                    target
                }
            } catch (error: Throwable) {
                part.delete()
                throw error
            }
        }

    suspend fun install(apk: File): InstallResult = withContext(Dispatchers.IO) {
        if (!apk.exists()) throw IOException("更新包不存在")
        val allowed = runCatching { context.packageManager.canRequestPackageInstalls() }
            .getOrElse { false }
        if (!allowed) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                "package:${context.packageName}".toUri(),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
            return@withContext InstallResult.NeedPermission
        }
        val installer = context.packageManager.packageInstaller
        val params = android.content.pm.PackageInstaller.SessionParams(
            android.content.pm.PackageInstaller.SessionParams.MODE_FULL_INSTALL,
        ).apply { setSize(apk.length()) }
        val sessionId = installer.createSession(params)
        var session: android.content.pm.PackageInstaller.Session? = null
        try {
            session = installer.openSession(sessionId)
            apk.inputStream().use { input ->
                session.openWrite("base.apk", 0, apk.length()).use { output ->
                    input.copyTo(output)
                    session.fsync(output)
                }
            }
            val intent = Intent(context, UpdateInstallReceiver::class.java)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
            val pending = PendingIntent.getBroadcast(context, sessionId, intent, flags)
            session.commit(pending.intentSender)
            return@withContext InstallResult.Started
        } catch (error: Throwable) {
            runCatching { session?.abandon() }
            runCatching { installer.abandonSession(sessionId) }
            throw error
        } finally {
            runCatching { session?.close() }
        }
    }

    companion object {
        private const val TAG = "Update"
        private const val LATEST_RELEASE_URL =
            "https://api.github.com/repos/Ali-Ericpu/WuwaTappo-Android/releases/latest"
    }
}

/** 版本号按点分段比较；fixN 等后缀取末尾数字，例如 1.0.6.6.fix1 > 1.0.6.6。 */
internal fun isNewerVersion(remote: String, current: String): Boolean {
    fun parts(value: String): List<Int> = value
        .trim()
        .removePrefix("v")
        .substringBefore('-')
        .split('.')
        .map { segment ->
            segment.toIntOrNull()
                ?: Regex("""\d+$""").find(segment)?.value?.toIntOrNull()
                ?: 1
        }
    val remoteParts = parts(remote)
    val currentParts = parts(current)
    for (index in 0 until maxOf(remoteParts.size, currentParts.size)) {
        val remotePart = remoteParts.getOrElse(index) { 0 }
        val currentPart = currentParts.getOrElse(index) { 0 }
        if (remotePart != currentPart) return remotePart > currentPart
    }
    return false
}