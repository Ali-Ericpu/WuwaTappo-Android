package com.rainccup.wuwatappo.feature.login

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.designsystem.component.LocalTappoBackdrop
import com.rainccup.wuwatappo.core.designsystem.component.TappoDialog
import com.rainccup.wuwatappo.core.designsystem.component.TappoMessageEffect
import com.rainccup.wuwatappo.core.designsystem.component.TappoPage
import com.rainccup.wuwatappo.core.designsystem.component.TappoPrimaryButton
import com.rainccup.wuwatappo.core.designsystem.component.TappoSecondaryButton
import com.rainccup.wuwatappo.core.designsystem.component.TappoTextButton
import com.rainccup.wuwatappo.core.designsystem.component.rememberTappoBackdrop
import com.rainccup.wuwatappo.core.designsystem.component.tappoPageContentPadding
import com.rainccup.wuwatappo.core.designsystem.component.tappoPageScroll
import com.rainccup.wuwatappo.core.ui.asText
import com.rainccup.wuwatappo.feature.settings.FeedbackDialog
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.glass.GlassSegmentedTabRow
import top.yukonga.miuix.kmp.squircle.squircleBackground
import top.yukonga.miuix.kmp.squircle.squircleSurface
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.time.Duration.Companion.milliseconds

/**
 * 登录页：手机号/UID 两种模式、验证码冷却、多角色选择与免责声明。
 *
 * 免责声明需要阅读倒计时结束后才能勾选；登录失败时保留已通过的账号阶段，
 * 由 ViewModel 决定展示「重试获取角色」还是「重试登录」。
 */
