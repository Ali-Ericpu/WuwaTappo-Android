package com.rainccup.wuwatappo.core.network

import com.rainccup.wuwatappo.core.diagnostics.AppLog
import com.rainccup.wuwatappo.core.model.ApiException
import kotlinx.serialization.json.Json
import retrofit2.HttpException

/**
 * 统一处理接口信封：业务码非 0 时转换成本地 [ApiException]，HTTP 错误尽量解析
 * 服务端返回的 code/message。
 *
 * 这里只记录业务错误码与消息，不记录请求参数；网络层耗时由 NetworkModule 记录。
 */
suspend fun <T> apiCall(
    json: Json,
    block: suspend () -> ApiEnvelope<T>,
): T = try {
    block().requireData()
} catch (error: HttpException) {
    throw error.toApiException(json)
} catch (error: ApiException) {
    throw error
}

/** 返回原始信封，供需要读取非 0 业务码 data（如 12001 设备列表）的调用方使用。 */
suspend fun <T> apiEnvelope(
    json: Json,
    block: suspend () -> ApiEnvelope<T>,
): ApiEnvelope<T> = try {
    block()
} catch (error: HttpException) {
    throw error.toApiException(json)
}

suspend fun apiCallNoData(
    json: Json,
    block: suspend () -> ApiEnvelope<*>,
) {
    try {
        val envelope = block()
        if (envelope.code != 0) {
            AppLog.w(TAG, "business error code=${envelope.code} message=${envelope.message.ifBlank { envelope.msg }}")
            throw ApiException(envelope.code, envelope.message.ifBlank { envelope.msg })
        }
    } catch (error: HttpException) {
        throw error.toApiException(json)
    }
}

private fun <T> ApiEnvelope<T>.requireData(): T {
    if (code != 0) {
        AppLog.w(TAG, "business error code=$code message=${message.ifBlank { msg }}")
        throw ApiException(code, message.ifBlank { msg })
    }
    return data ?: throw ApiException(code, message)
}

internal fun HttpException.toApiException(json: Json): ApiException {
    AppLog.w(TAG, "HTTP error ${code()} on ${response()?.raw()?.request?.url?.encodedPath}")
    val body = runCatching { response()?.errorBody()?.string() }.getOrNull().orEmpty()
    val envelope = runCatching {
        json.decodeFromString<ApiEnvelope<Unit>>(body)
    }.getOrNull()
    return if (envelope != null) {
        ApiException(envelope.code, envelope.message.ifBlank { envelope.msg }.ifBlank { body.take(120) })
    } else {
        ApiException(code(), "HTTP ${code()}")
    }
}
/** 业务码：登录态失效或已在其他设备登录，需要重新登录。 */
val AUTH_ERROR_CODES = setOf(401, 403, 10002, 10003, 90002)

private const val TAG = "Api"