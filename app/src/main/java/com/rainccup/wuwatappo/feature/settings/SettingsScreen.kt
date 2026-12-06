package com.rainccup.wuwatappo.feature.settings

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.view.accessibility.AccessibilityManager
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import androidx.compose.ui.window.Dialog
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rainccup.wuwatappo.BuildConfig
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.data.AssetResolver
import com.rainccup.wuwatappo.core.data.RootInputListener
import com.rainccup.wuwatappo.core.data.SettingsRepository
import com.rainccup.wuwatappo.core.data.SessionRepository
import com.rainccup.wuwatappo.core.data.TappoRepository
import com.rainccup.wuwatappo.core.designsystem.component.Chip
import com.rainccup.wuwatappo.core.designsystem.component.GhostButton
import com.rainccup.wuwatappo.core.designsystem.component.KeyValueRow
import com.rainccup.wuwatappo.core.designsystem.component.RemoteImage
import com.rainccup.wuwatappo.core.designsystem.component.SectionLabel
import com.rainccup.wuwatappo.core.designsystem.component.SurfaceCard
import com.rainccup.wuwatappo.core.designsystem.component.ToastMessage
import com.rainccup.wuwatappo.core.designsystem.theme.rarityColor
import com.rainccup.wuwatappo.core.model.Preset
import org.koin.compose.koinInject

