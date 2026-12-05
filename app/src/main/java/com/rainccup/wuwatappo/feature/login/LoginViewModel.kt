package com.rainccup.wuwatappo.feature.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.data.SessionRepository
import com.rainccup.wuwatappo.core.data.SessionStore
import com.rainccup.wuwatappo.core.model.Player
import com.rainccup.wuwatappo.core.model.SdkAccount
import com.rainccup.wuwatappo.core.ui.UiMessage
import com.rainccup.wuwatappo.core.ui.toUiMessage
import com.rainccup.wuwatappo.di.AppContainer
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
    private val store: SessionStore,
) : ViewModel() {

    private val uiState = MutableStateFlow(LoginUiState())
    val state: StateFlow<LoginUiState> = uiState.asStateFlow()

    val initialPhone: String = store.lastPhone

    private var cooldownJob: Job? = null

    fun sendCode(phone: String) {
        if (uiState.value.codeSending || uiState.value.cooldown > 0) return
        if (!PHONE_REGEX.matches(phone)) {
            uiState.update { it.copy(error = UiMessage.Resource(R.string.login_error_phone)) }
            return
        }
        uiState.update { it.copy(codeSending = true, error = null) }
        viewModelScope.launch {
            runCatching { repository.sendPhoneCode(phone) }
                .onSuccess {
                    store.lastPhone = phone
                    uiState.update {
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
                    uiState.update { it.copy(codeSending = false, error = error.toUiMessage()) }
                }
        }
    }

    fun login(phone: String, code: String) {
        if (uiState.value.busy) return
        if (!PHONE_REGEX.matches(phone)) {
            uiState.update { it.copy(error = UiMessage.Resource(R.string.login_error_phone)) }
            return
        }
        if (code.isBlank()) {
            uiState.update { it.copy(error = UiMessage.Resource(R.string.login_error_code)) }
            return
        }
        uiState.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            runCatching { repository.verifyPhoneCode(phone, code) }
                .onSuccess { account ->
                    uiState.update { it.copy(pendingAccount = account) }
                    loadPlayers(account)
                }
                .onFailure { error ->
                    uiState.update { it.copy(busy = false, error = error.toUiMessage()) }
                }
        }
    }

    fun retry() {
        val account = uiState.value.pendingAccount ?: return
        if (uiState.value.busy) return
        val player = uiState.value.pendingPlayer
        if (player == null) {
            uiState.update { it.copy(busy = true, error = null) }
            viewModelScope.launch { loadPlayers(account) }
        } else {
            completeLogin(account, player)
        }
    }

    fun choosePlayer(player: Player) {
        val account = uiState.value.pendingAccount ?: return
        completeLogin(account, player)
    }

    fun dismissPlayerPicker() {
        uiState.update { it.copy(players = emptyList()) }
    }

    fun consumeMessage() {
        uiState.update { it.copy(message = null) }
    }

    fun clearError() {
        uiState.update { it.copy(error = null) }
    }

    private suspend fun loadPlayers(account: SdkAccount) {
        runCatching { repository.queryPlayers(account) }
            .onSuccess { players ->
                when {
                    players.isEmpty() -> uiState.update {
                        it.copy(
                            busy = false,
                            error = UiMessage.Resource(R.string.error_players_empty),
                        )
                    }

                    players.size == 1 -> completeLogin(account, players.first())

                    else -> uiState.update {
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
                uiState.update {
                    it.copy(busy = false, error = error.toUiMessage())
                }
            }
    }

    private fun completeLogin(account: SdkAccount, player: Player) {
        uiState.update {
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
                    uiState.update {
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
                    uiState.update { it.copy(busy = false, error = error.toUiMessage()) }
                }
        }
    }

    private fun startCooldown() {
        cooldownJob?.cancel()
        cooldownJob = viewModelScope.launch {
            while (isActive && uiState.value.cooldown > 0) {
                delay(1_000)
                uiState.update { it.copy(cooldown = (it.cooldown - 1).coerceAtLeast(0)) }
            }
        }
    }

    companion object {
        private val PHONE_REGEX = Regex("^\\d{11}$")

        fun factory(container: AppContainer) = viewModelFactory {
            initializer { LoginViewModel(container.sessionRepository, container.sessionStore) }
        }
    }
}
