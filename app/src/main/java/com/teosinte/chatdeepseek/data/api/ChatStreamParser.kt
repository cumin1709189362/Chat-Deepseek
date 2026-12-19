package com.teosinte.chatdeepseek.data.api

import org.json.JSONObject

/** 单条 SSE `data:` 载荷的解析结果。 */
sealed interface ChatStreamFrame {
    data class Delta(
        val content: String? = null,
        val reasoningContent: String? = null,
    ) : ChatStreamFrame

    data object Done : ChatStreamFrame

    data class Failed(val failure: ApiFailure) : ChatStreamFrame
}

/**
 * 只提取 Chat Completions 里用于文本渲染的增量字段；工具调用、引用、用量等
 * 扩展字段由服务端继续返回，但本阶段不用于界面。
 */
object ChatStreamParser {

    /** 返回 `data:` 后的 JSON 或 `[DONE]`；空行、注释和事件字段返回 null。 */
    fun extractData(line: String): String? {
        if (!line.startsWith("data:")) return null
        return line.substring(5).trimStart()
    }

    @Throws(org.json.JSONException::class)
    fun parseData(data: String): ChatStreamFrame {
        if (data.trim() == "[DONE]") return ChatStreamFrame.Done

        val root = JSONObject(data)
        val error = root.optJSONObject("error")
        if (error != null) {
            return ChatStreamFrame.Failed(
                ApiFailure.StreamError(error.optString("message").takeIf { it.isNotBlank() }),
            )
        }

        val choices = root.optJSONArray("choices")
        if (choices == null || choices.length() == 0) return ChatStreamFrame.Delta()
        val delta = choices.optJSONObject(0)?.optJSONObject("delta") ?: return ChatStreamFrame.Delta()

        val content = delta.optString("content")
            .takeIf { delta.has("content") && !delta.isNull("content") && it.isNotEmpty() }
        val reasoning = delta.optString("reasoning_content")
            .takeIf { delta.has("reasoning_content") && !delta.isNull("reasoning_content") && it.isNotEmpty() }
        return ChatStreamFrame.Delta(content = content, reasoningContent = reasoning)
    }
}
