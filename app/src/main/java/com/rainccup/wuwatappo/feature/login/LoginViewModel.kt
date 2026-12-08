package com.rainccup.wuwatappo.feature.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.data.SessionRepository
import com.rainccup.wuwatappo.core.model.Player
import com.rainccup.wuwatappo.core.model.SdkAccount
import com.rainccup.wuwatappo.core.ui.UiMessage
import com.rainccup.wuwatappo.core.ui.toUiMessage
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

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
) {
    val canRetry: Boolean get() = pendingAccount != null && !busy
}

class LoginViewModel(
    private val repository: SessionRepository,
) : ViewModel() {

    val state: StateFlow<LoginUiState>
        field = MutableStateFlow(LoginUiState())

    val lastPhone = repository.lastPhone

    private var cooldownJob: Job? = null

    init {
        viewModelScope.launch {
            repository.sessionExpired.collect { expired ->
                if (expired) {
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
                    state.update { it.copy(pendingAccount = account) }
                    loadPlayers(account)
                }
                .onFailure { error ->
                    state.update { it.copy(busy = false, error = error.toUiMessage()) }
                }
        }
    }

    fun retry() {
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

    private suspend fun loadPlayers(account: SdkAccount) {
        runCatching { repository.queryPlayers(account) }
            .onSuccess { players ->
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
                    state.update { it.copy(busy = false, error = error.toUiMessage()) }
                }
        }
    }

    private fun startCooldown() {
        cooldownJob?.cancel()
        cooldownJob = viewModelScope.launch {
            while (isActive && state.value.cooldown > 0) {
                delay(1_000)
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
