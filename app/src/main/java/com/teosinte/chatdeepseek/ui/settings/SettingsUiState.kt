package com.teosinte.chatdeepseek.ui.settings

import com.teosinte.chatdeepseek.data.api.AccountBalance
import com.teosinte.chatdeepseek.data.settings.AppSettings

enum class ApiKeyInputError {
    BLANK,
    INVALID_CHARACTERS,
}

/** 余额查询失败的展示分类，不携带服务端原始响应或 API Key。 */
sealed interface BalanceFailure {
    data object Network : BalanceFailure
    data object Unauthorized : BalanceFailure
    data object InsufficientBalance : BalanceFailure
    data object Forbidden : BalanceFailure
    data object RateLimited : BalanceFailure
    data object ServerUnavailable : BalanceFailure
    data class RequestRejected(val statusCode: Int) : BalanceFailure
    data object InvalidResponse : BalanceFailure
    data class Unknown(val statusCode: Int? = null) : BalanceFailure
}

sealed interface BalanceUiState {
    data object NoKey : BalanceUiState
    data object Loading : BalanceUiState
    data class Ready(
        val balance: AccountBalance,
        val updatedAtMillis: Long,
        val isRefreshing: Boolean = false,
    ) : BalanceUiState

    data class Failed(
        val failure: BalanceFailure,
        val lastUpdatedAtMillis: Long? = null,
    ) : BalanceUiState
}

data class SettingsUiState(
    val isLoading: Boolean = true,
    val apiKeyDraft: String = "",
    val savedApiKey: String? = null,
    val apiKeyDirty: Boolean = false,
    val apiKeyError: ApiKeyInputError? = null,
    val isSavingApiKey: Boolean = false,
    val defaultPromptDraft: String = AppSettings.DEFAULT_SYSTEM_PROMPT,
    val savedDefaultPrompt: String = AppSettings.DEFAULT_SYSTEM_PROMPT,
    val promptDirty: Boolean = false,
    val isSavingPrompt: Boolean = false,
    val webSearchEnabled: Boolean = true,
    val thinkingEnabled: Boolean = false,
    val balance: BalanceUiState = BalanceUiState.NoKey,
)

sealed interface SettingsEvent {
    data object ApiKeySaved : SettingsEvent
    data object ApiKeySaveFailed : SettingsEvent
    data object ApiKeyCleared : SettingsEvent
    data object ApiKeyClearFailed : SettingsEvent
    data object PromptSaved : SettingsEvent
    data object PromptSaveFailed : SettingsEvent
    data object WebSearchSaveFailed : SettingsEvent
    data object ThinkingSaveFailed : SettingsEvent
}
