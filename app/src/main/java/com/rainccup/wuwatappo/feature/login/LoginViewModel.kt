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
        state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            runCatching { repository.loginByUid(playerId, code) }
                .onSuccess { session ->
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
                            message = UiMessage.Resource(
                                R.string.login_welcome,
                                listOf(session.player.playerName),
                            ),
                        )
                    }
                }
                .onFailure { error ->
                    Telemetry.failure("login", error)
                    state.update { it.copy(busy = false, error = error.toUiMessage()) }
                }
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
                    Telemetry.event("login.completed", "player" to LogFormat.maskId(player.playerId.toString()))
                    state.update {
                        it.copy(
                            busy = false,
                            pendingAccount = null,
                            pendingPlayer = null,
                            message = UiMessage.Resource(
                                R.string.login_welcome,
                                listOf(player.playerName),
                            ),
                        )
                    }
                }
                .onFailure { error ->
                    Telemetry.failure("login", error)
                    state.update { it.copy(busy = false, error = error.toUiMessage()) }
                }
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
    }
}