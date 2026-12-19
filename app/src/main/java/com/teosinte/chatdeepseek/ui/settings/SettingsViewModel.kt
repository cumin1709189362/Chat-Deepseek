package com.teosinte.chatdeepseek.ui.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.teosinte.chatdeepseek.ChatDeepseekApplication
import com.teosinte.chatdeepseek.data.api.ApiFailure
import com.teosinte.chatdeepseek.data.api.ApiResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 设置页状态机。草稿由 ViewModel 持有，避免旋转或重绘覆盖用户尚未保存的输入；
 * 余额请求与定时器也随 ViewModel 生命周期管理。
 */
class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as ChatDeepseekApplication
    private val repository = app.settingsRepository
    private val api = app.deepSeekApi

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<SettingsEvent>(extraBufferCapacity = 4)
    val events = _events.asSharedFlow()

    private var balanceJob: Job? = null
    private var balanceGeneration = 0
    private var autoRefreshJob: Job? = null
    private var settingsInitialized = false

    init {
        viewModelScope.launch {
            repository.settings.collect { saved ->
                _uiState.update { state ->
                    val keyDraft = if (state.apiKeyDirty) state.apiKeyDraft else saved.apiKey.orEmpty()
                    val promptDraft = if (state.promptDirty) state.defaultPromptDraft else saved.defaultPrompt
                    state.copy(
                        isLoading = false,
                        apiKeyDraft = keyDraft,
                        savedApiKey = saved.apiKey,
                        apiKeyDirty = keyDraft.trim() != saved.apiKey.orEmpty(),
                        defaultPromptDraft = promptDraft,
                        savedDefaultPrompt = saved.defaultPrompt,
                        promptDirty = promptDraft.trim() != saved.defaultPrompt,
                        webSearchEnabled = saved.webSearchEnabled,
                        thinkingEnabled = saved.thinkingEnabled,
                    )
                }
                if (!settingsInitialized) {
                    settingsInitialized = true
                    refreshBalance(force = true)
                }
            }
        }
    }

    // ---- 可编辑草稿 ----

    fun onApiKeyDraftChanged(value: String) {
        _uiState.update { state ->
            state.copy(
                apiKeyDraft = value,
                apiKeyDirty = value.trim() != state.savedApiKey.orEmpty(),
                apiKeyError = null,
            )
        }
    }

    fun onDefaultPromptDraftChanged(value: String) {
        _uiState.update { state ->
            state.copy(
                defaultPromptDraft = value,
                promptDirty = value.trim() != state.savedDefaultPrompt,
            )
        }
    }

    fun saveApiKey() {
        val state = _uiState.value
        val key = state.apiKeyDraft.trim()
        val validationError = ApiKeyInputValidator.validate(state.apiKeyDraft)
        if (validationError != null) {
            _uiState.update { it.copy(apiKeyError = validationError) }
            return
        }
        if (state.isSavingApiKey) return

        viewModelScope.launch {
            _uiState.update { it.copy(isSavingApiKey = true, apiKeyError = null) }
            try {
                repository.saveApiKey(key)
                _uiState.update { latest ->
                    latest.copy(
                        isSavingApiKey = false,
                        apiKeyDraft = key,
                        savedApiKey = key,
                        apiKeyDirty = false,
                    )
                }
                _events.tryEmit(SettingsEvent.ApiKeySaved)
                // 即使重新保存的是同一个 Key，也应重新查询余额并让失败态立即重试。
                refreshBalance(force = true)
            } catch (_: Exception) {
                _uiState.update { it.copy(isSavingApiKey = false) }
                _events.tryEmit(SettingsEvent.ApiKeySaveFailed)
            }
        }
    }

    fun clearApiKey() {
        viewModelScope.launch {
            try {
                repository.clearApiKey()
                _uiState.update { state ->
                    state.copy(
                        apiKeyDraft = "",
                        savedApiKey = null,
                        apiKeyDirty = false,
                        apiKeyError = null,
                    )
                }
                _events.tryEmit(SettingsEvent.ApiKeyCleared)
                refreshBalance(force = true)
            } catch (_: Exception) {
                _events.tryEmit(SettingsEvent.ApiKeyClearFailed)
            }
        }
    }

    fun saveDefaultPrompt() {
        val state = _uiState.value
        if (state.isSavingPrompt) return
        val prompt = state.defaultPromptDraft.trim()
        viewModelScope.launch {
            _uiState.update { it.copy(isSavingPrompt = true) }
            try {
                repository.saveDefaultPrompt(prompt)
                _uiState.update { latest ->
                    latest.copy(
                        isSavingPrompt = false,
                        defaultPromptDraft = prompt,
                        savedDefaultPrompt = prompt,
                        promptDirty = false,
                    )
                }
                _events.tryEmit(SettingsEvent.PromptSaved)
            } catch (_: Exception) {
                _uiState.update { it.copy(isSavingPrompt = false) }
                _events.tryEmit(SettingsEvent.PromptSaveFailed)
            }
        }
    }

    fun setWebSearchEnabled(enabled: Boolean) {
        val previous = _uiState.value.webSearchEnabled
        if (previous == enabled) return
        _uiState.update { it.copy(webSearchEnabled = enabled) }
        viewModelScope.launch {
            try {
                repository.setWebSearchEnabled(enabled)
            } catch (_: Exception) {
                _uiState.update { it.copy(webSearchEnabled = previous) }
                _events.tryEmit(SettingsEvent.WebSearchSaveFailed)
            }
        }
    }

    fun setThinkingEnabled(enabled: Boolean) {
        val previous = _uiState.value.thinkingEnabled
        if (previous == enabled) return
        _uiState.update { it.copy(thinkingEnabled = enabled) }
        viewModelScope.launch {
            try {
                repository.setThinkingEnabled(enabled)
            } catch (_: Exception) {
                _uiState.update { it.copy(thinkingEnabled = previous) }
                _events.tryEmit(SettingsEvent.ThinkingSaveFailed)
            }
        }
    }

    // ---- 余额查询与自动刷新 ----

    fun startAutoRefresh() {
        refreshBalance()
        if (autoRefreshJob?.isActive == true) return
        autoRefreshJob = viewModelScope.launch {
            while (isActive) {
                delay(AUTO_REFRESH_INTERVAL_MILLIS)
                refreshBalance()
            }
        }
    }

    fun stopAutoRefresh() {
        autoRefreshJob?.cancel()
        autoRefreshJob = null
    }

    /** 点击余额、保存 Key 或定时器触发；强制刷新用于切换 Key 和手动重试。 */
    fun refreshBalance(force: Boolean = false) {
        if (!force) {
            when (val current = _uiState.value.balance) {
                BalanceUiState.Loading -> return
                is BalanceUiState.Ready -> if (current.isRefreshing) return
                else -> Unit
            }
        }

        val key = _uiState.value.savedApiKey
        balanceJob?.cancel()
        val generation = ++balanceGeneration

        if (key == null) {
            _uiState.update { it.copy(balance = BalanceUiState.NoKey) }
            return
        }

        _uiState.update { state ->
            state.copy(
                balance = when (val previous = state.balance) {
                    is BalanceUiState.Ready -> previous.copy(isRefreshing = true)
                    else -> BalanceUiState.Loading
                },
            )
        }

        balanceJob = viewModelScope.launch {
            val result = api.fetchBalance(key)
            if (generation != balanceGeneration || _uiState.value.savedApiKey != key) return@launch

            _uiState.update { state ->
                val previousUpdatedAt = (state.balance as? BalanceUiState.Ready)?.updatedAtMillis
                state.copy(
                    balance = when (result) {
                        is ApiResult.Success -> BalanceUiState.Ready(
                            balance = result.value,
                            updatedAtMillis = System.currentTimeMillis(),
                            isRefreshing = false,
                        )

                        is ApiResult.Failure -> BalanceUiState.Failed(
                            failure = result.failure.toBalanceFailure(),
                            lastUpdatedAtMillis = previousUpdatedAt,
                        )
                    },
                )
            }
        }
    }

    private fun ApiFailure.toBalanceFailure(): BalanceFailure = when (this) {
        ApiFailure.Network -> BalanceFailure.Network
        ApiFailure.InvalidResponse -> BalanceFailure.InvalidResponse
        is ApiFailure.StreamError -> BalanceFailure.Unknown()
        is ApiFailure.Http -> when (statusCode) {
            401 -> BalanceFailure.Unauthorized
            402 -> BalanceFailure.InsufficientBalance
            403 -> BalanceFailure.Forbidden
            408 -> BalanceFailure.Network
            429 -> BalanceFailure.RateLimited
            in 500..599 -> BalanceFailure.ServerUnavailable
            400, 422 -> BalanceFailure.RequestRejected(statusCode)
            else -> BalanceFailure.Unknown(statusCode)
        }
    }

    companion object {
        const val AUTO_REFRESH_INTERVAL_MILLIS = 60_000L
    }
}
