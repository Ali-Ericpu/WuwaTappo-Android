package com.rainccup.wuwatappo.core.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.model.ApiException
import java.io.IOException

sealed interface UiMessage {
    data class Resource(@StringRes val id: Int, val args: List<Any> = emptyList()) : UiMessage
    data class Text(val value: String) : UiMessage
}

@Composable
fun UiMessage.asText(): String = when (this) {
    is UiMessage.Resource -> stringResource(id, *args.toTypedArray())
    is UiMessage.Text -> value
}

fun Throwable.toUiMessage(): UiMessage = when (this) {
    is ApiException -> if (message.isNotBlank()) {
        UiMessage.Text(message)
    } else {
        UiMessage.Resource(R.string.error_api, listOf(code))
    }

    is IOException -> UiMessage.Resource(R.string.error_network)
    else -> UiMessage.Text(message.orEmpty().ifBlank { "" })
}
