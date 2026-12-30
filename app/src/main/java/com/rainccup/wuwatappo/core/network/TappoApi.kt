package com.rainccup.wuwatappo.core.network

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.PUT

/** 业务接口（api-mc-wuwatappo）：用户、背包、图鉴、预设、宝箱、合成、房间。 */
interface TappoApi {
    @GET("api/frontend/user/me")
    suspend fun userMe(): ApiEnvelope<MeDto>

    @GET("api/common/activity-config")
    suspend fun activityConfig(): ApiEnvelope<ActivityConfigDto>

    @POST("api/frontend/bags/list")
    suspend fun bags(@Body body: EmptyRequest = EmptyRequest()): ApiEnvelope<List<BagItemDto>>

    @GET("api/common/atlas")
    suspend fun atlas(): ApiEnvelope<List<AtlasItemDto>>

    @GET("api/frontend/presets")
    suspend fun presets(): ApiEnvelope<List<PresetDto>>

    @POST("api/frontend/presets")
    suspend fun createPreset(@Body body: PresetCreateRequest): ApiEnvelope<PresetCreatedDto>

    @PUT("api/frontend/presets")
    suspend fun updatePreset(@Body body: PresetUpdateRequest): ApiEnvelope<Boolean>

    @POST("api/frontend/chests/open")
    suspend fun openChest(@Body body: ChestOpenRequest): ApiEnvelope<ChestDataDto>

    @POST("api/frontend/assets/synthesis")
    suspend fun synthesis(@Body body: SynthesisRequest): ApiEnvelope<SynthesisDataDto>

    @POST("api/frontend/assets/synthesis/same-level")
    suspend fun synthesisSameLevel(@Body body: SynthesisRequest): ApiEnvelope<SynthesisDataDto>

    @PUT("api/frontend/user/me/appearance")
    suspend fun updateAppearance(@Body body: AppearanceRequest): ApiEnvelope<MeDto>

    @POST("api/frontend/rooms")
    suspend fun createRoom(@Body body: EmptyRequest = EmptyRequest()): ApiEnvelope<RoomCreateDataDto>

    @POST("api/frontend/rooms/join")
    suspend fun joinRoom(@Body body: RoomJoinRequest): ApiEnvelope<Boolean>

    @POST("api/frontend/rooms/random-join")
    suspend fun randomJoin(@Body body: EmptyRequest = EmptyRequest()): ApiEnvelope<RandomJoinDataDto>

    @POST("api/frontend/rooms/public")
    suspend fun setRoomPublic(@Body body: RoomPublicRequest): ApiEnvelope<RoomPublicDataDto>

    @POST("api/frontend/redeems/use")
    suspend fun useRedeem(@Body body: RedeemRequest): ApiEnvelope<Boolean>

    @GET("api/frontend/user/devices")
    suspend fun devices(): ApiEnvelope<LoginResponseDto>

    @POST("api/frontend/user/devices/remove")
    suspend fun removeDevice(@Body body: DeviceRemoveRequest): ApiEnvelope<LoginResponseDto>

    /** 登录设备上限流程：使用 kick_ticket 作为 Bearer 凭证。 */
    @POST("api/frontend/user/devices/remove")
    suspend fun removeDeviceWithTicket(
        @Header("Authorization") authorization: String,
        @Body body: DeviceRemoveRequest,
    ): ApiEnvelope<LoginResponseDto>

    @POST("api/frontend/user/devices/activate")
    suspend fun activateDevice(@Body body: EmptyRequest = EmptyRequest()): ApiEnvelope<LoginResponseDto>

    @POST("api/frontend/user/devices/update")
    suspend fun updateDevice(@Body body: DeviceUpdateRequest): ApiEnvelope<LoginResponseDto>

    @POST("api/frontend/user/logout")
    suspend fun logout(@Body body: UserLogoutRequest): ApiEnvelope<Unit>
}