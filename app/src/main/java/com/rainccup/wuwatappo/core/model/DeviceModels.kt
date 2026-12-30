package com.rainccup.wuwatappo.core.model

/** 1.0.7 多设备登录：账号下的一台已登录设备。 */
data class LoginDevice(
    val deviceId: String,
    val name: String,
    val platform: String,
    val lastActiveAt: Long,
    val isActive: Boolean? = null,
)

/** 登录设备列表，以及登录上限流程返回的一次性移除凭证。 */
data class LoginDevices(
    val devices: List<LoginDevice> = emptyList(),
    val count: Int = 0,
    val limit: Int = 0,
    val activeDeviceId: String = "",
    val pendingDeviceId: String = "",
    val kickTicket: String = "",
    val kickExpireAt: Long = 0L,
) {
    /** 临时凭证是否仍可用于移除设备。 */
    fun canRemoveWithTicket(now: Long = System.currentTimeMillis()): Boolean =
        kickTicket.isNotBlank() && (kickExpireAt <= 0L || kickExpireAt > now)
}

/** 登录接口返回 12001：需要先移除一台已登录设备。 */
class DeviceLimitException(val limit: LoginDevices) : Exception()
