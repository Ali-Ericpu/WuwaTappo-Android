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

    private fun sha256(value: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray())
            .joinToString("") { "%02x".format(it) }
}
