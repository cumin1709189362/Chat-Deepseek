package com.teosinte.chatdeepseek.ui.main

import androidx.annotation.StringRes
import com.teosinte.chatdeepseek.R
import com.teosinte.chatdeepseek.data.api.ApiFailure
import com.teosinte.chatdeepseek.data.api.ChatRole

enum class ChatMessageStatus {
    STREAMING,
    COMPLETE,
    FAILED,
}

/** 聊天请求失败的展示分类；不保存 API Key 或服务端原始响应到消息模型。 */
enum class ChatFailure {
    NETWORK,
    UNAUTHORIZED,
    INSUFFICIENT_BALANCE,
    FORBIDDEN,
    RATE_LIMITED,
    SERVER_UNAVAILABLE,
    REQUEST_REJECTED,
    INVALID_RESPONSE,
    INTERRUPTED,
    UNKNOWN,
}

data class ChatMessage(
    val id: Long,
    val role: ChatRole,
    val content: String,
    val reasoningContent: String? = null,
    val status: ChatMessageStatus = ChatMessageStatus.COMPLETE,
    val failure: ChatFailure? = null,
    /** 仅用于流式占位提示，标记本轮发送时的思考模式快照。 */
    val usedThinking: Boolean = false,
)

data class MainUiState(
    val messages: List<ChatMessage> = emptyList(),
    val draft: String = "",
    val isStreaming: Boolean = false,
)

/** 节流后的 AI 正文完整快照；只携带当前 messageId，不触发整份消息列表 Diff。 */
data class StreamingContentUpdate(
    val messageId: Long,
    val content: String,
)

fun ApiFailure.toChatFailure(): ChatFailure = when (this) {
    ApiFailure.Network -> ChatFailure.NETWORK
    ApiFailure.InvalidResponse -> ChatFailure.INVALID_RESPONSE
    is ApiFailure.StreamError -> ChatFailure.INTERRUPTED
    is ApiFailure.Http -> when (statusCode) {
        401 -> ChatFailure.UNAUTHORIZED
        402 -> ChatFailure.INSUFFICIENT_BALANCE
        403 -> ChatFailure.FORBIDDEN
        408 -> ChatFailure.NETWORK
        429 -> ChatFailure.RATE_LIMITED
        in 500..599 -> ChatFailure.SERVER_UNAVAILABLE
        400, 422 -> ChatFailure.REQUEST_REJECTED
        else -> ChatFailure.UNKNOWN
    }
}

@StringRes
fun ChatFailure.messageRes(): Int = when (this) {
    ChatFailure.NETWORK -> R.string.chat_error_network
    ChatFailure.UNAUTHORIZED -> R.string.chat_error_unauthorized
    ChatFailure.INSUFFICIENT_BALANCE -> R.string.chat_error_insufficient
    ChatFailure.FORBIDDEN -> R.string.chat_error_forbidden
    ChatFailure.RATE_LIMITED -> R.string.chat_error_rate_limited
    ChatFailure.SERVER_UNAVAILABLE -> R.string.chat_error_server
    ChatFailure.REQUEST_REJECTED -> R.string.chat_error_rejected
    ChatFailure.INVALID_RESPONSE -> R.string.chat_error_invalid_response
    ChatFailure.INTERRUPTED -> R.string.chat_error_interrupted
    ChatFailure.UNKNOWN -> R.string.chat_error_unknown
}
