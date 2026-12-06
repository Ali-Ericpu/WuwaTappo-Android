package com.rainccup.wuwatappo.feature.login

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.designsystem.component.ChestArt
import com.rainccup.wuwatappo.core.designsystem.component.GhostButton
import com.rainccup.wuwatappo.core.designsystem.component.GoldButton
import com.rainccup.wuwatappo.core.designsystem.component.SurfaceCard
import com.rainccup.wuwatappo.core.designsystem.component.TappoBackground
import com.rainccup.wuwatappo.core.designsystem.component.ToastMessage
import com.rainccup.wuwatappo.core.ui.asText
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun LoginScreen(viewModel: LoginViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var phone by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf("") }
    val lastPhone by viewModel.lastPhone.collectAsStateWithLifecycle()
    LaunchedEffect(lastPhone) {
        if (phone.isBlank()) phone = lastPhone
    }
    var agreed by rememberSaveable { mutableStateOf(false) }
    var hasReadDisclaimer by rememberSaveable { mutableStateOf(false) }
    var showDisclaimer by rememberSaveable { mutableStateOf(false) }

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
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 5.sp,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    stringResource(R.string.login_subtitle),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    letterSpacing = 2.sp,
                )
                Spacer(Modifier.height(32.dp))

                SurfaceCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp)) {
                        Text(
                            stringResource(R.string.login_phone_label),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                        )
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = phone,
                            onValueChange = { value ->
                                phone = value.filter { it.isDigit() }.take(11)
                            },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            placeholder = {
                                Text(
                                    stringResource(R.string.login_phone_hint),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 13.sp,
                                )
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            shape = MaterialTheme.shapes.medium,
                            colors = fieldColors(),
                        )
                        Spacer(Modifier.height(14.dp))
                        Text(
                            stringResource(R.string.login_code_label),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = code,
                                onValueChange = { value ->
                                    code = value.filter { it.isDigit() }.take(6)
                                },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                placeholder = {
                                    Text(
                                        stringResource(R.string.login_code_hint),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 13.sp,
                                    )
                                },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberSigned),
                                shape = MaterialTheme.shapes.medium,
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
                                onClick = { viewModel.sendCode(phone.trim()) },
                                modifier = Modifier
                                    .width(116.dp)
                                    .height(54.dp),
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
                                    viewModel.login(phone.trim(), code.trim())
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
                                color = MaterialTheme.colorScheme.error,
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
                        checked = agreed,
                        onCheckedChange = { checked ->
                            if (checked) {
                                if (hasReadDisclaimer) agreed = true else showDisclaimer = true
                            } else {
                                agreed = false
                            }
                        },
                        modifier = Modifier.size(30.dp),
                        colors = CheckboxDefaults.colors(
                            checkedColor = MaterialTheme.colorScheme.primary,
                            uncheckedColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            checkmarkColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    )
                    Text(
                        stringResource(R.string.login_agreement),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                    )
                }
                Spacer(Modifier.height(22.dp))
                Text(
                    stringResource(R.string.login_footer),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center,
                    lineHeight = 17.sp,
                )
                Spacer(Modifier.height(30.dp))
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
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
    cursorColor = MaterialTheme.colorScheme.primary,
    focusedTextColor = MaterialTheme.colorScheme.onSurface,
    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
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
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.85f)
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(22.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(18.dp),
        ) {
            Text(
                stringResource(R.string.disclaimer_title),
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.disclaimer_hint),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
