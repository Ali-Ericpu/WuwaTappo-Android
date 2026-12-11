package com.rainccup.wuwatappo.core.diagnostics

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri

/**
 * 把诊断报告交接到应用外部（剪贴板 / 系统分享 / GitHub Issues）。
 *
 * 设置页和登录页都需要同一套「复制 + 打开反馈页」逻辑，集中在这里可以保证
 * 两个入口的文案与脱敏行为一致。所有函数都不会抛异常，失败返回 false 由调用方
 * 决定提示文案。
 */
object FeedbackHandoff {
    /** 项目 Issues 页面；反馈内容先复制，用户到页面里粘贴即可。 */
    const val ISSUES_URL = "https://github.com/Ali-Ericpu/WuwaTappo-Android/issues/new"

    private const val CLIP_LABEL = "Wuwa Tappo diagnostics"

    /** 把用户描述和诊断报告拼成最终的反馈文本。 */
    fun compose(note: String, report: String): String = buildString {
        appendLine("## 问题描述")
        appendLine(note.trim())
        appendLine()
        append(report)
    }

    fun copy(context: Context, text: String): Boolean = runCatching {
        val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return false
        clipboard.setPrimaryClip(ClipData.newPlainText(CLIP_LABEL, text))
        true
    }.getOrDefault(false)

    fun share(context: Context, subject: String, text: String): Boolean = runCatching {
        val share = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val chooser = Intent.createChooser(share, subject)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
        true
    }.getOrDefault(false)

    /** 打开 GitHub Issues；没有浏览器/应用可处理时返回 false。 */
    fun openIssues(context: Context): Boolean = runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, ISSUES_URL.toUri())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        true
    }.getOrDefault(false)
}
