package com.rainccup.wuwatappo.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.model.LoginDevice
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 设备最近活跃时间；服务端返回毫秒时间戳，兼容可能的秒级时间戳。 */
fun formatDeviceLastActive(timestamp: Long): String {
    if (timestamp <= 0L) return "—"
    val millis = if (timestamp < 1_000_000_000_000L) timestamp * 1_000L else timestamp
    return runCatching {
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(millis))
    }.getOrDefault("—")
}

fun devicePlatformLabel(platform: String): String = when (platform.trim().lowercase()) {
    "windows", "win" -> "Windows"
    "android" -> "Android"
    "ios" -> "iOS"
    "macos", "mac", "darwin" -> "macOS"
    "linux" -> "Linux"
    else -> platform.trim().ifBlank { "未知" }
}

/** 「平台 · 最近活跃 时间」；没有活跃时间时只显示平台。 */
@Composable
fun deviceSummaryText(device: LoginDevice): String {
    val platform = devicePlatformLabel(device.platform)
    val lastActive = formatDeviceLastActive(device.lastActiveAt)
    return if (lastActive == "—") platform else stringResource(R.string.device_summary, platform, lastActive)
}
