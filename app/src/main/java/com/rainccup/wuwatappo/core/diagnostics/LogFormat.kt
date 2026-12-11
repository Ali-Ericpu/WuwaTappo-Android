package com.rainccup.wuwatappo.core.diagnostics

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * 日志级别。
 *
 * 级别只在内存/文件中保留 DEBUG 及以上；VERBOSE 仅输出到 Logcat，避免高频调试信息
 * 把用户反馈所需的运行日志挤出环形缓冲区。
 */
enum class LogLevel(val label: String) {
    VERBOSE("V"),
    DEBUG("D"),
    INFO("I"),
    WARN("W"),
    ERROR("E"),
}

/** 一条已经过脱敏处理、可以直接展示或写入文件的运行日志。 */
data class LogEntry(
    val timestamp: Long,
    val level: LogLevel,
    val tag: String,
    val message: String,
    val throwable: Throwable? = null,
)

/**
 * 日志格式化、脱敏与截断工具。
 *
 * 这里刻意不依赖 Android API，所有函数都是纯函数，方便在 JVM 单元测试里验证
 * 脱敏规则。真正的落盘、Logcat 输出和崩溃捕获在 [AppLog] 中完成。
 */
object LogFormat {
    /** 反馈页最多展示的日志行数。 */
    const val PREVIEW_LINES = 400

    /** 单条日志消息的最大长度，避免异常信息把文件撑爆。 */
    const val MAX_MESSAGE_LENGTH = 2_000

    /** 敏感字段：token、验证码等键值对的值统一替换为 `***`。 */
    private val SENSITIVE_PAIR = Regex(
        pattern = """(?i)((?:access[_-]?token|refresh[_-]?token|token|sms[_-]?code|verify[_-]?code|verification[_-]?code|auth[_-]?code|login[_-]?code)\s*["']?\s*[:=]\s*["']?)([^\s&,"'}]+)""",
    )

    /** HTTP Authorization 头（Bearer 由下面的规则单独处理，保留方案名）。 */
    private val BEARER = Regex("""(?i)bearer\s+[A-Za-z0-9._~+/=-]{8,}""")

    /** 非 Bearer 的 Authorization 值。 */
    private val AUTHORIZATION_VALUE = Regex(
        """(?i)(authorization\s*[:=]\s*)(?!bearer\b)([^\s&,"'}]+)""",
    )

    /** 中国大陆手机号；日志里不应出现完整号码。 */
    private val PHONE = Regex("""(?<!\d)1[3-9]\d{9}(?!\d)""")

    /**
     * 把消息中可能出现的 token、验证码、手机号替换掉。
     *
     * 说明：日志埋点本身只记录业务字段，这里是最后一道保险，防止异常信息把
     * 请求头或查询串原样带进文件。
     */
    fun scrubSensitive(input: String): String {
        if (input.isBlank()) return input
        return input
            .replace(BEARER, "Bearer ***")
            .replace(AUTHORIZATION_VALUE, "$1***")
            .replace(SENSITIVE_PAIR, "$1***")
            .replace(PHONE) { value -> maskPhone(value.value) }
    }

    /** 手机号只保留前两位和后两位。 */
    fun maskPhone(phone: String?): String {
        val value = phone.orEmpty()
        if (value.length < 7) return if (value.isBlank()) "" else "***"
        return "${value.take(2)}*******${value.takeLast(2)}"
    }

    /** UID、玩家 ID、房间号等长数字/短码只保留首尾各两位。 */
    fun maskId(value: String?): String {
        val text = value.orEmpty()
        if (text.isBlank()) return ""
        if (text.length <= 4) return "***"
        val stars = "*".repeat((text.length - 4).coerceIn(3, 6))
        return "${text.take(2)}$stars${text.takeLast(2)}"
    }

    /** 昵称只保留首字符，反馈文件里不出现完整用户名。 */
    fun maskName(value: String?): String {
        val text = value.orEmpty()
        if (text.isBlank()) return ""
        if (text.length == 1) return "*"
        return "${text.take(1)}***"
    }

    /**
     * URL 只保留协议、主机和路径，查询参数的值全部脱敏。
     *
     * Socket.IO 的连接地址会把 token 放在查询串里，因此任何 URL 都不能原样落盘。
     */
    fun sanitizeUrl(raw: String): String {
        val withoutFragment = raw.substringBefore('#')
        val base = withoutFragment.substringBefore('?')
        val query = withoutFragment.substringAfter('?', "")
        if (query.isBlank()) return base
        val keys = query.split('&')
            .mapNotNull { pair -> pair.substringBefore('=').takeIf { it.isNotBlank() } }
        return if (keys.isEmpty()) base else "$base?${keys.joinToString("&") { "$it=***" }}"
    }

    /** 超长日志截断，保留尾部（异常栈的关键信息通常在后半段）。 */
    fun truncate(text: String, maxLength: Int = MAX_MESSAGE_LENGTH): String {
        if (text.length <= maxLength) return text
        return "…(${text.length - maxLength} chars truncated)…${text.takeLast(maxLength)}"
    }

    /** 把异常格式化成固定上限的文本，避免递归 cause 导致超大日志。 */
    fun stackTrace(throwable: Throwable, maxFrames: Int = 40): String = buildString {
        var current: Throwable? = throwable
        var depth = 0
        while (current != null && depth < 4) {
            if (depth > 0) append("Caused by: ")
            append(current.javaClass.name)
            current.message?.takeIf { it.isNotBlank() }?.let {
                append(": ")
                append(it)
            }
            append('\n')
            current.stackTrace.take(maxFrames).forEach { frame ->
                append("\tat ")
                append(frame)
                append('\n')
            }
            current = current.cause
            depth++
        }
    }

    /** 标准日志行：时间 | 级别 | tag | 消息。 */
    fun formatLine(
        timestamp: Long,
        level: LogLevel,
        tag: String,
        message: String,
        zone: ZoneId = ZoneId.systemDefault(),
    ): String {
        val formatter = DateTimeFormatter
            .ofPattern("yyyy-MM-dd HH:mm:ss.SSS", Locale.ROOT)
            .withZone(zone)
        return "${formatter.format(Instant.ofEpochMilli(timestamp))} | ${level.label} | $tag | $message"
    }

    /** 一条完整日志，包含可选的异常栈。 */
    fun formatEntry(entry: LogEntry, zone: ZoneId = ZoneId.systemDefault()): String = buildString {
        // 双保险：即使调用方直接构造 LogEntry，格式化时也会再次脱敏。
        append(formatLine(entry.timestamp, entry.level, entry.tag, scrubSensitive(entry.message), zone))
        entry.throwable?.let { error ->
            append('\n')
            append(scrubSensitive(stackTrace(error)).trimEnd())
        }
    }
}