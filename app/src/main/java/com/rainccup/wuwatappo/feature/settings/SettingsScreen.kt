package com.rainccup.wuwatappo.feature.settings

import android.Manifest
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
import com.rainccup.wuwatappo.core.designsystem.component.LocalTappoBackdrop
import com.rainccup.wuwatappo.core.designsystem.component.LocalTappoWindowBackdrop
import com.rainccup.wuwatappo.core.designsystem.component.TappoCardItem
import com.rainccup.wuwatappo.core.designsystem.component.TappoCardSegment
import com.rainccup.wuwatappo.core.designsystem.component.TappoMessageEffect
import com.rainccup.wuwatappo.core.designsystem.component.TappoPage
import com.rainccup.wuwatappo.core.designsystem.component.TappoSecondaryButton
import com.rainccup.wuwatappo.core.designsystem.component.groupedTappoCards
import com.rainccup.wuwatappo.core.designsystem.component.rememberTappoBackdrop
import com.rainccup.wuwatappo.core.designsystem.component.tappoPageContentPadding
import com.rainccup.wuwatappo.core.designsystem.component.tappoPageScroll
import com.rainccup.wuwatappo.core.system.isClickAccessibilityEnabled
import com.rainccup.wuwatappo.core.system.needsNotificationPermission
import org.koin.compose.koinInject
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SliderPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

/**
 * 设置页。
 *
 * 页面按「账号与数据 → 悬浮窗 → 自动化 → 通用 → 辅助功能 → 反馈与诊断 → 关于」分组；
 * 账号信息压缩为摘要行，只有「悬浮窗」与「反馈与诊断」两个长分组默认收起；
 * 点击标题后在同一个 TappoCardSegment 内用 AnimatedContent 从标题切换为正文，容器高度从上往下展开。
 * 其余卡片通过 groupedTappoCards 拆成独立 lazy item，行与行之间用 squircle 圆角无缝衔接。
 */
