package com.rainccup.wuwatappo.feature.login

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.designsystem.component.ChestArt
import com.rainccup.wuwatappo.core.designsystem.component.Chip
import com.rainccup.wuwatappo.core.designsystem.component.GhostButton
import com.rainccup.wuwatappo.core.designsystem.component.GoldButton
import com.rainccup.wuwatappo.core.designsystem.component.SurfaceCard
import com.rainccup.wuwatappo.core.designsystem.component.TappoBackground
import com.rainccup.wuwatappo.core.designsystem.component.ToastMessage
import com.rainccup.wuwatappo.core.designsystem.component.WuwaDialog
import com.rainccup.wuwatappo.core.ui.asText
import com.rainccup.wuwatappo.feature.settings.FeedbackDialog
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.CheckboxDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TextFieldDefaults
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
    var feedbackNote by rememberSaveable { mutableStateOf("") }

    TappoBackground {
        Box(Modifier.fillMaxSize()) {
            Column(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(56.dp))
                Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) {
                    ChestArt(Modifier.fillMaxSize())
                }
                Spacer(Modifier.height(18.dp))
                Text(
                    stringResource(R.string.login_brand),
                    color = MiuixTheme.colorScheme.primary,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 5.sp,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    stringResource(R.string.login_subtitle),
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    fontSize = 12.sp,
                    letterSpacing = 2.sp,
                )
                Spacer(Modifier.height(32.dp))

                SurfaceCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Chip(
                                text = stringResource(R.string.login_mode_phone),
                                selected = !uidMode,
                                onClick = {
                                    uidMode = false
                                    codeState.setTextAndPlaceCursorAtEnd("")
                                    viewModel.clearError()
                                },
                            )
                            Chip(
                                text = stringResource(R.string.login_mode_uid),
                                selected = uidMode,
                                onClick = {
                                    uidMode = true
                                    codeState.setTextAndPlaceCursorAtEnd("")
                                    viewModel.clearError()
                                },
                            )
                        }
                        Spacer(Modifier.height(16.dp))

                        if (uidMode) {
                            TextField(
                                state = uidState,
                                modifier = Modifier.fillMaxWidth(),
                                label = stringResource(R.string.login_uid_label),
                                useLabelAsPlaceholder = false,
                                inputTransformation = remember { digitsOnlyInput(12) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                lineLimits = TextFieldLineLimits.SingleLine,
                                cornerRadius = 14.dp,
                                colors = fieldColors(),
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
                                cornerRadius = 14.dp,
                                colors = fieldColors(),
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextField(
                                state = codeState,
                                modifier = Modifier.weight(1f),
                                label = stringResource(
                                    if (uidMode) R.string.login_uid_code_label else R.string.login_code_label
                                ),
                                useLabelAsPlaceholder = false,
                                inputTransformation = remember { digitsOnlyInput(6) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberSigned),
                                lineLimits = TextFieldLineLimits.SingleLine,
                                cornerRadius = 14.dp,
                                colors = fieldColors(),
                            )
                            Spacer(Modifier.width(10.dp))
                            GhostButton(
                                text = when {
                                    state.codeSending -> stringResource(R.string.login_sending_code)
                                    state.cooldown > 0 -> stringResource(
                                        R.string.login_cooldown,
                                        state.cooldown
                                    )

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
                                modifier = Modifier
                                    .width(116.dp)
                                    .height(54.dp),
                            )
                        }
                        if (uidMode) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                stringResource(R.string.login_uid_code_hint),
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                fontSize = 10.sp,
                                lineHeight = 15.sp,
                            )
                        }
                        Spacer(Modifier.height(18.dp))
                        GoldButton(
                            text = stringResource(R.string.login_button),
                            onClick = {
                                if (!agreed) {
                                    showDisclaimer = true
                                }
                                if (agreed) {
                                    if (uidMode) {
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
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            loading = state.busy,
                        )
                        val error = state.error?.asText()
                        if (!error.isNullOrBlank()) {
                            Spacer(Modifier.height(12.dp))
                            Text(
                                error,
                                color = MiuixTheme.colorScheme.error,
                                fontSize = 12.sp,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (state.canRetry) {
                            Spacer(Modifier.height(10.dp))
                            GhostButton(
                                text = stringResource(
                                    if (state.pendingPlayer == null) {
                                        R.string.login_retry_players
                                    } else {
                                        R.string.login_retry_login
                                    }
                                ),
                                onClick = viewModel::retry,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { showDisclaimer = true },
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
                        colors = CheckboxDefaults.checkboxColors(
                            uncheckedBackgroundColor = Color.LightGray
                        ),
                        modifier = Modifier.scale(0.65f)
                    )
                    Text(
                        stringResource(R.string.login_agreement),
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        fontSize = 16.sp,
                    )
                }
                Spacer(Modifier.height(22.dp))
                Text(
                    stringResource(R.string.login_footer),
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.85f),
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center,
                    lineHeight = 17.sp,
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    stringResource(R.string.login_feedback),
                    color = MiuixTheme.colorScheme.primary,
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .clickable { showFeedback = true }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                )
                Spacer(Modifier.height(24.dp))
            }

            ToastMessage(
                message = state.message,
                onConsumed = viewModel::consumeMessage,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 24.dp),
            )
        }
    }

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
            note = feedbackNote,
            onNoteChange = { feedbackNote = it },
            busy = state.diagnosticsBusy,
            onDismiss = { showFeedback = false },
            onSubmit = {
                viewModel.openFeedback(feedbackNote)
                showFeedback = false
            },
        )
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
private fun fieldColors() = TextFieldDefaults.textFieldColors(
    backgroundColor = MiuixTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
    labelColor = MiuixTheme.colorScheme.onSurfaceVariantSummary,
    borderColor = MiuixTheme.colorScheme.primary,
)


@Composable
private fun DisclaimerDialog(onDismiss: () -> Unit, onAccept: () -> Unit) {
    var remaining by rememberSaveable { mutableIntStateOf(10) }
    LaunchedEffect(Unit) {
        while (remaining > 0) {
            delay(1_000.milliseconds)
            remaining -= 1
        }
    }
    WuwaDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.fillMaxHeight(0.85f),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(),
        ) {
            Text(
                stringResource(R.string.disclaimer_title),
                color = MiuixTheme.colorScheme.onSurface,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.disclaimer_hint),
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                fontSize = 10.sp,
            )
            Spacer(Modifier.height(12.dp))
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    stringResource(R.string.disclaimer_content),
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    fontSize = 12.sp,
                    lineHeight = 19.sp,
                )
            }
            Spacer(Modifier.height(14.dp))
            GoldButton(
                text = if (remaining > 0) {
                    stringResource(R.string.disclaimer_wait, remaining)
                } else {
                    stringResource(R.string.disclaimer_ready)
                },
                onClick = onAccept,
                enabled = remaining == 0,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            GhostButton(
                stringResource(R.string.common_close),
                onDismiss,
                Modifier.fillMaxWidth(),
            )
        }
    }
}