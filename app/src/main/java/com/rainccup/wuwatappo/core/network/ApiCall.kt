package com.rainccup.wuwatappo.core.network

import com.rainccup.wuwatappo.core.model.ApiException
import kotlinx.serialization.json.Json
import retrofit2.HttpException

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

suspend fun apiCallNoData(
    json: Json,
    block: suspend () -> ApiEnvelope<*>,
) {
    try {
        val envelope = block()
        if (envelope.code != 0) {
            throw ApiException(envelope.code, envelope.message.ifBlank { envelope.msg })
        }
    } catch (error: HttpException) {
        throw error.toApiException(json)
    }
}

private fun <T> ApiEnvelope<T>.requireData(): T {
    if (code != 0) {
        throw ApiException(code, message.ifBlank { msg })
    }
    return data ?: throw ApiException(code, message)
}

private fun HttpException.toApiException(json: Json): ApiException {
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
