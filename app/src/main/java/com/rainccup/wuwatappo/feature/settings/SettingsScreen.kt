package com.rainccup.wuwatappo.feature.settings

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rainccup.wuwatappo.BuildConfig
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.data.ChestVisibility
import com.rainccup.wuwatappo.core.data.RootInputListener
import com.rainccup.wuwatappo.core.data.SessionRepository
import com.rainccup.wuwatappo.core.data.SettingsRepository
import com.rainccup.wuwatappo.core.data.TappoRepository
import com.rainccup.wuwatappo.core.designsystem.component.GhostButton
import com.rainccup.wuwatappo.core.designsystem.component.SectionLabel
import com.rainccup.wuwatappo.core.designsystem.component.SurfaceCard
import com.rainccup.wuwatappo.core.designsystem.component.ToastMessage
import com.rainccup.wuwatappo.core.designsystem.theme.successColor
import org.koin.compose.koinInject
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SwitchDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SliderPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private val PreferencePadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)

/**
 * 设置页。
 *
 * 页面按「账号 → 数据 → 悬浮窗 → 辅助功能 → 操作 → 反馈与诊断 → 关于」分组。
 * 反馈区把用户描述、设备状态和日志组合成一份可复制/分享/导出的报告；所有敏感
 * 字段（手机号、token、验证码）在生成报告前已经脱敏。
 */
