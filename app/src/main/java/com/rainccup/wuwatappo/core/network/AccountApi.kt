package com.rainccup.wuwatappo.core.network

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.POST

@Serializable
data class PlayerQueryRequest(
    val cuid: String,
    @SerialName("is_domestic") val isDomestic: Int,
    val accessToken: String,
    val cname: String,
)

@Serializable
data class UidSendCodeRequest(
    val playerId: Long,
)

@Serializable
data class UidLoginRequest(
    val playerId: Long,
    val code: Int,
    @SerialName("device_id") val deviceId: String = "",
    @SerialName("device_name") val deviceName: String = "",
    val platform: String = "",
)

@Serializable
data class AuthLoginRequest(
    val cuid: String,
    val puid: String,
    val channelId: Int,
    val userid: String,
    val cname: String,
    val accessToken: String,
    val source: String,
    val playerId: Long,
    val serverId: String,
    @SerialName("is_domestic") val isDomestic: Int,
    @SerialName("device_id") val deviceId: String = "",
    @SerialName("device_name") val deviceName: String = "",
    val platform: String = "",
)

/** 库洛账号接口：角色查询、短信/UUID 登录。 */
interface AccountApi {
    @POST("api/auth/player/query")
    suspend fun playerQuery(@Body body: PlayerQueryRequest): ApiEnvelope<PlayerQueryDataDto>

    @POST("api/auth/login")
    suspend fun login(@Body body: AuthLoginRequest): ApiEnvelope<LoginResponseDto>

    @POST("api/auth/uid-send-code")
    suspend fun uidSendCode(@Body body: UidSendCodeRequest): ApiEnvelope<Unit>

    @POST("api/auth/uid-login")
    suspend fun uidLogin(@Body body: UidLoginRequest): ApiEnvelope<LoginResponseDto>
}