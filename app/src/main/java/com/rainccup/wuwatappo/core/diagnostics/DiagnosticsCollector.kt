package com.rainccup.wuwatappo.core.diagnostics

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.view.accessibility.AccessibilityManager
import com.rainccup.wuwatappo.BuildConfig
import com.rainccup.wuwatappo.core.data.AppForegroundState
import com.rainccup.wuwatappo.core.data.ClickCounter
import com.rainccup.wuwatappo.core.data.RootInputListener
import com.rainccup.wuwatappo.core.data.SessionRepository
import com.rainccup.wuwatappo.core.data.SettingsRepository
import com.rainccup.wuwatappo.core.data.TappoRepository
import com.rainccup.wuwatappo.core.network.ClickSocket
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * 汇总一份用户可以直接复制/分享的诊断报告。
 *
 * 报告由四部分组成：
 * 1. 环境信息：应用版本、设备型号、系统版本、屏幕、语言、网络；
 * 2. 运行状态：登录账号（脱敏）、Socket、房间、点击计数、悬浮窗/无障碍/Root 开关；
 * 3. 上次崩溃：由 [AppLog] 在未捕获异常时同步写入；
 * 4. 最近日志：环形缓冲区中的运行日志与埋点。
 *
 * 隐私约定：不读取 token、手机号、验证码、短信内容，不上传任何数据；账号只保留
 * 脱敏后的 UID/昵称，房间号也做掩码处理。报告只在用户主动点击复制/分享时离开本机。
 */
