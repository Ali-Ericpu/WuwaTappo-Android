package com.rainccup.wuwatappo.feature.login

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.data.SessionRepository
import com.rainccup.wuwatappo.core.diagnostics.DiagnosticsCollector
import com.rainccup.wuwatappo.core.diagnostics.FeedbackHandoff
import com.rainccup.wuwatappo.core.diagnostics.LogFormat
import com.rainccup.wuwatappo.core.diagnostics.Telemetry
import com.rainccup.wuwatappo.core.model.ApiException
import com.rainccup.wuwatappo.core.model.DeviceLimitException
import com.rainccup.wuwatappo.core.model.LoginDevices
import com.rainccup.wuwatappo.core.model.Player
import com.rainccup.wuwatappo.core.model.SdkAccount
import com.rainccup.wuwatappo.core.ui.UiMessage
import com.rainccup.wuwatappo.core.ui.toUiMessage
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

data class LoginUiState(
    val busy: Boolean = false,
    val codeSending: Boolean = false,
    val codeSent: Boolean = false,
    val cooldown: Int = 0,
    val players: List<Player> = emptyList(),
    val pendingAccount: SdkAccount? = null,
    val pendingPlayer: Player? = null,
    val error: UiMessage? = null,
    val message: UiMessage? = null,
    val diagnosticsBusy: Boolean = false,
    /** 登录上限弹窗：需要先用 kick_ticket 移除一台已登录设备。 */
    val deviceLimit: LoginDevices? = null,
    val deviceLimitBusy: Boolean = false,
    val deviceLimitError: UiMessage? = null,
) {
    val canRetry: Boolean get() = pendingAccount != null && !busy
}

/**
 * 登录页 ViewModel。
 *
 * 支持短信验证码和游戏 UID 两条链路：手机号验证通过后先查角色，多角色时弹出选择，
 * 拿到角色后再换业务 token；任一步断网都会保留 pendingAccount，用户可点重试而不必
 * 重新收验证码。日志只记录阶段，不记录手机号/验证码。
 */