@Composable
fun LoginScreen(viewModel: LoginViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val phoneState = rememberTextFieldState()
    val uidState = rememberTextFieldState()
    val codeState = rememberTextFieldState()
    var uidMode by rememberSaveable { mutableStateOf(false) }
    val lastPhone by viewModel.lastPhone.collectAsStateWithLifecycle()
    LaunchedEffect(lastPhone) {
        if (phoneState.text.isEmpty() && lastPhone.isNotBlank()) {
            phoneState.setTextAndPlaceCursorAtEnd(lastPhone)
        }
    }
    var agreed by rememberSaveable { mutableStateOf(false) }
    var hasReadDisclaimer by rememberSaveable { mutableStateOf(false) }
    var showDisclaimer by rememberSaveable { mutableStateOf(false) }
    var showFeedback by rememberSaveable { mutableStateOf(false) }
    val feedbackNoteState = rememberTextFieldState()
    val backdrop = rememberTappoBackdrop()
    val colors = MiuixTheme.colorScheme

    TappoPage(
        title = stringResource(R.string.app_name),
        subtitle = stringResource(R.string.login_tagline),
        backdrop = backdrop,
    ) { innerPadding ->
        Box(
            Modifier
                .fillMaxSize()
                .imePadding(),
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().tappoPageScroll(),
                overscrollEffect = null,
                contentPadding = tappoPageContentPadding(
                    innerPadding = innerPadding,
                    horizontal = 12.dp,
                    top = 12.dp,
                    bottom = 24.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item(key = "loginHero") {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(104.dp)
                                .squircleBackground(colors.primaryContainer, 50.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                painter = painterResource(R.drawable.ic_launcher_yangyang),
                                contentDescription = null,
                                modifier = Modifier.size(84.dp),
                            )
                        }
                    }
                }

                item(key = "loginForm") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        insideMargin = androidx.compose.foundation.layout.PaddingValues(16.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            val formBackdrop = LocalTappoBackdrop.current ?: backdrop
                            GlassSegmentedTabRow(
                                tabs = listOf(
                                    stringResource(R.string.login_mode_phone),
                                    stringResource(R.string.login_mode_uid),
                                ),
                                selectedIndex = if (uidMode) 1 else 0,
                                onSelect = { index ->
                                    uidMode = index == 1
                                    codeState.setTextAndPlaceCursorAtEnd("")
                                    viewModel.clearError()
                                },
                                backdrop = formBackdrop,
                                modifier = Modifier.fillMaxWidth(),
                            )

                            if (uidMode) {
                                TextField(
                                    state = uidState,
                                    modifier = Modifier.fillMaxWidth(),
                                    label = stringResource(R.string.login_uid_label),
                                    useLabelAsPlaceholder = false,
                                    inputTransformation = remember { digitsOnlyInput(12) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    lineLimits = TextFieldLineLimits.SingleLine,
                                )
                            } else {
                                TextField(
                                    state = phoneState,
                                    modifier = Modifier.fillMaxWidth(),
                                    label = stringResource(R.string.login_phone_label),
                                    useLabelAsPlaceholder = false,
                                    inputTransformation = remember { digitsOnlyInput(11) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                    lineLimits = TextFieldLineLimits.SingleLine,
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextField(
                                    state = codeState,
                                    modifier = Modifier.weight(1f),
                                    label = stringResource(
                                        if (uidMode) R.string.login_uid_code_label else R.string.login_code_label,
                                    ),
                                    useLabelAsPlaceholder = false,
                                    inputTransformation = remember { digitsOnlyInput(6) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberSigned),
                                    lineLimits = TextFieldLineLimits.SingleLine,
                                )
                                Spacer(Modifier.width(8.dp))
                                TappoSecondaryButton(
                                    text = when {
                                        state.codeSending -> stringResource(R.string.login_sending_code)
                                        state.cooldown > 0 -> stringResource(R.string.login_cooldown, state.cooldown)
                                        state.codeSent -> stringResource(R.string.login_resend_code)
                                        else -> stringResource(R.string.login_send_code)
                                    },
                                    enabled = state.cooldown == 0 && !state.codeSending,
                                    onClick = {
                                        if (uidMode) {
                                            viewModel.sendUidCode(uidState.text.toString().trim())
                                        } else {
                                            viewModel.sendCode(phoneState.text.toString().trim())
                                        }
                                    },
                                    modifier = Modifier.width(122.dp),
                                )
                            }

                            if (uidMode) {
                                Text(
                                    text = stringResource(R.string.login_uid_code_hint),
                                    color = colors.onSurfaceVariantSummary,
                                    style = MiuixTheme.textStyles.footnote1,
                                )
                            }

                            val error = state.error?.asText()
                            if (!error.isNullOrBlank()) {
                                Text(
                                    text = error,
                                    color = colors.error,
                                    style = MiuixTheme.textStyles.body2,
                                )
                            }

                            TappoPrimaryButton(
                                text = stringResource(R.string.login_button),
                                onClick = {
                                    if (!agreed) {
                                        showDisclaimer = true
                                    } else if (uidMode) {
                                        viewModel.loginByUid(
                                            uidState.text.toString().trim(),
                                            codeState.text.toString().trim(),
                                        )
                                    } else {
                                        viewModel.login(
                                            phoneState.text.toString().trim(),
                                            codeState.text.toString().trim(),
                                        )
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                loading = state.busy,
                            )

                            if (state.canRetry) {
                                TappoSecondaryButton(
                                    text = stringResource(
                                        if (state.pendingPlayer == null) {
                                            R.string.login_retry_players
                                        } else {
                                            R.string.login_retry_login
                                        },
                                    ),
                                    onClick = viewModel::retry,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }

                item(key = "loginAgreement") {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .squircleSurface(colors.surfaceContainer, 16.dp)
                                .clickable { showDisclaimer = true }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                state = ToggleableState(agreed),
                                onClick = {
                                    if (agreed) {
                                        agreed = false
                                    } else if (hasReadDisclaimer) {
                                        agreed = true
                                    } else {
                                        showDisclaimer = true
                                    }
                                },
                                modifier = Modifier.scale(0.75f)
                            )
                            Text(
                                text = stringResource(R.string.login_agreement),
                                color = colors.onSurfaceVariantSummary,
                                style = MiuixTheme.textStyles.body2,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.login_footer),
                            color = colors.onSurfaceVariantSummary.copy(alpha = 0.85f),
                            style = MiuixTheme.textStyles.footnote1,
                            textAlign = TextAlign.Center,
                        )
                        TappoTextButton(
                            text = stringResource(R.string.login_feedback),
                            onClick = { showFeedback = true },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            TappoMessageEffect(
                message = state.message,
                onConsumed = viewModel::consumeMessage,
            )

            if (showDisclaimer) {
                DisclaimerDialog(
                    onDismiss = { showDisclaimer = false },
                    onAccept = {
                        hasReadDisclaimer = true
                        agreed = true
                        showDisclaimer = false
                    },
                )
            }

            state.players.takeIf { it.isNotEmpty() }?.let { players ->
                PlayerPickerDialog(
                    players = players,
                    onPick = viewModel::choosePlayer,
                    onDismiss = viewModel::dismissPlayerPicker,
                )
            }

            if (showFeedback) {
                FeedbackDialog(
                    state = feedbackNoteState,
                    busy = state.diagnosticsBusy,
                    onDismiss = { showFeedback = false },
                    onSubmit = {
                        viewModel.openFeedback(feedbackNoteState.text.toString())
                        showFeedback = false
                    },
                )
            }

            state.deviceLimit?.let { limit ->
                DeviceLimitDialog(
                    limit = limit,
                    busy = state.deviceLimitBusy,
                    error = state.deviceLimitError,
                    onDismiss = viewModel::dismissDeviceLimit,
                    onRemove = { device -> viewModel.removeDeviceForLogin(device.deviceId) },
                )
            }
        }
    }
}

private fun digitsOnlyInput(maxLength: Int): InputTransformation = InputTransformation {
    val current = asCharSequence().toString()
    val filtered = current.filter(Char::isDigit).take(maxLength)
    if (filtered != current) {
        replace(0, length, filtered)
    }
}

@Composable
private fun DisclaimerDialog(onDismiss: () -> Unit, onAccept: () -> Unit) {
    var remaining by rememberSaveable { mutableIntStateOf(10) }
    LaunchedEffect(Unit) {
        while (remaining > 0) {
            delay(1_000.milliseconds)
            remaining -= 1
        }
    }
    TappoDialog(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.disclaimer_title),
        summary = stringResource(R.string.disclaimer_hint),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 340.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Text(
                text = stringResource(R.string.disclaimer_content),
                color = MiuixTheme.colorScheme.onSurface,
                style = MiuixTheme.textStyles.body2,
            )
        }
        TappoPrimaryButton(
            text = if (remaining > 0) {
                stringResource(R.string.disclaimer_wait, remaining)
            } else {
                stringResource(R.string.disclaimer_ready)
            },
            onClick = onAccept,
            enabled = remaining == 0,
            modifier = Modifier.fillMaxWidth(),
        )
        TappoSecondaryButton(
            text = stringResource(R.string.common_cancel),
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