@Composable
fun SettingsScreen(viewModel: SettingsViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val sessionRepository = koinInject<SessionRepository>()
    val session by sessionRepository.session.collectAsStateWithLifecycle()
    val uidLogin = session != null && session?.account?.phone.isNullOrBlank()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val backdrop = rememberTappoBackdrop()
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
    var overlayExpanded by rememberSaveable { mutableStateOf(false) }
    var feedbackExpanded by rememberSaveable { mutableStateOf(false) }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        uri?.let(viewModel::exportDiagnostics)
    }
    TappoPage(
        title = stringResource(R.string.settings_title),
        backdrop = backdrop,
    ) { innerPadding ->
        Box(Modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().tappoPageScroll(),
                overscrollEffect = null,
                contentPadding = tappoPageContentPadding(
                    innerPadding = innerPadding,
                    horizontal = 0.dp,
                    top = 0.dp,
                    bottom = 24.dp,
                ),
            ) {
                item(key = "accountDataTitle") {
                    SmallTitle(stringResource(R.string.settings_account_data))
                }
                groupedTappoCards(
                    keyPrefix = "accountData",
                    items = buildList {
                        add(
                            TappoCardItem("account") {
                                val credential = if (uidLogin) {
                                    session?.player?.playerId?.toString().orEmpty()
                                        .ifBlank { state.me?.playerId.orEmpty() }
                                } else {
                                    maskedPhone(session?.account?.phone)
                                }
                                val credentialLabel = stringResource(
                                    if (uidLogin) R.string.settings_uid else R.string.settings_phone,
                                )
                                InfoRow(
                                    title = stringResource(R.string.settings_account),
                                    summary = listOfNotNull(
                                        state.me?.nickname?.takeIf { it.isNotBlank() },
                                        credential.takeIf { it.isNotBlank() }
                                            ?.let { "$credentialLabel $it" },
                                    ).joinToString(" · "),
                                )
                            },
                        )
                        add(
                            TappoCardItem("data") {
                                InfoRow(
                                    title = stringResource(R.string.settings_data),
                                    summary = listOf(
                                        stringResource(R.string.bag_title) + " " +
                                            stringResource(R.string.settings_bag_count, state.bagCount),
                                        stringResource(
                                            if (state.online) R.string.settings_connected
                                            else R.string.settings_disconnected,
                                        ),
                                    ).joinToString(" · "),
                                )
                            },
                        )
                        add(
                            TappoCardItem("loginDevices") {
                                ArrowPreference(
                                    title = stringResource(R.string.login_devices_title),
                                    summary = stringResource(R.string.login_devices_tip),
                                    onClick = viewModel::openLoginDevices,
                                )
                            },
                        )
                        if (state.deviceSleeping) {
                            add(
                                TappoCardItem("activateDevice") {
                                    ArrowPreference(
                                        title = stringResource(R.string.device_activate),
                                        summary = if (state.deviceActivating) {
                                            stringResource(R.string.login_devices_loading)
                                        } else {
                                            stringResource(R.string.device_activate_desc)
                                        },
                                        onClick = viewModel::activateDevice,
                                    )
                                },
                            )
                        }
                    },
                    outerBottomPadding = 12.dp,
                )
                item(key = "overlaySectionTitle") {
                    SmallTitle(text = stringResource(R.string.settings_overlay))
                }
                item(key = "overlaySection") {
                    val overlayItems = buildList {
                        add(
                            TappoCardItem("overlaySwitch") {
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
                                                ),
                                            )
                                            needsNotificationPermission(context) ->
                                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                            else -> viewModel.startOverlay()
                                        }
                                    },
                                )
                            },
                        )
                        if (state.overlayEnabled) {
                            add(
                                TappoCardItem("moveOverlay") {
                                    ArrowPreference(
                                        title = stringResource(R.string.settings_overlay_move),
                                        onClick = viewModel::enterOverlayEditMode,
                                    )
                                },
                            )
                        }
                        add(
                            TappoCardItem("overlayScale") {
                                SliderPreference(
                                    title = stringResource(R.string.settings_overlay_scale),
                                    value = state.overlayScale,
                                    onValueChange = viewModel::previewOverlayScale,
                                    valueText = "${(state.overlayScale * 100).roundToInt()}%",
                                    valueRange = SettingsRepository.MIN_OVERLAY_SCALE..SettingsRepository.MAX_OVERLAY_SCALE,
                                    onValueChangeFinished = viewModel::commitOverlayScale,
                                )
                            },
                        )
                        add(
                            TappoCardItem("overlayOpacity") {
                                SliderPreference(
                                    title = stringResource(R.string.settings_overlay_opacity),
                                    value = state.overlayOpacity,
                                    onValueChange = viewModel::setOverlayOpacity,
                                    valueText = "${(state.overlayOpacity * 100).roundToInt()}%",
                                    valueRange = 0.2f..1f,
                                )
                            },
                        )
                        add(
                            TappoCardItem("emoteChance") {
                                SliderPreference(
                                    title = stringResource(R.string.settings_emote_chance),
                                    value = state.emoteChance,
                                    onValueChange = viewModel::setEmoteChance,
                                    valueText = "${(state.emoteChance * 100).roundToInt()}%",
                                    valueRange = 0f..1f,
                                )
                            },
                        )
                        add(
                            TappoCardItem("chestVisibility") {
                                GlassDropdownPreference(
                                    title = stringResource(R.string.settings_chest_visibility),
                                    items = listOf(
                                        stringResource(R.string.settings_chest_visibility_always),
                                        stringResource(R.string.settings_chest_visibility_never),
                                        stringResource(R.string.settings_chest_visibility_ready),
                                    ),
                                    selectedIndex = state.chestVisibility.ordinal,
                                    backdrop = LocalTappoWindowBackdrop.current ?: LocalTappoBackdrop.current,
                                    onSelectedIndexChange = { index ->
                                        ChestVisibility.entries.getOrNull(index)?.let(viewModel::setChestVisibility)
                                    },
                                )
                            },
                        )
                        add(
                            TappoCardItem("showClickCount") {
                                SwitchPreference(
                                    title = stringResource(R.string.settings_show_click_count),
                                    checked = state.showClickCount,
                                    onCheckedChange = viewModel::setShowClickCount,
                                )
                            },
                        )
                        add(
                            TappoCardItem("touchThrough") {
                                SwitchPreference(
                                    title = stringResource(R.string.settings_overlay_touch_through),
                                    summary = stringResource(R.string.settings_overlay_touch_through_desc),
                                    checked = state.overlayTouchThrough,
                                    onCheckedChange = viewModel::setOverlayTouchThrough,
                                )
                            },
                        )
                        add(
                            TappoCardItem("autoHideFullscreen") {
                                SwitchPreference(
                                    title = stringResource(R.string.settings_overlay_auto_hide_fullscreen),
                                    summary = stringResource(R.string.settings_overlay_auto_hide_fullscreen_desc),
                                    checked = state.overlayAutoHideFullscreen,
                                    onCheckedChange = viewModel::setOverlayAutoHideFullscreen,
                                )
                            },
                        )
                        add(
                            TappoCardItem("showChestReward") {
                                SwitchPreference(
                                    title = stringResource(R.string.settings_overlay_show_chest_reward),
                                    summary = stringResource(R.string.settings_overlay_show_chest_reward_desc),
                                    checked = state.overlayShowChestReward,
                                    onCheckedChange = viewModel::setOverlayShowChestReward,
                                )
                            },
                        )
                        add(
                            TappoCardItem("overlayNotification") {
                                SwitchPreference(
                                    title = stringResource(R.string.settings_overlay_notification),
                                    summary = stringResource(R.string.settings_overlay_notification_desc),
                                    checked = state.overlayNotification,
                                    onCheckedChange = viewModel::setOverlayNotification,
                                )
                            },
                        )
                        add(
                            TappoCardItem("resetOverlay") {
                                ArrowPreference(
                                    title = stringResource(R.string.settings_overlay_reset),
                                    onClick = viewModel::resetOverlayPosition,
                                )
                            },
                        )
                    }
                    TappoCardSegment(
                        isFirst = true,
                        isLast = true,
                        outerBottomPadding = 12.dp,
                    ) {
                        AnimatedContent(
                            targetState = overlayExpanded,
                            transitionSpec = {
                                fadeIn(animationSpec = tween(180)) togetherWith
                                    fadeOut(animationSpec = tween(120))
                            },
                            label = "overlaySection",
                        ) { expanded ->
                            Column(Modifier.fillMaxWidth()) {
                                if (expanded) {
                                    overlayItems.forEach { it.content.invoke(this) }
                                } else {
                                    SettingsSectionHeader(
                                        title = stringResource(R.string.settings_overlay),
                                        onExpand = { overlayExpanded = true },
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "automationTitle") { SmallTitle(stringResource(R.string.settings_automation)) }
                groupedTappoCards(
                    keyPrefix = "automation",
                    items = listOf(
                        TappoCardItem("randomCharacter") {
                            SwitchPreference(
                                title = stringResource(R.string.settings_random_character),
                                summary = stringResource(R.string.settings_random_character_desc),
                                checked = state.randomCharacter,
                                onCheckedChange = viewModel::setRandomCharacter,
                            )
                        },
                        TappoCardItem("randomAccessory") {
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
                            )
                        },
                        TappoCardItem("randomScope") {
                            GlassDropdownPreference(
                                title = stringResource(R.string.settings_random_scope),
                                items = listOf(
                                    stringResource(R.string.settings_random_scope_bag),
                                    stringResource(R.string.settings_random_scope_presets),
                                ),
                                selectedIndex = if (state.randomScope == "presets") 1 else 0,
                                backdrop = LocalTappoWindowBackdrop.current ?: LocalTappoBackdrop.current,
                                onSelectedIndexChange = { index ->
                                    viewModel.setRandomScope(if (index == 1) "presets" else "bag")
                                },
                            )
                        },
                        TappoCardItem("autoClaim") {
                            SwitchPreference(
                                title = stringResource(R.string.settings_auto_claim),
                                checked = state.autoClaim,
                                onCheckedChange = viewModel::setAutoClaim,
                            )
                        },
                        TappoCardItem("autoReplenish") {
                            SwitchPreference(
                                title = stringResource(R.string.settings_auto_replenish_clicks),
                                summary = stringResource(R.string.settings_auto_replenish_clicks_desc),
                                checked = state.autoReplenishClicks,
                                onCheckedChange = viewModel::setAutoReplenishClicks,
                            )
                        },
                    ),
                    outerBottomPadding = 12.dp,
                )

                item(key = "accessibilityTitle") {
                    SmallTitle(stringResource(R.string.settings_screen_click_section))
                }
                groupedTappoCards(
                    keyPrefix = "accessibility",
                    items = listOf(
                        TappoCardItem("rootInput") {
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
                            )
                        },
                        TappoCardItem("screenClick") {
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
                            )
                        },
                    ),
                    outerBottomPadding = 12.dp,
                )

                item(key = "actionsTitle") { SmallTitle(stringResource(R.string.settings_general)) }
                groupedTappoCards(
                    keyPrefix = "actions",
                    items = buildList {
                        add(
                            TappoCardItem("darkTheme") {
                                SwitchPreference(
                                    title = stringResource(R.string.settings_dark_theme),
                                    checked = state.darkTheme,
                                    onCheckedChange = viewModel::setDarkTheme,
                                )
                            },
                        )
                        add(
                            TappoCardItem("redeem") {
                                ArrowPreference(
                                    title = stringResource(R.string.settings_redeem),
                                    summary = stringResource(R.string.settings_redeem_desc),
                                    onClick = {
                                        redeemState.setTextAndPlaceCursorAtEnd("")
                                        viewModel.resetRedeem()
                                        showRedeem = true
                                    },
                                )
                            },
                        )
                        add(
                            TappoCardItem("refreshData") {
                                ArrowPreference(
                                    title = stringResource(R.string.settings_refresh_data),
                                    onClick = viewModel::refresh,
                                )
                            },
                        )
                        add(
                            TappoCardItem("clearCache") {
                                ArrowPreference(
                                    title = stringResource(R.string.settings_clear_cache),
                                    onClick = viewModel::clearImageCache,
                                )
                            },
                        )
                        if (!state.me?.roomNo.isNullOrBlank()) {
                            add(
                                TappoCardItem("leaveRoom") {
                                    ArrowPreference(
                                        title = stringResource(
                                            R.string.settings_leave_room,
                                            state.me?.roomNo.orEmpty(),
                                        ),
                                        onClick = viewModel::leaveRoom,
                                    )
                                },
                            )
                        }
                    },
                    outerBottomPadding = 12.dp,
                )

                item(key = "feedbackSectionTitle") {
                    SmallTitle(text = stringResource(R.string.feedback_title))
                }
                item(key = "feedbackSection") {
                    val feedbackItems = listOf(
                        TappoCardItem("feedback") {
                            ArrowPreference(
                                title = stringResource(R.string.settings_feedback),
                                summary = stringResource(R.string.settings_feedback_desc),
                                onClick = { showFeedback = true },
                            )
                        },
                        TappoCardItem("qqGroup") {
                            ArrowPreference(
                                title = stringResource(R.string.settings_qq_group),
                                summary = stringResource(R.string.settings_qq_group_desc),
                                onClick = viewModel::openQqGroup,
                            )
                        },
                        TappoCardItem("copyDiagnostics") {
                            ArrowPreference(
                                title = stringResource(R.string.settings_diagnostics_copy),
                                summary = stringResource(R.string.settings_diagnostics_copy_desc),
                                onClick = viewModel::copyDiagnostics,
                            )
                        },
                        TappoCardItem("shareDiagnostics") {
                            ArrowPreference(
                                title = stringResource(R.string.settings_diagnostics_share),
                                onClick = viewModel::shareDiagnostics,
                            )
                        },
                        TappoCardItem("exportDiagnostics") {
                            ArrowPreference(
                                title = stringResource(R.string.settings_diagnostics_export),
                                summary = stringResource(R.string.settings_diagnostics_export_desc),
                                onClick = { exportLauncher.launch(viewModel.newExportFileName()) },
                            )
                        },
                        TappoCardItem("viewLogs") {
                            ArrowPreference(
                                title = stringResource(R.string.settings_diagnostics_view),
                                summary = stringResource(R.string.settings_diagnostics_view_desc, state.logCount),
                                onClick = {
                                    logText = viewModel.logSnapshot()
                                    viewModel.refreshLogCount()
                                    showLogs = true
                                },
                            )
                        },
                        TappoCardItem("clearLogs") {
                            ArrowPreference(
                                title = stringResource(R.string.settings_diagnostics_clear),
                                onClick = { confirmClearLogs = true },
                            )
                        },
                    )
                    TappoCardSegment(
                        isFirst = true,
                        isLast = true,
                        outerBottomPadding = 12.dp,
                    ) {
                        AnimatedContent(
                            targetState = feedbackExpanded,
                            transitionSpec = {
                                fadeIn(animationSpec = tween(180)) togetherWith
                                    fadeOut(animationSpec = tween(120))
                            },
                            label = "feedbackSection",
                        ) { expanded ->
                            Column(Modifier.fillMaxWidth()) {
                                if (expanded) {
                                    feedbackItems.forEach { it.content.invoke(this) }
                                } else {
                                    SettingsSectionHeader(
                                        title = stringResource(R.string.settings_feedback_section),
                                        onExpand = { feedbackExpanded = true },
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "aboutTitle") {
                    SmallTitle(stringResource(R.string.settings_about))
                }
                groupedTappoCards(
                    keyPrefix = "about",
                    items = listOf(
                        TappoCardItem("version") {
                            ValueRow(
                                title = stringResource(R.string.settings_version),
                                value = stringResource(R.string.settings_version_value, BuildConfig.VERSION_NAME),
                            )
                        },
                        TappoCardItem("originalVersion") {
                            ValueRow(
                                title = stringResource(R.string.settings_original_version),
                                value = stringResource(R.string.settings_original_version_value),
                            )
                        },
                        TappoCardItem("github") {
                            ArrowPreference(
                                title = stringResource(R.string.settings_github),
                                summary = stringResource(R.string.settings_github_link),
                                onClick = viewModel::openGithub,
                            )
                        },
                        TappoCardItem("checkUpdate") {
                            ArrowPreference(
                                title = stringResource(R.string.settings_check_update),
                                summary = if (state.update.checking) {
                                    stringResource(R.string.settings_update_checking)
                                } else {
                                    stringResource(R.string.settings_update_current, BuildConfig.VERSION_NAME)
                                },
                                onClick = viewModel::checkUpdate,
                            )
                        },
                    ),
                    outerBottomPadding = 12.dp,
                )

                item(key = "logout") {
                    TappoSecondaryButton(
                        text = stringResource(R.string.settings_logout),
                        onClick = viewModel::logout,
                        enabled = !state.loggingOut,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                    )
                }
            }

            TappoMessageEffect(
                message = state.message,
                onConsumed = viewModel::clearMessage,
            )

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
            if (state.deviceList.visible) {
                LoginDevicesDialog(
                    state = state.deviceList,
                    currentDeviceId = state.currentDeviceId,
                    onDismiss = viewModel::dismissLoginDevices,
                    onRefresh = viewModel::refreshLoginDevices,
                    onRemove = { device -> viewModel.removeLoginDevice(device.deviceId) },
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
        }
    }
}

@Composable
private fun SettingsSectionHeader(
    title: String,
    onExpand: () -> Unit,
) {
    ArrowPreference(
        title = title,
        summary = stringResource(R.string.settings_section_expand),
        onClick = onExpand,
    )
}

@Composable
private fun InfoRow(title: String, summary: String) {
    BasicComponent(title = title, summary = summary)
}

@Composable
private fun ValueRow(
    title: String,
    value: String,
    valueColor: Color = MiuixTheme.colorScheme.onSurfaceContainer,
    summary: String? = null,
) {
    BasicComponent(
        title = title,
        summary = summary,
        endActions = {
            Text(
                text = value,
                color = valueColor,
                style = MiuixTheme.textStyles.body2,
                textAlign = TextAlign.End,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        },
    )
}

private fun maskedPhone(phone: String?): String {
    if (phone.isNullOrBlank() || phone.length < 7) return phone.orEmpty()
    return "${phone.take(2)}*******${phone.takeLast(2)}"
}