class LoginViewModel(
    private val repository: SessionRepository,
    private val diagnostics: DiagnosticsCollector,
    private val context: Application,
) : ViewModel() {

    val state: StateFlow<LoginUiState>
        field = MutableStateFlow(LoginUiState())

    val lastPhone = repository.lastPhone

    private var cooldownJob: Job? = null

    /** 被设备上限拦截时，记住待完成的登录流程，移除旧设备后据此收尾。 */
    private sealed interface DeviceLogin {
        data class Phone(val account: SdkAccount, val player: Player) : DeviceLogin
        data class Uid(val playerId: Long) : DeviceLogin
    }

    private var pendingDeviceLogin: DeviceLogin? = null

    init {
        viewModelScope.launch {
            repository.sessionExpired.collect { expired ->
                if (expired) {
                    Telemetry.event("login.session_expired")
                    repository.consumeSessionExpired()
                    state.update { it.copy(message = UiMessage.Resource(R.string.login_expired)) }
                }
            }
        }
    }

    fun sendCode(phone: String) {
        if (state.value.codeSending || state.value.cooldown > 0) return
        if (!PHONE_REGEX.matches(phone)) {
            state.update { it.copy(error = UiMessage.Resource(R.string.login_error_phone)) }
            return
        }
        state.update { it.copy(codeSending = true, error = null) }
        viewModelScope.launch {
            runCatching { repository.sendPhoneCode(phone) }
                .onSuccess {
                    Telemetry.event("login.phone_code.sent")
                    repository.saveLastPhone(phone)
                    state.update {
                        it.copy(
                            codeSending = false,
                            codeSent = true,
                            cooldown = 60,
                            message = UiMessage.Resource(R.string.login_code_sent),
                        )
                    }
                    startCooldown()
                }
                .onFailure { error ->
                    Telemetry.failure("login.code_send", error)
                    state.update { it.copy(codeSending = false, error = error.toUiMessage()) }
                }
        }
    }

    fun sendUidCode(uid: String) {
        if (state.value.codeSending || state.value.cooldown > 0) return
        val playerId = uid.toLongOrNull()
        if (!UID_REGEX.matches(uid) || playerId == null) {
            state.update { it.copy(error = UiMessage.Resource(R.string.login_error_uid)) }
            return
        }
        state.update { it.copy(codeSending = true, error = null) }
        viewModelScope.launch {
            runCatching { repository.sendUidCode(playerId) }
                .onSuccess {
                    Telemetry.event("login.uid_code.sent")
                    state.update {
                        it.copy(
                            codeSending = false,
                            codeSent = true,
                            cooldown = 60,
                            message = UiMessage.Resource(R.string.login_uid_code_sent),
                        )
                    }
                    startCooldown()
                }
                .onFailure { error ->
                    Telemetry.failure("login.code_send", error)
                    state.update { it.copy(codeSending = false, error = error.toUiMessage()) }
                }
        }
    }

    fun loginByUid(uid: String, code: String) {
        if (state.value.busy) return
        val playerId = uid.toLongOrNull()
        if (!UID_REGEX.matches(uid) || playerId == null) {
            state.update { it.copy(error = UiMessage.Resource(R.string.login_error_uid)) }
            return
        }
        if (!UID_CODE_REGEX.matches(code)) {
            state.update { it.copy(error = UiMessage.Resource(R.string.login_error_uid_code)) }
            return
        }
        pendingDeviceLogin = DeviceLogin.Uid(playerId)
        state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            runCatching { repository.loginByUid(playerId, code) }
                .onSuccess { session ->
                    pendingDeviceLogin = null
                    Telemetry.event(
                        "login.uid.success",
                        "player" to LogFormat.maskId(session.player.playerId.toString()),
                    )
                    state.update {
                        it.copy(
                            busy = false,
                            pendingAccount = null,
                            pendingPlayer = null,
                            players = emptyList(),
                            deviceLimit = null,
                            deviceLimitBusy = false,
                            deviceLimitError = null,
                            message = UiMessage.Resource(
                                R.string.login_welcome,
                                listOf(session.player.playerName),
                            ),
                        )
                    }
                }
                .onFailure { error -> handleLoginFailure(error) }
        }
    }

    fun login(phone: String, code: String) {
        if (state.value.busy) return
        if (!PHONE_REGEX.matches(phone)) {
            state.update { it.copy(error = UiMessage.Resource(R.string.login_error_phone)) }
            return
        }
        if (code.isBlank()) {
            state.update { it.copy(error = UiMessage.Resource(R.string.login_error_code)) }
            return
        }
        state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            runCatching { repository.verifyPhoneCode(phone, code) }
                .onSuccess { account ->
                    Telemetry.event("login.phone.verified")
                    state.update { it.copy(pendingAccount = account) }
                    loadPlayers(account)
                }
                .onFailure { error ->
                    Telemetry.failure("login", error)
                    state.update { it.copy(busy = false, error = error.toUiMessage()) }
                }
        }
    }

    fun retry() {
        Telemetry.event("login.retry")
        val account = state.value.pendingAccount ?: return
        if (state.value.busy) return
        val player = state.value.pendingPlayer
        if (player == null) {
            state.update { it.copy(busy = true, error = null) }
            viewModelScope.launch { loadPlayers(account) }
        } else {
            completeLogin(account, player)
        }
    }

    fun choosePlayer(player: Player) {
        Telemetry.event("login.player_chosen", "player" to LogFormat.maskId(player.playerId.toString()))
        val account = state.value.pendingAccount ?: return
        completeLogin(account, player)
    }

    fun dismissPlayerPicker() {
        state.update { it.copy(players = emptyList()) }
    }

    fun consumeMessage() {
        state.update { it.copy(message = null) }
    }

    fun clearError() {
        state.update { it.copy(error = null) }
    }

    /**
     * 登录页反馈：复制「描述 + 诊断报告」并尝试打开 GitHub Issues。
     * 即使浏览器不可用，内容也已经进入剪贴板。
     */
    fun openFeedback(note: String) {
        val description = note.trim()
        if (description.isBlank()) {
            state.update { it.copy(message = UiMessage.Resource(R.string.feedback_empty)) }
            return
        }
        withDiagnostics { report ->
            val content = FeedbackHandoff.compose(description, report)
            val copied = FeedbackHandoff.copy(context, content)
            val opened = FeedbackHandoff.openIssues(context)
            Telemetry.event(
                "feedback.submitted",
                "source" to "login",
                "copied" to copied,
                "opened" to opened,
                "noteLength" to description.length,
            )
            state.update {
                it.copy(
                    message = UiMessage.Resource(
                        when {
                            copied && opened -> R.string.feedback_copied
                            copied -> R.string.feedback_no_browser
                            else -> R.string.settings_diagnostics_copy_failed
                        }
                    )
                )
            }
        }
    }

    private fun withDiagnostics(onReady: (String) -> Unit) {
        if (state.value.diagnosticsBusy) return
        state.update { it.copy(diagnosticsBusy = true) }
        viewModelScope.launch {
            val report = runCatching { diagnostics.buildReport() }.getOrElse { error ->
                Telemetry.failure("feedback.login_diagnostics", error)
                ""
            }
            state.update { it.copy(diagnosticsBusy = false) }
            if (report.isBlank()) {
                state.update {
                    it.copy(message = UiMessage.Resource(R.string.settings_diagnostics_failed))
                }
            } else {
                onReady(report)
            }
        }
    }

    private suspend fun loadPlayers(account: SdkAccount) {
        runCatching { repository.queryPlayers(account) }
            .onSuccess { players ->
                Telemetry.event("login.players.loaded", "count" to players.size)
                when {
                    players.isEmpty() -> state.update {
                        it.copy(
                            busy = false,
                            error = UiMessage.Resource(R.string.error_players_empty),
                        )
                    }

                    players.size == 1 -> completeLogin(account, players.first())

                    else -> state.update {
                        it.copy(
                            busy = false,
                            players = players,
                            pendingAccount = account,
                            pendingPlayer = null,
                            message = UiMessage.Resource(
                                R.string.login_multiple_players,
                                listOf(players.size),
                            ),
                        )
                    }
                }
            }
            .onFailure { error ->
                Telemetry.failure("login.players", error)
                state.update {
                    it.copy(busy = false, error = error.toUiMessage())
                }
            }
    }

    private fun completeLogin(account: SdkAccount, player: Player) {
        pendingDeviceLogin = DeviceLogin.Phone(account, player)
        state.update {
            it.copy(
                busy = true,
                error = null,
                pendingAccount = account,
                pendingPlayer = player,
                players = emptyList(),
            )
        }
        viewModelScope.launch {
            runCatching { repository.createSession(account, player) }
                .onSuccess {
                    pendingDeviceLogin = null
                    Telemetry.event("login.completed", "player" to LogFormat.maskId(player.playerId.toString()))
                    state.update {
                        it.copy(
                            busy = false,
                            pendingAccount = null,
                            pendingPlayer = null,
                            deviceLimit = null,
                            deviceLimitBusy = false,
                            deviceLimitError = null,
                            message = UiMessage.Resource(
                                R.string.login_welcome,
                                listOf(player.playerName),
                            ),
                        )
                    }
                }
                .onFailure { error -> handleLoginFailure(error) }
        }
    }

    /** 登录上限弹窗里选择一台设备登出，成功后直接完成本次登录。 */
    fun removeDeviceForLogin(deviceId: String) {
        val limit = state.value.deviceLimit ?: return
        if (state.value.deviceLimitBusy) return
        if (!limit.canRemoveWithTicket()) {
            state.update {
                it.copy(
                    deviceLimit = limit.copy(kickTicket = "", kickExpireAt = 0L),
                    deviceLimitError = UiMessage.Resource(R.string.login_device_ticket_expired),
                )
            }
            return
        }
        state.update { it.copy(deviceLimitBusy = true, deviceLimitError = null) }
        viewModelScope.launch {
            runCatching {
                val token = repository.removeDeviceDuringLogin(deviceId, limit.kickTicket)
                when (val pending = pendingDeviceLogin) {
                    is DeviceLogin.Phone ->
                        repository.createSessionAfterDeviceRemoval(pending.account, pending.player, token)
                    is DeviceLogin.Uid -> repository.loginByUidAfterDeviceRemoval(pending.playerId, token)
                    null -> throw ApiException(-1, "")
                }
            }.onSuccess { session ->
                Telemetry.event("login.device_removed", "device" to LogFormat.maskId(deviceId))
                pendingDeviceLogin = null
                state.update {
                    it.copy(
                        busy = false,
                        pendingAccount = null,
                        pendingPlayer = null,
                        players = emptyList(),
                        deviceLimit = null,
                        deviceLimitBusy = false,
                        deviceLimitError = null,
                        message = UiMessage.Resource(
                            R.string.login_welcome,
                            listOf(session.player.playerName),
                        ),
                    )
                }
            }.onFailure { error ->
                Telemetry.failure("login.device_remove", error)
                val expiredTicket = error is ApiException && error.code in TICKET_EXPIRED_CODES
                state.update { current ->
                    val currentLimit = current.deviceLimit
                    current.copy(
                        deviceLimitBusy = false,
                        deviceLimit = if (expiredTicket && currentLimit != null) {
                            currentLimit.copy(kickTicket = "", kickExpireAt = 0L)
                        } else {
                            currentLimit
                        },
                        deviceLimitError = if (expiredTicket) {
                            UiMessage.Resource(R.string.login_device_ticket_expired)
                        } else {
                            error.toUiMessage()
                        },
                    )
                }
            }
        }
    }

    fun dismissDeviceLimit() {
        if (state.value.deviceLimitBusy) return
        pendingDeviceLogin = null
        state.update {
            it.copy(deviceLimit = null, deviceLimitBusy = false, deviceLimitError = null, busy = false)
        }
    }

    private fun handleLoginFailure(error: Throwable) {
        Telemetry.failure("login", error)
        if (error is DeviceLimitException) {
            state.update {
                it.copy(
                    busy = false,
                    error = null,
                    deviceLimit = error.limit,
                    deviceLimitBusy = false,
                    deviceLimitError = null,
                )
            }
        } else {
            pendingDeviceLogin = null
            state.update { it.copy(busy = false, error = error.toUiMessage()) }
        }
    }

    private fun startCooldown() {
        cooldownJob?.cancel()
        cooldownJob = viewModelScope.launch {
            while (isActive && state.value.cooldown > 0) {
                delay(1_000.milliseconds)
                state.update { it.copy(cooldown = (it.cooldown - 1).coerceAtLeast(0)) }
            }
        }
    }

    private companion object {
        val PHONE_REGEX = Regex("^\\d{11}$")
        val UID_REGEX = Regex("^\\d{6,12}$")
        val UID_CODE_REGEX = Regex("^\\d{6}$")
        /** 临时凭证相关的业务码：超时/登录失效后需要重新走登录流程。 */
        val TICKET_EXPIRED_CODES = setOf(10002, 10003, 12006)
    }
}