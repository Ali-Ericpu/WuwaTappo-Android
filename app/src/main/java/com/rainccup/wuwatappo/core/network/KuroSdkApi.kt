package com.rainccup.wuwatappo.core.network

import retrofit2.http.FieldMap
import retrofit2.http.FormUrlEncoded
import retrofit2.http.POST

/** 库洛 SDK 接口：发送验证码、手机号登录、换取 access_token。 */
interface KuroSdkApi {
    @FormUrlEncoded
    @POST("sdkcom/v2/login/getPhoneCode.lg")
    suspend fun getPhoneCode(@FieldMap fields: Map<String, String>): ApiEnvelope<SdkLoginDto>

    @FormUrlEncoded
    @POST("sdkcom/v2/login/phoneCode.lg")
    suspend fun loginByPhoneCode(@FieldMap fields: Map<String, String>): ApiEnvelope<SdkLoginDto>

    @FormUrlEncoded
    @POST("sdkcom/v2/auth/getToken.lg")
    suspend fun getToken(@FieldMap fields: Map<String, String>): ApiEnvelope<SdkTokenDto>
}