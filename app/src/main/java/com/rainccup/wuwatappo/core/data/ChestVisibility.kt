package com.rainccup.wuwatappo.core.data

/**
 * 悬浮窗宝箱图标的显示策略：常开、常关、仅在可开启时显示。
 */
enum class ChestVisibility {
    ALWAYS,
    NEVER,
    READY,
}