@Composable
fun SettingsScreen(viewModel: SettingsViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val sessionRepository = koinInject<SessionRepository>()
    val session by sessionRepository.session.collectAsStateWithLifecycle()
    val uidLogin = session != null && session?.account?.phone.isNullOrBlank()
    val config by koinInject<TappoRepository>().config.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var accessibilityActive by remember { mutableStateOf(isClickAccessibilityEnabled(context)) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                accessibilityActive = isClickAccessibilityEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val accessoryRandomEnabled = !(state.randomCharacter && state.randomScope == "presets")
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        if (Settings.canDrawOverlays(context)) {
            viewModel.startOverlay()
        }
    }
    val updateNotificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        viewModel.downloadUpdate()
    }
    val overlayPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        if (Settings.canDrawOverlays(context)) {
            if (needsNotificationPermission(context)) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                viewModel.startOverlay()
            }
        } else {
            Toast.makeText(context, R.string.settings_overlay_permission_denied, Toast.LENGTH_SHORT)
                .show()
        }
    }
    var showFeedback by remember { mutableStateOf(false) }
    var showRedeem by remember { mutableStateOf(false) }
    val redeemState = rememberTextFieldState()
    val feedbackState = rememberTextFieldState()
    var showLogs by remember { mutableStateOf(false) }
    var logText by remember { mutableStateOf("") }
    var confirmClearLogs by remember { mutableStateOf(false) }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        uri?.let(viewModel::exportDiagnostics)
    }
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(density.density * 0.9f, density.fontScale),
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
        ) {
            Box(Modifier.fillMaxSize()) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
                ) {
                    Text(
                        stringResource(R.string.settings_title),
                        color = MiuixTheme.colorScheme.onBackground,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(16.dp))

                    SectionLabel(stringResource(R.string.settings_account))
                    Spacer(Modifier.height(8.dp))
                    SurfaceCard(Modifier.fillMaxWidth()) {
                        ValueRow(
                            title = stringResource(R.string.settings_account_name),
                            value = state.me?.nickname.orEmpty(),
                        )
                        if (uidLogin) {
                            ValueRow(
                                title = stringResource(R.string.settings_uid),
                                value = session?.player?.playerId?.toString().orEmpty()
                                    .ifBlank { state.me?.playerId.orEmpty() },
                            )
                        } else {
                            ValueRow(
                                title = stringResource(R.string.settings_phone),
                                value = maskedPhone(session?.account?.phone),
                            )
                        }
                        ValueRow(
                            title = stringResource(R.string.settings_server),
                            value = session?.player?.serverId.orEmpty()
                                .ifBlank { state.me?.serverId.orEmpty() },
                        )
                    }

                    Spacer(Modifier.height(18.dp))
                    SectionLabel(stringResource(R.string.settings_data))
                    Spacer(Modifier.height(8.dp))
                    SurfaceCard(Modifier.fillMaxWidth()) {
                        ValueRow(
                            title = stringResource(R.string.bag_title),
                            value = stringResource(R.string.settings_bag_count, state.bagCount),
                        )
                        ValueRow(
                            title = stringResource(R.string.settings_sync_status),
                            value = stringResource(
                                if (state.online) R.string.settings_connected else R.string.settings_disconnected
                            ),
                            valueColor = if (state.online) successColor() else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                        ValueRow(
                            title = stringResource(R.string.settings_server_time),
                            value = formatClock(state.me?.let { config?.serverTime } ?: 0),
                        )
                    }

                    Spacer(Modifier.height(18.dp))
                    SectionLabel(stringResource(R.string.settings_overlay))
                    Spacer(Modifier.height(8.dp))
                    SurfaceCard(Modifier.fillMaxWidth()) {
                        SwitchPreference(
                            title = stringResource(R.string.settings_overlay),
                            summary = stringResource(R.string.settings_overlay_desc),
                            checked = state.overlayEnabled,
                            onCheckedChange = { checked ->
                                when {
                                    !checked -> viewModel.stopOverlay()
                                    !Settings.canDrawOverlays(context) -> overlayPermissionLauncher.launch(
                                        Intent(
                                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                            "package:${context.packageName}".toUri(),
                                        )
                                    )
                                    needsNotificationPermission(context) ->
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    else -> viewModel.startOverlay()
                                }
                            },
                            switchColors = preferenceSwitchColors(),
                            insideMargin = PreferencePadding,
                        )
                        SliderPreference(
                            title = stringResource(R.string.settings_overlay_scale),
                            value = state.overlayScale,
                            onValueChange = viewModel::previewOverlayScale,
                            valueText = "${(state.overlayScale * 100).roundToInt()}%",
                            valueRange = SettingsRepository.MIN_OVERLAY_SCALE..SettingsRepository.MAX_OVERLAY_SCALE,
                            onValueChangeFinished = viewModel::commitOverlayScale,
                            insideMargin = PreferencePadding,
                        )
                        SliderPreference(
                            title = stringResource(R.string.settings_overlay_opacity),
                            value = state.overlayOpacity,
                            onValueChange = viewModel::setOverlayOpacity,
                            valueText = "${(state.overlayOpacity * 100).roundToInt()}%",
                            valueRange = 0.2f..1f,
                            insideMargin = PreferencePadding,
                        )
                        SliderPreference(
                            title = stringResource(R.string.settings_emote_chance),
                            value = state.emoteChance,
                            onValueChange = viewModel::setEmoteChance,
                            valueText = "${(state.emoteChance * 100).roundToInt()}%",
                            valueRange = 0f..1f,
                            insideMargin = PreferencePadding,
                        )
                        SwitchPreference(
                            title = stringResource(R.string.settings_overlay_touch_through),
                            summary = stringResource(R.string.settings_overlay_touch_through_desc),
                            checked = state.overlayTouchThrough,
                            onCheckedChange = viewModel::setOverlayTouchThrough,
                            switchColors = preferenceSwitchColors(),
                            insideMargin = PreferencePadding,
                        )
                        SwitchPreference(
                            title = stringResource(R.string.settings_overlay_auto_hide_fullscreen),
                            summary = stringResource(R.string.settings_overlay_auto_hide_fullscreen_desc),
                            checked = state.overlayAutoHideFullscreen,
                            onCheckedChange = viewModel::setOverlayAutoHideFullscreen,
                            switchColors = preferenceSwitchColors(),
                            insideMargin = PreferencePadding,
                        )
                        SwitchPreference(
                            title = stringResource(R.string.settings_overlay_show_chest_reward),
                            summary = stringResource(R.string.settings_overlay_show_chest_reward_desc),
                            checked = state.overlayShowChestReward,
                            onCheckedChange = viewModel::setOverlayShowChestReward,
                            switchColors = preferenceSwitchColors(),
                            insideMargin = PreferencePadding,
                        )
                        SwitchPreference(
                            title = stringResource(R.string.settings_overlay_notification),
                            summary = stringResource(R.string.settings_overlay_notification_desc),
                            checked = state.overlayNotification,
                            onCheckedChange = viewModel::setOverlayNotification,
                            switchColors = preferenceSwitchColors(),
                            insideMargin = PreferencePadding,
                        )
                        if (state.overlayEnabled) {
                            ArrowPreference(
                                title = stringResource(R.string.settings_overlay_move),
                                onClick = viewModel::enterOverlayEditMode,
                                insideMargin = PreferencePadding,
                            )
                        }
                        ArrowPreference(
                            title = stringResource(R.string.settings_overlay_reset),
                            onClick = viewModel::resetOverlayPosition,
                            insideMargin = PreferencePadding,
                        )

                        Text(
                            stringResource(R.string.settings_random_title),
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(
                                start = 16.dp,
                                end = 16.dp,
                                top = 12.dp,
                                bottom = 2.dp
                            ),
                        )
                        SwitchPreference(
                            title = stringResource(R.string.settings_random_character),
                            summary = stringResource(R.string.settings_random_character_desc),
                            checked = state.randomCharacter,
                            onCheckedChange = viewModel::setRandomCharacter,
                            switchColors = preferenceSwitchColors(),
                            insideMargin = PreferencePadding,
                        )
                        SwitchPreference(
                            title = stringResource(R.string.settings_random_accessory),
                            summary = if (accessoryRandomEnabled) {
                                stringResource(R.string.settings_random_accessory_desc)
                            } else {
                                stringResource(R.string.settings_random_accessory_locked)
                            },
                            checked = state.randomAccessory,
                            onCheckedChange = viewModel::setRandomAccessory,
                            enabled = accessoryRandomEnabled,
                            switchColors = preferenceSwitchColors(),
                            insideMargin = PreferencePadding,
                        )
                        OverlayDropdownPreference(
                            title = stringResource(R.string.settings_random_scope),
                            items = listOf(
                                stringResource(R.string.settings_random_scope_bag),
                                stringResource(R.string.settings_random_scope_presets),
                            ),
                            selectedIndex = if (state.randomScope == "presets") 1 else 0,
                            onSelectedIndexChange = { index ->
                                viewModel.setRandomScope(if (index == 1) "presets" else "bag")
                            },
                            insideMargin = PreferencePadding,
                        )
                        OverlayDropdownPreference(
                            title = stringResource(R.string.settings_chest_visibility),
                            items = listOf(
                                stringResource(R.string.settings_chest_visibility_always),
                                stringResource(R.string.settings_chest_visibility_never),
                                stringResource(R.string.settings_chest_visibility_ready),
                            ),
                            selectedIndex = state.chestVisibility.ordinal,
                            onSelectedIndexChange = { index ->
                                ChestVisibility.entries.getOrNull(index)?.let(viewModel::setChestVisibility)
                            },
                            insideMargin = PreferencePadding,
                        )
                        SwitchPreference(
                            title = stringResource(R.string.settings_show_click_count),
                            checked = state.showClickCount,
                            onCheckedChange = viewModel::setShowClickCount,
                            switchColors = preferenceSwitchColors(),
                            insideMargin = PreferencePadding,
                        )
                    }

                    Spacer(Modifier.height(18.dp))
                    SectionLabel(stringResource(R.string.settings_screen_click_section))
                    Spacer(Modifier.height(8.dp))
                    SurfaceCard(Modifier.fillMaxWidth()) {
                        SwitchPreference(
                            title = stringResource(R.string.settings_root_input),
                            summary = when (state.rootInputStatus) {
                                RootInputListener.Status.Starting -> stringResource(R.string.settings_root_starting)
                                RootInputListener.Status.Running -> stringResource(R.string.settings_root_running)
                                RootInputListener.Status.Error -> stringResource(R.string.settings_root_error)
                                RootInputListener.Status.Idle -> stringResource(R.string.settings_root_input_desc)
                            },
                            checked = state.rootInputEnabled,
                            onCheckedChange = viewModel::setRootInput,
                            switchColors = preferenceSwitchColors(),
                            insideMargin = PreferencePadding,
                        )
                        SwitchPreference(
                            title = stringResource(R.string.settings_screen_click),
                            summary = if (accessibilityActive) {
                                stringResource(R.string.settings_screen_click_desc)
                            } else {
                                stringResource(R.string.settings_screen_click_permission)
                            },
                            checked = state.screenClickListen && accessibilityActive,
                            onCheckedChange = { enabled ->
                                viewModel.setScreenClickListen(enabled)
                                if (enabled) {
                                    Toast.makeText(
                                        context,
                                        R.string.settings_screen_click_permission,
                                        Toast.LENGTH_LONG,
                                    ).show()
                                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                                }
                            },
                            switchColors = preferenceSwitchColors(),
                            insideMargin = PreferencePadding,
                        )
                    }

                    Spacer(Modifier.height(18.dp))
                    SectionLabel(stringResource(R.string.settings_actions))
                    Spacer(Modifier.height(8.dp))
                    SurfaceCard(Modifier.fillMaxWidth()) {
                        SwitchPreference(
                            title = stringResource(R.string.settings_dark_theme),
                            checked = state.darkTheme,
                            onCheckedChange = viewModel::setDarkTheme,
                            switchColors = preferenceSwitchColors(),
                            insideMargin = PreferencePadding,
                        )
                        SwitchPreference(
                            title = stringResource(R.string.settings_auto_claim),
                            checked = state.autoClaim,
                            onCheckedChange = viewModel::setAutoClaim,
                            switchColors = preferenceSwitchColors(),
                            insideMargin = PreferencePadding,
                        )
                        SwitchPreference(
                            title = stringResource(R.string.settings_auto_replenish_clicks),
                            summary = stringResource(R.string.settings_auto_replenish_clicks_desc),
                            checked = state.autoReplenishClicks,
                            onCheckedChange = viewModel::setAutoReplenishClicks,
                            switchColors = preferenceSwitchColors(),
                            insideMargin = PreferencePadding,
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    SurfaceCard(Modifier.fillMaxWidth()) {
                        ArrowPreference(
                            title = stringResource(R.string.settings_redeem),
                            summary = stringResource(R.string.settings_redeem_desc),
                            onClick = {
                                redeemState.setTextAndPlaceCursorAtEnd("")
                                viewModel.resetRedeem()
                                showRedeem = true
                            },
                            insideMargin = PreferencePadding,
                        )
                        ArrowPreference(
                            title = stringResource(R.string.settings_refresh_data),
                            onClick = viewModel::refresh,
                            insideMargin = PreferencePadding,
                        )
                        ArrowPreference(
                            title = stringResource(R.string.settings_clear_cache),
                            onClick = viewModel::clearImageCache,
                            insideMargin = PreferencePadding,
                        )
                        if (!state.me?.roomNo.isNullOrBlank()) {
                            ArrowPreference(
                                title = stringResource(
                                    R.string.settings_leave_room,
                                    state.me?.roomNo.orEmpty()
                                ),
                                onClick = viewModel::leaveRoom,
                                insideMargin = PreferencePadding,
                            )
                        }
                    }

                    Spacer(Modifier.height(18.dp))
                    SectionLabel(stringResource(R.string.settings_feedback_section))
                    Spacer(Modifier.height(8.dp))
                    SurfaceCard(Modifier.fillMaxWidth()) {
                        ArrowPreference(
                            title = stringResource(R.string.settings_feedback),
                            summary = stringResource(R.string.settings_feedback_desc),
                            onClick = { showFeedback = true },
                            insideMargin = PreferencePadding,
                        )
                        ArrowPreference(
                            title = stringResource(R.string.settings_qq_group),
                            summary = stringResource(R.string.settings_qq_group_desc),
                            onClick = viewModel::openQqGroup,
                            insideMargin = PreferencePadding,
                        )
                        ArrowPreference(
                            title = stringResource(R.string.settings_diagnostics_copy),
                            summary = stringResource(R.string.settings_diagnostics_copy_desc),
                            onClick = viewModel::copyDiagnostics,
                            insideMargin = PreferencePadding,
                        )
                        ArrowPreference(
                            title = stringResource(R.string.settings_diagnostics_share),
                            onClick = viewModel::shareDiagnostics,
                            insideMargin = PreferencePadding,
                        )
                        ArrowPreference(
                            title = stringResource(R.string.settings_diagnostics_export),
                            summary = stringResource(R.string.settings_diagnostics_export_desc),
                            onClick = { exportLauncher.launch(viewModel.newExportFileName()) },
                            insideMargin = PreferencePadding,
                        )
                        ArrowPreference(
                            title = stringResource(R.string.settings_diagnostics_view),
                            summary = stringResource(
                                R.string.settings_diagnostics_view_desc,
                                state.logCount,
                            ),
                            onClick = {
                                logText = viewModel.logSnapshot()
                                viewModel.refreshLogCount()
                                showLogs = true
                            },
                            insideMargin = PreferencePadding,
                        )
                        ArrowPreference(
                            title = stringResource(R.string.settings_diagnostics_clear),
                            onClick = { confirmClearLogs = true },
                            insideMargin = PreferencePadding,
                        )
                    }

                    Spacer(Modifier.height(18.dp))
                    SectionLabel(stringResource(R.string.settings_about))
                    Spacer(Modifier.height(8.dp))
                    SurfaceCard(Modifier.fillMaxWidth()) {
                        ValueRow(
                            title = stringResource(R.string.settings_version),
                            value = stringResource(
                                R.string.settings_version_value,
                                BuildConfig.VERSION_NAME
                            ),
                        )
                        ValueRow(
                            title = stringResource(R.string.settings_original_version),
                            value = stringResource(R.string.settings_original_version_value),
                        )
                        ArrowPreference(
                            title = stringResource(R.string.settings_github),
                            summary = stringResource(R.string.settings_github_link),
                            onClick = viewModel::openGithub,
                            insideMargin = PreferencePadding,
                        )
                        ArrowPreference(
                            title = stringResource(R.string.settings_check_update),
                            summary = if (state.update.checking) {
                                stringResource(R.string.settings_update_checking)
                            } else {
                                stringResource(
                                    R.string.settings_update_current,
                                    BuildConfig.VERSION_NAME,
                                )
                            },
                            onClick = viewModel::checkUpdate,
                            insideMargin = PreferencePadding,
                        )
                    }
                    Spacer(Modifier.height(18.dp))
                    GhostButton(
                        text = stringResource(R.string.settings_logout),
                        onClick = viewModel::logout,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(24.dp))
                }

                ToastMessage(
                    message = state.message,
                    onConsumed = viewModel::clearMessage,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 110.dp),
                )
            }
        }
    }

    if (showFeedback) {
        FeedbackDialog(
            state = feedbackState,
            busy = state.diagnosticsBusy,
            onDismiss = { showFeedback = false },
            onSubmit = {
                viewModel.openFeedback(feedbackState.text.toString())
                showFeedback = false
            },
        )
    }
    if (showLogs) {
        LogViewerDialog(
            text = logText,
            busy = state.diagnosticsBusy,
            onDismiss = { showLogs = false },
            onCopy = { viewModel.copyLogText(logText) },
            onShare = { viewModel.shareLogText(logText) },
        )
    }
    if (showRedeem) {
        RedeemDialog(
            state = redeemState,
            busy = state.redeemBusy,
            success = state.redeemSuccess,
            result = state.redeemResult,
            onDismiss = { showRedeem = false },
            onSubmit = { viewModel.redeemCode(redeemState.text.toString()) },
        )
    }
    if (confirmClearLogs) {
        ClearLogsDialog(
            onDismiss = { confirmClearLogs = false },
            onConfirm = {
                confirmClearLogs = false
                logText = ""
                viewModel.clearDiagnostics()
            },
        )
    }
    if (state.update.visible) state.update.release?.let { release ->
        UpdateDialog(
            release = release,
            currentVersion = BuildConfig.VERSION_NAME,
            downloading = state.update.downloading,
            progress = state.update.progress,
            downloaded = state.update.downloaded,
            onDismiss = viewModel::dismissUpdate,
            onMinimize = viewModel::minimizeUpdate,
            onCancelDownload = viewModel::cancelUpdateDownload,
            onDownload = {
                if (needsNotificationPermission(context)) {
                    updateNotificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    viewModel.downloadUpdate()
                }
            },
            onInstall = viewModel::installUpdate,
        )
    }
}

