package com.rainccup.wuwatappo.core.network

import android.os.SystemClock
import com.rainccup.wuwatappo.core.data.DeviceIdentity
import com.rainccup.wuwatappo.core.data.SessionHolder
import com.rainccup.wuwatappo.core.diagnostics.AppLog
import com.rainccup.wuwatappo.core.diagnostics.Telemetry
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.security.SecureRandom
import java.util.concurrent.TimeUnit

/**
 * 网络层装配：统一请求头、日志拦截器和 Retrofit 客户端。
 *
 * 这里不记录请求体、响应体或完整 URL——登录接口的查询串与响应里包含凭证，
 * 日志只保留方法、路径、状态码和耗时，供用户反馈时定位网络问题。
 */
class NetworkModule(
    private val device: DeviceIdentity,
    private val holder: SessionHolder,
) {

    val json: Json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        explicitNulls = false
    }

    /**
     * 只对业务 API 打日志。Coil 图片请求也复用 [client]，如果不过滤素材域名，
     * 一次背包刷新就会产生几十条无关日志。
     */
    private val apiLoggingInterceptor = Interceptor { chain ->
        val request = chain.request()
        if (request.url.host !in TRACE_HOSTS) return@Interceptor chain.proceed(request)
        val startedAt = SystemClock.elapsedRealtime()
        try {
            val response = chain.proceed(request)
            val cost = SystemClock.elapsedRealtime() - startedAt
            val line = "${request.method} ${request.url.encodedPath} -> ${response.code} (${cost}ms)"
            if (response.isSuccessful) {
                AppLog.i(HTTP_TAG, line)
            } else {
                AppLog.w(HTTP_TAG, line)
            }
            response
        } catch (error: java.io.IOException) {
            val cost = SystemClock.elapsedRealtime() - startedAt
            AppLog.w(
                HTTP_TAG,
                "${request.method} ${request.url.encodedPath} failed after ${cost}ms",
                error,
            )
            Telemetry.event(
                "http.failed",
                "method" to request.method,
                "path" to request.url.encodedPath,
                "error" to error.javaClass.simpleName,
            )
            throw error
        }
    }

    private val headersInterceptor = Interceptor { chain ->
        val original = chain.request()
        val builder = original.newBuilder()
            .header("User-Agent", USER_AGENT)
            .header("Origin", "http://tauri.localhost")
            .header("Referer", "http://tauri.localhost/")
            .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8,en-GB;q=0.7,en-US;q=0.6")
            .header("kr-ver", "1.9.0")
            .header("x-blm-cid", device.cid)
            .header("x-blm-frid", newFrid())
        // 显式传入的 Authorization（例如设备上限流程的 kick_ticket）优先于会话 token。
        if (original.header("Authorization") == null) {
            holder.token?.let { builder.header("Authorization", "Bearer $it") }
        }
        chain.proceed(builder.build())
    }

    private val secureRandom = SecureRandom()

    private fun newFrid(): String {
        val bytes = ByteArray(16)
        secureRandom.nextBytes(bytes)
        val chars = CharArray(32)
        for (i in bytes.indices) {
            val value = bytes[i].toInt() and 0xFF
            chars[i * 2] = HEX[value ushr 4]
            chars[i * 2 + 1] = HEX[value and 0x0F]
        }
        return String(chars)
    }

    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .addInterceptor(headersInterceptor)
        .addInterceptor(apiLoggingInterceptor)
        .build()

    val socketClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    private fun retrofit(baseUrl: String): Retrofit = Retrofit.Builder()
        .baseUrl(baseUrl)
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()

    val tappo: TappoApi = retrofit(BIZ_BASE).create(TappoApi::class.java)
    val account: AccountApi = retrofit(BIZ_BASE).create(AccountApi::class.java)
    val sdk: KuroSdkApi = retrofit(SDK_BASE).create(KuroSdkApi::class.java)

    companion object {
        private const val HTTP_TAG = "Http"
        private const val HEX = "0123456789abcdef"
        private val TRACE_HOSTS = setOf(
            "sdkapi.kurogame.com",
            "api-mc-wuwatappo.kurogames-global.com",
        )

        const val SDK_BASE = "https://sdkapi.kurogame.com/"
        const val BIZ_BASE = "https://api-mc-wuwatappo.kurogames-global.com/"
        const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/159.0.0.0 Safari/537.36 Edg/159.0.0.0"
    }
}