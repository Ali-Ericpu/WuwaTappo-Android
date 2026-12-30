package com.rainccup.wuwatappo

import com.rainccup.wuwatappo.core.model.LoginDevices
import com.rainccup.wuwatappo.core.network.ApiEnvelope
import com.rainccup.wuwatappo.core.network.AUTH_ERROR_CODES
import com.rainccup.wuwatappo.core.network.LoginResponseDto
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceLoginTest {

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        explicitNulls = false
    }

    @Test
    fun `login response parses device state`() {
        val text = """
            {"code":0,"message":"Success","data":{"token":"abc","expire_time":1799209335767,
            "device_id":"a7c0d5480a4f286226e3fe6163c6bd73","is_active":1,
            "active_device_id":"a7c0d5480a4f286226e3fe6163c6bd73"}}
        """.trimIndent()
        val envelope = json.decodeFromString<ApiEnvelope<LoginResponseDto>>(text)
        assertEquals(0, envelope.code)
        assertEquals("abc", envelope.data?.token)
        assertEquals(1, envelope.data?.isActive)
        assertEquals("a7c0d5480a4f286226e3fe6163c6bd73", envelope.data?.activeDeviceId)
    }

    @Test
    fun `device limit response parses devices and ticket`() {
        val text = """
            {"code":12001,"message":"已达设备登录上限，请先移除一台设备","data":{
            "devices":[{"device_id":"d1","device_name":"DESKTOP-1","platform":"windows",
            "ip":"1.2.3.4","is_active":1,"last_active_at":1798604535767}],
            "count":3,"limit":3,"active_device_id":"d1","pending_device_id":"d9",
            "kick_ticket":"ticket","kick_expire_at":1798608135767}}
        """.trimIndent()
        val envelope = json.decodeFromString<ApiEnvelope<LoginResponseDto>>(text)
        assertEquals(12001, envelope.code)
        val data = envelope.data!!
        assertEquals("ticket", data.kickTicket)
        assertEquals("d9", data.pendingDeviceId)
        assertEquals(3, data.limit)
        assertEquals("DESKTOP-1", data.devices.single().deviceName)
        assertEquals(1798608135767L, data.kickExpireAt)
    }

    @Test
    fun `device ticket expiry is enforced`() {
        val limit = LoginDevices(kickTicket = "ticket", kickExpireAt = 1000L)
        assertTrue(limit.canRemoveWithTicket(now = 500L))
        assertFalse(limit.canRemoveWithTicket(now = 1000L))
        assertFalse(limit.copy(kickTicket = "").canRemoveWithTicket(now = 500L))
        // 服务端未给过期时间时只校验凭证存在。
        assertTrue(limit.copy(kickExpireAt = 0L).canRemoveWithTicket(now = 500L))
    }

    @Test
    fun `auth error codes include device logout codes`() {
        assertTrue(10002 in AUTH_ERROR_CODES)
        assertTrue(10003 in AUTH_ERROR_CODES)
        assertTrue(90002 in AUTH_ERROR_CODES)
        assertFalse(12002 in AUTH_ERROR_CODES)
    }
}
