package com.rainccup.wuwatappo.core.network

import com.rainccup.wuwatappo.core.data.DeviceIdentity
import com.rainccup.wuwatappo.core.data.SessionHolder
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

class NetworkModule(
    private val device: DeviceIdentity,
    private val holder: SessionHolder,
) {

    val json: Json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        explicitNulls = false
    }

    private val headersInterceptor = Interceptor { chain ->
        val request = chain.request().newBuilder()
            .header("User-Agent", USER_AGENT)
            .header("Origin", "http://tauri.localhost")
            .header("Referer", "http://tauri.localhost/")
            .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8,en-GB;q=0.7,en-US;q=0.6")
            .header("kr-ver", "1.9.0")
            .header("x-blm-cid", device.cid)
            .header("x-blm-frid", newFrid())
            .apply {
                holder.token?.let { header("Authorization", "Bearer $it") }
            }
            .build()
        chain.proceed(request)
    }

    private fun newFrid(): String {
        val chars = "0123456789abcdef"
        val random = java.security.SecureRandom()
        return buildString { repeat(32) { append(chars[random.nextInt(chars.length)]) } }
    }

    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .addInterceptor(headersInterceptor)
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
        const val SDK_BASE = "https://sdkapi.kurogame.com/"
        const val BIZ_BASE = "https://api-mc-wuwatappo.kurogames-global.com/"
        const val ASSET_HOST = "https://mc-wuwatappo.kurogames-global.com"
        const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.0.0"
    }
}
