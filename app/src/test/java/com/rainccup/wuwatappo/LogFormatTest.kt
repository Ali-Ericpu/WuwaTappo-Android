package com.rainccup.wuwatappo

import com.rainccup.wuwatappo.core.diagnostics.LogEntry
import com.rainccup.wuwatappo.core.diagnostics.LogFormat
import com.rainccup.wuwatappo.core.diagnostics.LogLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

/**
 * 日志脱敏规则的回归测试。
 *
 * 这些函数会直接决定用户导出的反馈文件里出现什么，因此所有敏感字段规则都需要
 * 在 JVM 层固定下来，避免后续改动把 token/手机号带进日志。
 */
class LogFormatTest {

    @Test
    fun `phone is masked but keeps prefix and suffix`() {
        assertEquals("13*******00", LogFormat.maskPhone("13800138000"))
        assertEquals("***", LogFormat.maskPhone("12345"))
        assertEquals("", LogFormat.maskPhone(null))
    }

    @Test
    fun `ids are masked in the middle`() {
        assertEquals("12*****89", LogFormat.maskId("123456789"))
        assertEquals("***", LogFormat.maskId("1234"))
        assertEquals("", LogFormat.maskId(null))
    }

    @Test
    fun `nickname keeps only first character`() {
        assertEquals("开***", LogFormat.maskName("开朗的网友"))
        assertEquals("*", LogFormat.maskName("A"))
        assertEquals("", LogFormat.maskName(""))
    }

    @Test
    fun `url query values are removed`() {
        assertEquals(
            "wss://host/socket.io/?token=***&rm=***&EIO=***",
            LogFormat.sanitizeUrl("wss://host/socket.io/?token=abc&rm=123&EIO=3#frag"),
        )
        assertEquals(
            "https://api.example.com/path",
            LogFormat.sanitizeUrl("https://api.example.com/path"),
        )
    }

    @Test
    fun `sensitive keys and bearer tokens are scrubbed`() {
        val scrubbed = LogFormat.scrubSensitive(
            "Authorization: Bearer abcdefgh123456 token=secret phone=13800138000 sms_code=123456 access_token=xyz",
        )
        assertFalse(scrubbed.contains("abcdefgh123456"))
        assertFalse(scrubbed.contains("secret"))
        assertFalse(scrubbed.contains("13800138000"))
        assertFalse(scrubbed.contains("123456"))
        assertFalse(scrubbed.contains("xyz"))
        assertTrue(scrubbed.contains("Bearer ***"))
        assertTrue(scrubbed.contains("token=***"))
        assertTrue(scrubbed.contains("13*******00"))
    }

    @Test
    fun `business error code stays readable`() {
        // code=401 是排障所需的信息，不能被当成验证码脱敏。
        assertEquals("business error code=401", LogFormat.scrubSensitive("business error code=401"))
    }

    @Test
    fun `line formatting is stable in UTC`() {
        val line = LogFormat.formatLine(
            timestamp = 1_700_000_000_000L,
            level = LogLevel.INFO,
            tag = "Test",
            message = "hello",
            zone = ZoneId.of("UTC"),
        )
        assertEquals("2023-11-14 22:13:20.000 | I | Test | hello", line)
    }

    @Test
    fun `entry includes stack trace and is scrubbed`() {
        val error = IllegalStateException("token=leak")
        val text = LogFormat.formatEntry(
            LogEntry(
                timestamp = 1_700_000_000_000L,
                level = LogLevel.ERROR,
                tag = "Test",
                message = "failed phone=13800138000",
                throwable = error,
            ),
            zone = ZoneId.of("UTC"),
        )
        assertTrue(text.contains("failed phone=13*******00"))
        assertTrue(text.contains("IllegalStateException"))
        assertTrue(text.contains("token=***"))
        assertFalse(text.contains("leak"))
    }

    @Test
    fun `long messages keep the tail`() {
        val text = LogFormat.truncate("${"a".repeat(100)}TAIL", maxLength = 10)
        assertTrue(text.endsWith("TAIL"))
        assertTrue(text.contains("truncated"))
    }
}