@Composable
private fun ValueRow(
    title: String,
    value: String,
    valueColor: Color = MiuixTheme.colorScheme.onSurface,
) {
    var fontSize by remember(value) { mutableFloatStateOf(13.0f) }
    BasicComponent(
        title = title,
        endActions = {
            Text(
                value,
                color = valueColor,
                fontSize = fontSize.sp,
                maxLines = 1,
                overflow = TextOverflow.Visible,
                onTextLayout = { textLayout ->
                    if (textLayout.hasVisualOverflow && fontSize > 8f) {
                        fontSize = (fontSize - 0.5f).coerceAtLeast(8f)
                    }
                }
            )
        },
        insideMargin = PreferencePadding,
    )
}

@Composable
private fun preferenceSwitchColors() = SwitchDefaults.switchColors(
    checkedThumbColor = MiuixTheme.colorScheme.onPrimary,
    checkedTrackColor = MiuixTheme.colorScheme.primary,
    uncheckedThumbColor = MiuixTheme.colorScheme.onSurfaceVariantSummary,
    uncheckedTrackColor = MiuixTheme.colorScheme.secondaryContainerVariant,
)

private fun needsNotificationPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) != PackageManager.PERMISSION_GRANTED

private fun isClickAccessibilityEnabled(context: Context): Boolean {
    val manager = context.getSystemService(AccessibilityManager::class.java) ?: return false
    return manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        .any { info ->
            val serviceInfo = info.resolveInfo.serviceInfo
            serviceInfo.packageName == context.packageName &&
                    serviceInfo.name.endsWith("ClickAccessibilityService")
        }
}

private fun maskedPhone(phone: String?): String {
    if (phone.isNullOrBlank() || phone.length < 7) return phone.orEmpty()
    return "${phone.take(2)}*******${phone.takeLast(2)}"
}

private fun formatClock(ms: Long): String {
    if (ms <= 0) return "--:--"
    val date = Date(ms)
    val format = SimpleDateFormat("HH:mm", Locale.getDefault())
    return format.format(date)
}