@Composable
fun SettingsScreen(viewModel: SettingsViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val resolver = koinInject<AssetResolver>()
    val sessionRepository = koinInject<SessionRepository>()
    val session by sessionRepository.session.collectAsStateWithLifecycle()
    val config by koinInject<TappoRepository>().config.collectAsStateWithLifecycle()
    var showPresets by remember { mutableStateOf(false) }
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
    val overlayPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        if (Settings.canDrawOverlays(context)) {
            viewModel.startOverlay()
        } else {
            Toast.makeText(context, R.string.settings_overlay_permission_denied, Toast.LENGTH_SHORT)
                .show()
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            Text(
                stringResource(R.string.settings_title),
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(16.dp))

            SectionLabel(stringResource(R.string.settings_account))
            Spacer(Modifier.height(8.dp))
            SurfaceCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                    KeyValueRow(
                        stringResource(R.string.settings_account_name),
                        state.me?.nickname.orEmpty()
                    )
                    KeyValueRow(
                        stringResource(R.string.settings_phone),
                        maskedPhone(session?.account?.phone)
                    )
                    KeyValueRow(
                        stringResource(R.string.settings_server),
                        session?.player?.serverId.orEmpty()
                            .ifBlank { state.me?.serverId.orEmpty() },
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
            SectionLabel(stringResource(R.string.settings_data))
            Spacer(Modifier.height(8.dp))
            SurfaceCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                    KeyValueRow(
                        stringResource(R.string.bag_title),
                        stringResource(R.string.settings_bag_count, state.bagCount),
                    )
                    KeyValueRow(
                        stringResource(R.string.settings_sync_status),
                        stringResource(if (state.online) R.string.settings_connected else R.string.settings_disconnected),
                        valueColor = if (state.online) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    KeyValueRow(
                        stringResource(R.string.settings_server_time),
                        formatClock(state.me?.let { config?.serverTime } ?: 0),
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
            SectionLabel(stringResource(R.string.settings_overlay))
            Spacer(Modifier.height(8.dp))
            SurfaceCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                    ToggleRow(
                        label = stringResource(R.string.settings_overlay),
                        subtitle = stringResource(R.string.settings_overlay_desc),
                        checked = state.overlayEnabled,
                        onChange = { checked ->
                            when {
                                !checked -> viewModel.stopOverlay()
                                Settings.canDrawOverlays(context) -> viewModel.startOverlay()
                                else -> overlayPermissionLauncher.launch(
                                    Intent(
                                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        "package:${context.packageName}".toUri(),
                                    )
                                )
                            }
                        },
                    )
                    Spacer(Modifier.height(4.dp))
                    SliderRow(
                        label = stringResource(R.string.settings_overlay_width),
                        valueText = "${state.overlayWidthDp}dp",
                        value = state.overlayWidthDp.toFloat(),
                        range = SettingsRepository.MIN_OVERLAY_WIDTH_DP.toFloat()..SettingsRepository.MAX_OVERLAY_WIDTH_DP.toFloat(),
                    ) { viewModel.setOverlayWidth((it / 10f).roundToInt() * 10) }
                    SliderRow(
                        label = stringResource(R.string.settings_overlay_height),
                        valueText = "${state.overlayHeightDp}dp",
                        value = state.overlayHeightDp.toFloat(),
                        range = SettingsRepository.MIN_OVERLAY_HEIGHT_DP.toFloat()..SettingsRepository.MAX_OVERLAY_HEIGHT_DP.toFloat(),
                    ) { viewModel.setOverlayHeight((it / 10f).roundToInt() * 10) }
                    SliderRow(
                        label = stringResource(R.string.settings_overlay_opacity),
                        valueText = "${(state.overlayOpacity * 100).roundToInt()}%",
                        value = state.overlayOpacity,
                        range = 0.2f..1f,
                    ) { viewModel.setOverlayOpacity(it) }
                    SliderRow(
                        label = stringResource(R.string.settings_emote_chance),
                        valueText = "${(state.emoteChance * 100).roundToInt()}%",
                        value = state.emoteChance,
                        range = 0f..1f,
                    ) { viewModel.setEmoteChance(it) }
                    ToggleRow(
                        label = stringResource(R.string.settings_overlay_touch_through),
                        subtitle = stringResource(R.string.settings_overlay_touch_through_desc),
                        checked = state.overlayTouchThrough,
                        onChange = viewModel::setOverlayTouchThrough,
                    )
                    if (state.overlayEnabled) {
                        ActionRow(
                            stringResource(R.string.settings_overlay_move),
                            viewModel::enterOverlayEditMode
                        )
                    }
                    ActionRow(
                        stringResource(R.string.settings_overlay_reset),
                        viewModel::resetOverlayPosition
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.settings_random_title),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                    )
                    ToggleRow(
                        label = stringResource(R.string.settings_random_character),
                        subtitle = stringResource(R.string.settings_random_character_desc),
                        checked = state.randomCharacter,
                        onChange = viewModel::setRandomCharacter,
                    )
                    ToggleRow(
                        label = stringResource(R.string.settings_random_accessory),
                        subtitle = if (accessoryRandomEnabled) {
                            stringResource(R.string.settings_random_accessory_desc)
                        } else {
                            stringResource(R.string.settings_random_accessory_locked)
                        },
                        checked = state.randomAccessory,
                        enabled = accessoryRandomEnabled,
                        onChange = viewModel::setRandomAccessory,
                    )
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stringResource(R.string.settings_random_scope),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 13.sp,
                            modifier = Modifier.weight(1f),
                        )
                        Chip(
                            stringResource(R.string.settings_random_scope_bag),
                            state.randomScope == "bag",
                        ) { viewModel.setRandomScope("bag") }
                        Spacer(Modifier.width(6.dp))
                        Chip(
                            stringResource(R.string.settings_random_scope_presets),
                            state.randomScope == "presets",
                        ) { viewModel.setRandomScope("presets") }
                    }
                    ToggleRow(
                        label = stringResource(R.string.settings_show_click_count),
                        subtitle = stringResource(R.string.settings_show_click_count_desc),
                        checked = state.showClickCount,
                        onChange = viewModel::setShowClickCount,
                    )
                    ToggleRow(
                        label = stringResource(R.string.settings_always_show_chest),
                        subtitle = stringResource(R.string.settings_always_show_chest_desc),
                        checked = state.alwaysShowChest,
                        onChange = viewModel::setAlwaysShowChest,
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
            SectionLabel(stringResource(R.string.settings_screen_click_section))
            Spacer(Modifier.height(8.dp))
            SurfaceCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                    ToggleRow(
                        label = stringResource(R.string.settings_root_input),
                        subtitle = when (state.rootInputStatus) {
                            RootInputListener.Status.Starting -> stringResource(R.string.settings_root_starting)
                            RootInputListener.Status.Running -> stringResource(R.string.settings_root_running)
                            RootInputListener.Status.Error -> stringResource(R.string.settings_root_error)
                            RootInputListener.Status.Idle -> stringResource(R.string.settings_root_input_desc)
                        },
                        checked = state.rootInputEnabled,
                        onChange = viewModel::setRootInput,
                    )
                    ToggleRow(
                        label = stringResource(R.string.settings_screen_click),
                        subtitle = if (accessibilityActive) {
                            stringResource(R.string.settings_screen_click_desc)
                        } else {
                            stringResource(R.string.settings_screen_click_permission)
                        },
                        checked = state.screenClickListen && accessibilityActive,
                        onChange = { enabled ->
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
                }
            }

            Spacer(Modifier.height(18.dp))
            SectionLabel(stringResource(R.string.settings_actions))
            Spacer(Modifier.height(8.dp))
            SurfaceCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                    ToggleRow(
                        stringResource(R.string.settings_dark_theme),
                        state.darkTheme,
                        viewModel::setDarkTheme,
                    )
                    ToggleRow(
                        stringResource(R.string.settings_auto_claim),
                        state.autoClaim,
                        viewModel::setAutoClaim,
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            ActionRow(stringResource(R.string.settings_refresh_data), viewModel::refresh)
            ActionRow(stringResource(R.string.settings_presets)) {
                viewModel.loadPresets()
                showPresets = true
            }
            ActionRow(stringResource(R.string.settings_clear_cache), viewModel::clearImageCache)
            if (!state.me?.roomNo.isNullOrBlank()) {
                ActionRow(
                    stringResource(R.string.settings_leave_room, state.me?.roomNo.orEmpty()),
                    viewModel::leaveRoom,
                )
            }

            Spacer(Modifier.height(18.dp))
            SectionLabel(stringResource(R.string.settings_about))
            Spacer(Modifier.height(8.dp))
            SurfaceCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                    KeyValueRow(
                        stringResource(R.string.settings_version),
                        stringResource(R.string.settings_version_value, BuildConfig.VERSION_NAME),
                    )
                    KeyValueRow(
                        stringResource(R.string.settings_original_version),
                        stringResource(R.string.settings_original_version_value),
                    )
                    KeyValueRow(
                        key = stringResource(R.string.settings_github),
                        value = "›",
                        valueFontSize = 16.sp,
                        valueColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.clickable { viewModel.openGithub() }
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                stringResource(R.string.settings_about_text),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 10.sp,
                lineHeight = 16.sp,
            )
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
                .padding(bottom = 18.dp),
        )
    }

    if (showPresets) {
        PresetsDialog(
            presets = state.presets,
            resolver = resolver,
            onDismiss = { showPresets = false },
        )
    }
}

private fun isClickAccessibilityEnabled(context: Context): Boolean {
    val manager = context.getSystemService(AccessibilityManager::class.java) ?: return false
    return manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        .any { info ->
            val serviceInfo = info.resolveInfo.serviceInfo
            serviceInfo.packageName == context.packageName &&
                    serviceInfo.name.endsWith("ClickAccessibilityService")
        }
}

@Composable
private fun SliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    val sliderState = rememberSliderState(
        value = value.coerceIn(range.start, range.endInclusive),
        trackRange = range
    )
    LaunchedEffect(value) {
        sliderState.value = value.coerceIn(range.start, range.endInclusive)
    }
    Column(Modifier
        .fillMaxWidth()
        .padding(vertical = 2.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                label,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 12.sp,
                modifier = Modifier.weight(1f)
            )
            Text(valueText, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
        }
        Slider(
            state = sliderState,
            onValueChange = { newValue ->
                sliderState.value = newValue
                onChange(newValue)
            }
        )
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    subtitle: String? = null,
    enabled: Boolean = true,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                label,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
            )
            if (subtitle != null) {
                Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 9.sp)
            }
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary,
                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
            ),
        )
    }
}

