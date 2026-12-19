package com.teosinte.chatdeepseek

import android.os.Bundle
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.teosinte.chatdeepseek.databinding.ActivitySettingsBinding
import com.teosinte.chatdeepseek.ui.settings.ApiKeyInputError
import com.teosinte.chatdeepseek.ui.settings.BalanceFailure
import com.teosinte.chatdeepseek.ui.settings.BalanceFormatter
import com.teosinte.chatdeepseek.ui.settings.BalanceUiState
import com.teosinte.chatdeepseek.ui.settings.SettingsEvent
import com.teosinte.chatdeepseek.ui.settings.SettingsUiState
import com.teosinte.chatdeepseek.ui.settings.SettingsViewModel
import kotlinx.coroutines.launch

/** 阶段 B 的设置页：只观察 ViewModel 状态，并把用户操作转成明确的事件。 */
class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private val viewModel: SettingsViewModel by viewModels()
    private var rendering = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        applySafeAreaAndImeInsets()
        bindActions()
        observeState()
    }

    override fun onStart() {
        super.onStart()
        // 每次进入前台立即查一次；停留期间由 ViewModel 的定时器刷新。
        viewModel.startAutoRefresh()
    }

    override fun onStop() {
        viewModel.stopAutoRefresh()
        super.onStop()
    }

    private fun applySafeAreaAndImeInsets() {
        val root = binding.root
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, windowInsets ->
            val safeDrawing = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
            )
            val ime = windowInsets.getInsets(WindowInsetsCompat.Type.ime())
            view.updatePadding(
                left = safeDrawing.left,
                top = safeDrawing.top,
                right = safeDrawing.right,
                bottom = maxOf(safeDrawing.bottom, ime.bottom),
            )
            windowInsets
        }
        ViewCompat.requestApplyInsets(root)
    }

    private fun bindActions() {
        binding.backButton.setOnClickListener { onBackPressedDispatcher.onBackPressed() }

        binding.balanceCard.setOnClickListener {
            if (viewModel.uiState.value.balance is BalanceUiState.NoKey) {
                showSnackbar(R.string.settings_need_api_key)
            } else {
                viewModel.refreshBalance()
            }
        }

        binding.apiKeyInput.doAfterTextChanged { text ->
            if (!rendering) viewModel.onApiKeyDraftChanged(text?.toString().orEmpty())
        }
        binding.saveApiKeyButton.setOnClickListener { viewModel.saveApiKey() }
        binding.clearApiKeyButton.setOnClickListener { confirmClearApiKey() }

        binding.defaultPromptInput.doAfterTextChanged { text ->
            if (!rendering) viewModel.onDefaultPromptDraftChanged(text?.toString().orEmpty())
        }
        binding.savePromptButton.setOnClickListener { viewModel.saveDefaultPrompt() }

        binding.webSearchSwitch.setOnCheckedChangeListener { _, checked ->
            if (!rendering) viewModel.setWebSearchEnabled(checked)
        }
        binding.thinkingSwitch.setOnCheckedChangeListener { _, checked ->
            if (!rendering) viewModel.setThinkingEnabled(checked)
        }
    }

    private fun observeState() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.uiState.collect(::render) }
                launch { viewModel.events.collect(::showEvent) }
            }
        }
    }

    private fun render(state: SettingsUiState) {
        renderApiKey(state)
        renderPrompt(state)
        renderSwitches(state)
        renderBalance(state.balance)
    }

    private fun renderApiKey(state: SettingsUiState) {
        if (binding.apiKeyInput.text.toString() != state.apiKeyDraft) {
            rendering = true
            binding.apiKeyInput.setText(state.apiKeyDraft)
            binding.apiKeyInput.setSelection(state.apiKeyDraft.length)
            rendering = false
        }
        binding.apiKeyLayout.error = when (state.apiKeyError) {
            ApiKeyInputError.BLANK -> getString(R.string.settings_api_error_blank)
            ApiKeyInputError.INVALID_CHARACTERS -> getString(R.string.settings_api_error_invalid)
            null -> null
        }
        binding.saveApiKeyButton.isEnabled =
            !state.isLoading && !state.isSavingApiKey && (state.apiKeyDirty || state.apiKeyDraft.isNotEmpty())
        binding.saveApiKeyButton.text = getString(
            if (state.isSavingApiKey) R.string.settings_api_saving else R.string.settings_api_save,
        )
        binding.clearApiKeyButton.isVisible = state.savedApiKey != null && !state.isSavingApiKey
    }

    private fun renderPrompt(state: SettingsUiState) {
        if (binding.defaultPromptInput.text.toString() != state.defaultPromptDraft) {
            rendering = true
            binding.defaultPromptInput.setText(state.defaultPromptDraft)
            binding.defaultPromptInput.setSelection(state.defaultPromptDraft.length)
            rendering = false
        }
        binding.savePromptButton.isEnabled = state.promptDirty && !state.isSavingPrompt && !state.isLoading
        binding.savePromptButton.text = getString(
            if (state.isSavingPrompt) R.string.settings_prompt_saving else R.string.settings_prompt_save,
        )
        binding.promptStateText.text = getString(
            when {
                state.isSavingPrompt -> R.string.settings_prompt_saving
                state.promptDirty -> R.string.settings_prompt_unsaved
                else -> R.string.settings_prompt_saved
            },
        )
    }

    private fun renderSwitches(state: SettingsUiState) {
        rendering = true
        binding.webSearchSwitch.isChecked = state.webSearchEnabled
        binding.thinkingSwitch.isChecked = state.thinkingEnabled
        binding.webSearchSwitch.isEnabled = !state.isLoading
        binding.thinkingSwitch.isEnabled = !state.isLoading
        rendering = false
    }

    private fun renderBalance(balance: BalanceUiState) {
        val showProgress = balance is BalanceUiState.Loading ||
            (balance is BalanceUiState.Ready && balance.isRefreshing)
        binding.balanceProgress.isVisible = showProgress
        binding.balanceAvailability.isVisible = false

        val value = binding.balanceValue
        when (balance) {
            BalanceUiState.NoKey -> {
                setBalanceText(value, R.string.settings_balance_no_key, R.style.TextAppearance_ChatDeepseek_BalanceMessage)
                value.setTextColor(ContextCompat.getColor(this, R.color.chat_text_secondary))
                binding.balanceMeta.text = getString(R.string.settings_balance_no_key_hint)
            }

            BalanceUiState.Loading -> {
                setBalanceText(value, R.string.settings_balance_loading, R.style.TextAppearance_ChatDeepseek_BalanceMessage)
                value.setTextColor(ContextCompat.getColor(this, R.color.chat_text_secondary))
                binding.balanceMeta.text = getString(R.string.settings_balance_loading_hint)
            }

            is BalanceUiState.Ready -> {
                val displayText = BalanceFormatter.displayText(balance.balance)
                    .ifEmpty { getString(R.string.settings_balance_empty) }
                setBalanceText(value, displayText, R.style.TextAppearance_ChatDeepseek_BalanceValue)
                value.setTextColor(ContextCompat.getColor(this, R.color.chat_text_primary))
                binding.balanceAvailability.isVisible = !balance.balance.isAvailable
                binding.balanceMeta.text = if (balance.isRefreshing) {
                    getString(R.string.settings_balance_refreshing)
                } else {
                    getString(
                        R.string.settings_balance_updated,
                        BalanceFormatter.formatUpdatedAt(balance.updatedAtMillis),
                    )
                }
            }

            is BalanceUiState.Failed -> {
                setBalanceText(
                    value,
                    balanceFailureText(balance.failure),
                    R.style.TextAppearance_ChatDeepseek_BalanceMessage,
                )
                value.setTextColor(ContextCompat.getColor(this, R.color.chat_error))
                binding.balanceMeta.text = balance.lastUpdatedAtMillis?.let { timestamp ->
                    getString(
                        R.string.settings_balance_failed_after,
                        BalanceFormatter.formatUpdatedAt(timestamp),
                    )
                } ?: getString(R.string.settings_balance_failed_hint)
            }
        }
    }

    private fun setBalanceText(view: TextView, text: String, appearance: Int) {
        view.setTextAppearance(appearance)
        view.text = text
    }

    private fun setBalanceText(view: TextView, @StringRes textRes: Int, appearance: Int) {
        view.setTextAppearance(appearance)
        view.setText(textRes)
    }

    private fun balanceFailureText(failure: BalanceFailure): String = when (failure) {
        BalanceFailure.Network -> getString(R.string.settings_balance_error_network)
        BalanceFailure.Unauthorized -> getString(R.string.settings_balance_error_unauthorized)
        BalanceFailure.InsufficientBalance -> getString(R.string.settings_balance_error_insufficient)
        BalanceFailure.Forbidden -> getString(R.string.settings_balance_error_forbidden)
        BalanceFailure.RateLimited -> getString(R.string.settings_balance_error_rate_limited)
        BalanceFailure.ServerUnavailable -> getString(R.string.settings_balance_error_server)
        is BalanceFailure.RequestRejected -> getString(
            R.string.settings_balance_error_rejected,
            failure.statusCode,
        )
        BalanceFailure.InvalidResponse -> getString(R.string.settings_balance_error_invalid_response)
        is BalanceFailure.Unknown -> failure.statusCode?.let {
            getString(R.string.settings_balance_error_unknown_http, it)
        } ?: getString(R.string.settings_balance_error_unknown)
    }

    private fun confirmClearApiKey() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.settings_clear_key_title)
            .setMessage(R.string.settings_clear_key_message)
            .setNegativeButton(R.string.settings_cancel, null)
            .setPositiveButton(R.string.settings_clear) { _, _ -> viewModel.clearApiKey() }
            .show()
    }

    private fun showEvent(event: SettingsEvent) {
        showSnackbar(
            when (event) {
                SettingsEvent.ApiKeySaved -> R.string.settings_snackbar_key_saved
                SettingsEvent.ApiKeySaveFailed -> R.string.settings_snackbar_key_save_failed
                SettingsEvent.ApiKeyCleared -> R.string.settings_snackbar_key_cleared
                SettingsEvent.ApiKeyClearFailed -> R.string.settings_snackbar_key_clear_failed
                SettingsEvent.PromptSaved -> R.string.settings_snackbar_prompt_saved
                SettingsEvent.PromptSaveFailed -> R.string.settings_snackbar_prompt_save_failed
                SettingsEvent.WebSearchSaveFailed -> R.string.settings_snackbar_web_search_save_failed
                SettingsEvent.ThinkingSaveFailed -> R.string.settings_snackbar_thinking_save_failed
            },
        )
    }

    private fun showSnackbar(@StringRes messageRes: Int) {
        Snackbar.make(binding.root, messageRes, Snackbar.LENGTH_SHORT).show()
    }
}