class DiagnosticsCollector(
    private val context: Context,
    private val sessionRepository: SessionRepository,
    private val settings: SettingsRepository,
    private val tappo: TappoRepository,
    private val socket: ClickSocket,
    private val clickCounter: ClickCounter,
    private val rootInput: RootInputListener,
    private val appForeground: AppForegroundState,
) {
    private val timeFormatter = DateTimeFormatter
        .ofPattern("yyyy-MM-dd HH:mm:ss", Locale.ROOT)

    /**
     * 生成诊断报告。
     *
     * @param note 用户填写的问题描述；为空时只输出环境与日志。
     * @param logLimit 报告末尾附带的日志条数。
     */
    suspend fun buildReport(note: String? = null, logLimit: Int = 300): String {
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val session = sessionRepository.session.value
        val me = tappo.me.value
        val report = StringBuilder(32 * 1024)

        val network = runCatching { networkSummary() }.getOrDefault("unknown")
        val foreground = if (appForeground.foreground.value) "前台" else "后台"
        val room = LogFormat.maskId(me?.roomNo.orEmpty()).ifBlank { "无" }
        val socketName = socket.status.value.name

        report.appendLine("==== Wuwa Tappo 诊断信息 ====")
        report.appendLine("生成时间: ${timeFormatter.withZone(zone).format(Instant.ofEpochMilli(now))}")
        report.appendLine("应用版本: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        report.appendLine("构建类型: ${BuildConfig.BUILD_TYPE} / debug=${BuildConfig.DEBUG}")
        report.appendLine("包名: ${context.packageName}")
        report.appendLine("设备: ${Build.MANUFACTURER} ${Build.MODEL}")
        report.appendLine("系统: Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        report.appendLine("ABI: ${Build.SUPPORTED_ABIS.joinToString(", ")}")
        report.appendLine("屏幕: ${screenSummary()}")
        report.appendLine("语言/时区: ${Locale.getDefault().toLanguageTag()} / ${zone.id}")
        report.appendLine("网络: $network")
        report.appendLine("前后台: $foreground")
        report.appendLine()

        report.appendLine("---- 账号与会话 ----")
        report.appendLine("账号: ${accountSummary(session, me?.playerId)}")
        report.appendLine(
            "会话: socket=$socketName, room=$room, click=${clickCounter.clicks.value}, consume=${me?.totalClickConsume ?: 0}",
        )
        report.appendLine()

        report.appendLine("---- 功能状态 ----")
        val darkTheme = value({ settings.darkTheme.first() }, false)
        val overlayEnabled = value({ settings.overlayEnabled.first() }, false)
        val autoClaim = value({ settings.autoClaim.first() }, false)
        val autoReplenish = value({ settings.autoReplenishClicks.first() }, false)
        val screenClickListen = value({ settings.screenClickListen.first() }, false)
        val rootInputEnabled = value({ settings.rootInput.first() }, false)
        val overlayScale = value({ settings.overlayScale.first() }, 1f)
        val touchThrough = value({ settings.overlayTouchThrough.first() }, false)
        val chestVisibility = value({ settings.chestVisibility.first() }, null)
        report.appendLine(
            listOf(
                "darkTheme=${flag(darkTheme)}",
                "overlay=${flag(overlayEnabled)}",
                "autoClaim=${flag(autoClaim)}",
                "autoReplenish=${flag(autoReplenish)}",
                "screenClick=${flag(screenClickListen)}",
                "rootInput=${flag(rootInputEnabled)}",
                "overlayScale=${String.format(Locale.ROOT, "%.2f", overlayScale)}",
                "touchThrough=${flag(touchThrough)}",
                "chest=${chestVisibility?.name ?: "READY"}",
            ).joinToString(prefix = "功能: ", separator = ", "),
        )
        report.appendLine(
            "辅助: accessibility=${flag(accessibilityEnabled())}, rootStatus=${rootInput.status.value.name}, socket=$socketName",
        )
        report.appendLine()

        val crash = AppLog.lastCrashReport()
        report.appendLine("---- 上次崩溃 ----")
        report.appendLine(if (crash.isNullOrBlank()) "无" else crash.take(8_000))
        report.appendLine()

        if (!note.isNullOrBlank()) {
            report.appendLine("---- 用户描述 ----")
            report.appendLine(note.trim())
            report.appendLine()
        }

        report.appendLine("---- 最近运行日志 (${AppLog.count()} 条，展示最近 $logLimit 条) ----")
        report.appendLine("日志文件: ${AppLog.logFilePath()}")
        report.appendLine(AppLog.snapshot(logLimit).ifBlank { "(暂无日志)" })
        report.appendLine()
        report.appendLine("==== 报告结束 ====")
        return report.toString()
    }

    /** 导出文件名，带时间戳方便用户区分多次反馈。 */
    fun suggestedFileName(): String {
        val stamp = DateTimeFormatter
            .ofPattern("yyyyMMdd-HHmmss", Locale.ROOT)
            .withZone(ZoneId.systemDefault())
            .format(Instant.now())
        return "wuwa-diagnostics-$stamp.txt"
    }

    private fun accountSummary(session: com.rainccup.wuwatappo.core.model.Session?, playerId: String?): String {
        if (session == null) return "未登录"
        val id = playerId ?: session.player.playerId.toString()
        val login = if (session.account.phone.isBlank()) "UID 登录" else "手机号登录"
        val server = LogFormat.maskId(session.player.serverId).ifBlank { "未知" }
        return "已登录 / 方式=$login / UID=${LogFormat.maskId(id)} / 昵称=${LogFormat.maskName(session.player.playerName)} / 服务器=$server"
    }

    private fun screenSummary(): String {
        val metrics = context.resources.displayMetrics
        val density = metrics.density.coerceAtLeast(0.1f)
        val widthDp = (metrics.widthPixels / density).toInt()
        val heightDp = (metrics.heightPixels / density).toInt()
        val fontScale = context.resources.configuration.fontScale
        val densityText = String.format(Locale.ROOT, "%.2f", density)
        val fontText = String.format(Locale.ROOT, "%.2f", fontScale)
        return "${metrics.widthPixels}x${metrics.heightPixels} px / ${widthDp}x${heightDp} dp / density=$densityText / font=$fontText"
    }

    private fun networkSummary(): String {
        val manager = context.getSystemService(ConnectivityManager::class.java)
            ?: return "无法获取网络状态"
        val network = manager.activeNetwork ?: return "离线"
        val capabilities = manager.getNetworkCapabilities(network) ?: return "未知"
        val transport = when {
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "cellular"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ethernet"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "vpn"
            else -> "other"
        }
        val internet = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val validated = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        return "$transport / internet=$internet / validated=$validated"
    }

    /**
     * 与设置页判定逻辑一致：只认本应用包名下的 ClickAccessibilityService。
     * 未开启无障碍时无法读取其他应用窗口，但诊断报告本身不受影响。
     */
    private fun accessibilityEnabled(): Boolean {
        val manager = context.getSystemService(AccessibilityManager::class.java) ?: return false
        return manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any { info ->
                val service = info.resolveInfo?.serviceInfo ?: return@any false
                service.packageName == context.packageName &&
                    service.name.endsWith("ClickAccessibilityService")
            }
    }

    private fun flag(enabled: Boolean): String = if (enabled) "开" else "关"

    private suspend fun <T> value(block: suspend () -> T, fallback: T): T =
        runCatching { block() }.getOrDefault(fallback)
}