@Composable
private fun ActionRow(label: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 13.sp,
            modifier = Modifier.weight(1f)
        )
        Text("›", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 16.sp)
    }
}

@Composable
private fun PresetsDialog(
    presets: List<Preset>,
    resolver: AssetResolver,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(18.dp),
        ) {
            Text(
                stringResource(R.string.settings_presets_title),
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                stringResource(R.string.settings_presets_subtitle, presets.size),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 10.sp,
            )
            Spacer(Modifier.height(10.dp))
            Column(Modifier.verticalScroll(rememberScrollState())) {
                presets.forEach { preset ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RemoteImage(
                            url = resolver.presetImageUrl(preset),
                            fallbackUrl = resolver.fallbackForName(preset.characterName),
                            modifier = Modifier.size(48.dp),
                            shape = RoundedCornerShape(8.dp),
                            showPlaceholder = false,
                            fallbackText = resolver.presetName(preset),
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                resolver.presetName(preset)
                                    ?: stringResource(R.string.common_id_format, preset.presetId),
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 13.sp,
                            )
                            Text(
                                stringResource(R.string.common_id_format, preset.presetId),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 9.sp,
                            )
                        }
                        Text(
                            "×${preset.emoteIds.size}",
                            color = rarityColor("uncommon"),
                            fontSize = 10.sp,
                        )
                    }
                }
                if (presets.isEmpty()) {
                    Text(
                        stringResource(R.string.settings_presets_loading),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            GhostButton(stringResource(R.string.common_close), onDismiss, Modifier.fillMaxWidth())
        }
    }
}

private fun maskedPhone(phone: String?): String {
    if (phone.isNullOrBlank() || phone.length < 7) return phone.orEmpty()
    return phone.take(3) + "****" + phone.takeLast(4)
}

private fun formatClock(ms: Long): String {
    if (ms <= 0) return "--:--"
    val date = java.util.Date(ms)
    val format = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
    return format.format(date)
}
