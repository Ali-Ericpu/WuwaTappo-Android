package com.rainccup.wuwatappo.core.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class SettingsRepository(context: Context) {
    private val prefs = context.getSharedPreferences("wuwa_settings", Context.MODE_PRIVATE)

    private val darkThemeState = MutableStateFlow(prefs.getBoolean(KEY_DARK_THEME, false))
    val darkTheme: StateFlow<Boolean> = darkThemeState

    private val autoClaimState = MutableStateFlow(prefs.getBoolean(KEY_AUTO_CLAIM, false))
    val autoClaim: StateFlow<Boolean> = autoClaimState

    fun setDarkTheme(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DARK_THEME, enabled).apply()
        darkThemeState.value = enabled
    }

    fun setAutoClaim(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_CLAIM, enabled).apply()
        autoClaimState.value = enabled
    }

    private companion object {
        const val KEY_DARK_THEME = "dark_theme"
        const val KEY_AUTO_CLAIM = "auto_claim"
    }
}
