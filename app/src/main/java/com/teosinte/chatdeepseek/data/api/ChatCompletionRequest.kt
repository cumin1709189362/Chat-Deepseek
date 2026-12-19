package com.teosinte.chatdeepseek.data.api

import com.teosinte.chatdeepseek.data.settings.AppSettings
import org.json.JSONArray
import org.json.JSONObject

enum class ChatRole(val wireValue: String) {
    USER("user"),
    ASSISTANT("assistant"),
}

data class ChatRequestMessage(
    val role: ChatRole,
    val content: String,
    val reasoningContent: String? = null,
)

/**
 * 构造 DeepSeek Chat Completions 请求。字段名与取值来自官方 2026-12-19 文档：
 * `model`、`messages`、`stream`、`reasoning_effort`，以及开启搜索时的
 * `tools: [{"type":"deepseek_web_search"}]`。
 */
object DeepSeekChatRequest {

    fun buildJson(messages: List<ChatRequestMessage>, settings: AppSettings): JSONObject {
        val wireMessages = JSONArray()

        if (settings.defaultPrompt.isNotBlank()) {
            wireMessages.put(
                JSONObject()
                    .put("role", "system")
                    .put("content", settings.defaultPrompt),
            )
        }

        messages.forEach { message ->
            val item = JSONObject()
                .put("role", message.role.wireValue)
                .put("content", message.content)
            // 官方思考模式文档：携带 tools 的请求，历史 assistant 的 reasoning_content
            // 需要回传；未思考的轮次没有该字段，因此这里只在收到过时写入。
            if (message.role == ChatRole.ASSISTANT && settings.webSearchEnabled && message.reasoningContent != null) {
                item.put("reasoning_content", message.reasoningContent)
            }
            wireMessages.put(item)
        }

        val body = JSONObject()
            .put("model", AppSettings.MODEL)
            .put("messages", wireMessages)
            .put("reasoning_effort", settings.reasoningEffort)
            .put("stream", true)

        if (settings.webSearchEnabled) {
            body.put(
                "tools",
                JSONArray().put(JSONObject().put("type", AppSettings.WEB_SEARCH_TOOL)),
            )
        }
        return body
    }
}
