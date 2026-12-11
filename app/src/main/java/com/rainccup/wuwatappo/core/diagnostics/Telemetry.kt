package com.rainccup.wuwatappo.core.diagnostics

import com.rainccup.wuwatappo.core.model.ApiException
import java.io.IOException

/**
 * 轻量业务埋点入口。
 *
 * 统一使用 `event=... key=value` 的形式写入 [AppLog]，既能被用户导出的诊断日志
 * 覆盖，也能在 `adb logcat` 里按 tag "Event" 过滤。埋点只记录行为名称和必要的
 * 枚举/数值字段，不记录手机号、token、验证码或完整房间号。
 *
 * 约定：
 * - 事件名使用 `模块.动作`，例如 `login.code_sent`、`chest.opened`；
 * - 参数值会自动脱敏并截断；
 * - 失败统一走 [failure]，这样反馈日志里能直接看到异常类型和堆栈。
 */
object Telemetry {
    private const val TAG = "Event"
    private const val MAX_VALUE_LENGTH = 160

    /** 记录一个业务事件。 */
    fun event(name: String, vararg params: Pair<String, Any?>) {
        val payload = params.joinToString(" ") { [key, value] ->
            val safeValue = LogFormat.scrubSensitive(
                LogFormat.truncate(value?.toString() ?: "null", MAX_VALUE_LENGTH),
            )
            "$key=$safeValue"
        }
        AppLog.i(TAG, if (payload.isBlank()) name else "$name $payload")
    }

    /** 页面曝光；由导航层统一调用，便于还原用户操作路径。 */
    fun screen(route: String) = event("screen.view", "route" to route)

    /**
     * 统一的失败埋点。
     *
     * 业务异常（ApiException）和网络异常（IOException）在自动重试/轮询路径上可能
     * 反复出现，只记录类型和消息，不写整段堆栈；未知异常保留堆栈，方便定位崩溃点。
     */
    fun failure(scope: String, error: Throwable) {
        val message = "error scope=$scope type=${error.javaClass.simpleName} message=${LogFormat.scrubSensitive(error.message.orEmpty())}"
        val expected = error is ApiException || error is IOException
        AppLog.w(TAG, message, if (expected) null else error)
    }
}