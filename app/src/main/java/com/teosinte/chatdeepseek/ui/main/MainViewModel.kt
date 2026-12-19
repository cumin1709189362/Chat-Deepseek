package com.teosinte.chatdeepseek.ui.main

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.teosinte.chatdeepseek.ChatDeepseekApplication
import com.teosinte.chatdeepseek.data.api.ChatApiException
import com.teosinte.chatdeepseek.data.api.ChatRequestMessage
import com.teosinte.chatdeepseek.data.api.ChatRole
import com.teosinte.chatdeepseek.data.api.ChatStreamFrame
import com.teosinte.chatdeepseek.data.api.DeepSeekChatRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 主页状态：思考模式继续与设置页共用 DataStore；消息、草稿与流式状态只保存在
 * ViewModel 内，阶段 C 按约定不引入 Room/历史持久化。
 */
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as ChatDeepseekApplication
    private val repository = app.settingsRepository
    private val api = app.deepSeekApi

    private val _thinkingEnabled = MutableStateFlow(false)
    val thinkingEnabled = _thinkingEnabled.asStateFlow()

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<MainEvent>(extraBufferCapacity = 4)
    val events = _events.asSharedFlow()

    /** 流式正文快照；单槽丢弃最旧值，慢收集者只会错过中间态，不会积压 token 或丢失完整快照。 */
    private val _streamingUpdates = MutableSharedFlow<StreamingContentUpdate>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val streamingUpdates = _streamingUpdates.asSharedFlow()

    private var nextMessageId = 1L

    init {
        viewModelScope.launch {
            repository.settings
                .map { it.thinkingEnabled }
                .distinctUntilChanged()
                .collect { _thinkingEnabled.value = it }
        }
    }

    fun onDraftChanged(value: String) {
        _uiState.update { state ->
            if (state.draft == value) state else state.copy(draft = value)
        }
    }

    /** 先更新 Chip 的选中态，再写入 DataStore；写入失败时回滚，避免界面显示未保存的模式。 */
    fun setThinkingEnabled(enabled: Boolean) {
        val previous = _thinkingEnabled.value
        if (previous == enabled) return
        _thinkingEnabled.value = enabled
        viewModelScope.launch {
            try {
                repository.setThinkingEnabled(enabled)
            } catch (_: Exception) {
                _thinkingEnabled.compareAndSet(enabled, previous)
                _events.tryEmit(MainEvent.ThinkingSaveFailed)
            }
        }
    }

    /**
     * 发送一条用户消息并开始流式回答。API Key、System Prompt、网络搜索和思考强度
     * 都读取发送时的设置快照；请求失败不会重试或伪造回答。
     */
    fun sendMessage() {
        val snapshot = _uiState.value
        val text = snapshot.draft.trim()
        if (text.isEmpty() || snapshot.isStreaming) return

        // 同步占位可防止快速连点重复发送；Key 缺失或启动失败时恢复草稿。
        _uiState.update { it.copy(draft = "", isStreaming = true) }
        viewModelScope.launch {
            val settings = try {
                repository.settings.first()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                restoreFailedPreflight(snapshot.draft, text)
                _events.tryEmit(MainEvent.SettingsReadFailed)
                return@launch
            }

            val apiKey = settings.apiKey
            if (apiKey.isNullOrBlank()) {
                restoreFailedPreflight(snapshot.draft, text)
                _events.tryEmit(MainEvent.ApiKeyRequired)
                return@launch
            }

            val requestMessages = snapshot.messages.toRequestMessages() + ChatRequestMessage(ChatRole.USER, text)
            val requestJson = try {
                DeepSeekChatRequest.buildJson(requestMessages, settings).toString()
            } catch (_: Exception) {
                restoreFailedPreflight(snapshot.draft, text)
                _events.tryEmit(MainEvent.ChatFailed(ChatFailure.UNKNOWN))
                return@launch
            }

            val userId = nextMessageId++
            val assistantId = nextMessageId++
            val userMessage = ChatMessage(id = userId, role = ChatRole.USER, content = text)
            val assistantPlaceholder = ChatMessage(
                id = assistantId,
                role = ChatRole.ASSISTANT,
                content = "",
                status = ChatMessageStatus.STREAMING,
                usedThinking = settings.thinkingEnabled,
            )
            _uiState.update { state ->
                state.copy(messages = state.messages + userMessage + assistantPlaceholder, isStreaming = true)
            }

            val reasoning = StringBuilder()
            val content = StreamingTextBuffer()
            try {
                api.streamChat(apiKey, requestJson).collect { frame ->
                    if (frame is ChatStreamFrame.Delta) {
                        frame.reasoningContent?.let(reasoning::append)
                        frame.content?.let { delta ->
                            content.append(delta)?.let { snapshot ->
                                _streamingUpdates.tryEmit(
                                    StreamingContentUpdate(assistantId, snapshot),
                                )
                            }
                        }
                    }
                }
                finishAssistant(
                    id = assistantId,
                    content = content.snapshot(),
                    reasoning = reasoning.toString().takeIf { it.isNotEmpty() },
                )
            } catch (error: CancellationException) {
                throw error
            } catch (error: ChatApiException) {
                failAssistant(
                    id = assistantId,
                    content = content.snapshot(),
                    failure = error.failure.toChatFailure(),
                    reasoning = reasoning.toString(),
                )
            } catch (_: Exception) {
                failAssistant(
                    id = assistantId,
                    content = content.snapshot(),
                    failure = ChatFailure.UNKNOWN,
                    reasoning = reasoning.toString(),
                )
            } finally {
                _uiState.update { it.copy(isStreaming = false) }
            }
        }
    }

    private fun restoreFailedPreflight(originalDraft: String, sentText: String) {
        _uiState.update { state ->
            state.copy(
                isStreaming = false,
                draft = when {
                    state.draft.isEmpty() -> originalDraft
                    // 占位期间用户已开始输入新草稿时不覆盖它；只把未发出的内容补回。
                    !state.draft.contains(sentText) -> sentText + state.draft
                    else -> state.draft
                },
            )
        }
    }

    private fun finishAssistant(id: Long, content: String, reasoning: String?) {
        _uiState.update { state ->
            val index = state.messages.indexOfFirst { it.id == id }
            if (index < 0) return@update state
            val updated = state.messages.toMutableList()
            val message = updated[index]
            updated[index] = message.copy(
                content = content,
                status = ChatMessageStatus.COMPLETE,
                reasoningContent = reasoning ?: message.reasoningContent,
                failure = null,
            )
            state.copy(messages = updated, isStreaming = false)
        }
    }

    private fun failAssistant(id: Long, content: String, failure: ChatFailure, reasoning: String) {
        _uiState.update { state ->
            val index = state.messages.indexOfFirst { it.id == id }
            if (index < 0) return@update state
            val updated = state.messages.toMutableList()
            val message = updated[index]
            updated[index] = message.copy(
                content = content,
                status = ChatMessageStatus.FAILED,
                failure = failure,
                reasoningContent = reasoning.takeIf { it.isNotEmpty() } ?: message.reasoningContent,
            )
            state.copy(messages = updated, isStreaming = false)
        }
    }

    /** 只回传已完成且有正文的历史；失败或仍在流式更新的回答不进入下一轮上下文。 */
    private fun List<ChatMessage>.toRequestMessages(): List<ChatRequestMessage> = mapNotNull { message ->
        when (message.role) {
            ChatRole.USER -> message.content.takeIf { it.isNotBlank() }?.let {
                ChatRequestMessage(ChatRole.USER, it)
            }

            ChatRole.ASSISTANT -> if (
                message.status == ChatMessageStatus.COMPLETE && message.content.isNotBlank()
            ) {
                ChatRequestMessage(
                    role = ChatRole.ASSISTANT,
                    content = message.content,
                    reasoningContent = message.reasoningContent,
                )
            } else {
                null
            }
        }
    }
}

sealed interface MainEvent {
    data object ThinkingSaveFailed : MainEvent
    data object ApiKeyRequired : MainEvent
    data object SettingsReadFailed : MainEvent
    data class ChatFailed(val failure: ChatFailure) : MainEvent
}
