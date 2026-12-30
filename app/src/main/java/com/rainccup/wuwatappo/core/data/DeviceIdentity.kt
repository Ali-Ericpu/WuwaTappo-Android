package com.rainccup.wuwatappo.core.data

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.provider.Settings
import java.security.MessageDigest

/**
 * 设备标识由 Android ID 派生，不落盘也能保持稳定。
 */
@SuppressLint("HardwareIds")
class DeviceIdentity(context: Context) {
    private val raw = Settings.Secure.getString(
        context.contentResolver,
        Settings.Secure.ANDROID_ID,
    ) ?: (Build.FINGERPRINT + context.packageName)

    val deviceNum: String = sha256("device:$raw").take(32)
    val cid: String = sha256("cid:$raw").take(32)

    /** 1.0.7 多设备登录使用的设备标识（32 字符，与服务端字段长度一致）。 */
    val loginDeviceId: String = sha256("login-device:$raw").take(32)

    /** 展示在「登录设备」列表中的设备名。 */
    val loginDeviceName: String = listOf(Build.MANUFACTURER, Build.MODEL)
        .filter { it.isNotBlank() }
        .joinToString(" ")
        .ifBlank { "Android" }
        .take(32)

    val loginPlatform: String = "android"

    private fun sha256(value: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray())
            .joinToString("") { "%02x".format(it) }
}
