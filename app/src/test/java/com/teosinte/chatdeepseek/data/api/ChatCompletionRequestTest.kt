package com.teosinte.chatdeepseek.data.api

import com.teosinte.chatdeepseek.data.settings.AppSettings
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatCompletionRequestTest {

    @Test
    fun defaultRequest_usesFlashNoneAndWebSearchTool() {
        val body = DeepSeekChatRequest.buildJson(
            messages = listOf(ChatRequestMessage(ChatRole.USER, "你好")),
            settings = AppSettings(),
        )

        assertEquals("deepseek-flash", body.getString("model"))
        assertEquals("none", body.getString("reasoning_effort"))
        assertTrue(body.getBoolean("stream"))
        val messages = body.getJSONArray("messages")
        assertEquals(1, messages.length())
        assertEquals("user", messages.getJSONObject(0).getString("role"))
        assertEquals("你好", messages.getJSONObject(0).getString("content"))
        val tools = body.getJSONArray("tools")
        assertEquals(1, tools.length())
        assertEquals("deepseek_web_search", tools.getJSONObject(0).getString("type"))
    }

    @Test
    fun enabledThinkingAndDisabledSearch_mapToLowAndOmitTools() {
        val body = DeepSeekChatRequest.buildJson(
            messages = listOf(ChatRequestMessage(ChatRole.USER, "问题")),
            settings = AppSettings(thinkingEnabled = true, webSearchEnabled = false),
        )

        assertEquals("low", body.getString("reasoning_effort"))
        assertFalse(body.has("tools"))
    }

    @Test
    fun defaultPrompt_isSentAsLeadingSystemMessageAndBlankPromptIsOmitted() {
        val messages = listOf(ChatRequestMessage(ChatRole.USER, "你好"))
        val withPrompt = DeepSeekChatRequest.buildJson(
            messages,
            AppSettings(defaultPrompt = "你是一位严谨的助手。"),
        )
        val system = withPrompt.getJSONArray("messages").getJSONObject(0)
        assertEquals("system", system.getString("role"))
        assertEquals("你是一位严谨的助手。", system.getString("content"))
        assertEquals(2, withPrompt.getJSONArray("messages").length())

        val withoutPrompt = DeepSeekChatRequest.buildJson(messages, AppSettings(defaultPrompt = ""))
        assertEquals(1, withoutPrompt.getJSONArray("messages").length())
        assertEquals("user", withoutPrompt.getJSONArray("messages").getJSONObject(0).getString("role"))
    }

    @Test
    fun historyWithTools_returnsAssistantReasoningContent() {
        val body = DeepSeekChatRequest.buildJson(
            messages = listOf(
                ChatRequestMessage(ChatRole.USER, "第一问"),
                ChatRequestMessage(ChatRole.ASSISTANT, "第一答", reasoningContent = "推理内容"),
                ChatRequestMessage(ChatRole.USER, "第二问"),
            ),
            settings = AppSettings(webSearchEnabled = true, thinkingEnabled = true),
        )

        val history = body.getJSONArray("messages")
        assertEquals(3, history.length())
        assertEquals("assistant", history.getJSONObject(1).getString("role"))
        assertEquals("第一答", history.getJSONObject(1).getString("content"))
        assertEquals("推理内容", history.getJSONObject(1).getString("reasoning_content"))
        assertFalse(history.getJSONObject(0).has("reasoning_content"))
        assertFalse(history.getJSONObject(2).has("reasoning_content"))
    }

    @Test
    fun historyWithoutTools_doesNotSendReasoningContent() {
        val body = DeepSeekChatRequest.buildJson(
            messages = listOf(
                ChatRequestMessage(ChatRole.USER, "第一问"),
                ChatRequestMessage(ChatRole.ASSISTANT, "第一答", reasoningContent = "推理内容"),
                ChatRequestMessage(ChatRole.USER, "第二问"),
            ),
            settings = AppSettings(webSearchEnabled = false, thinkingEnabled = true),
        )

        val history = body.getJSONArray("messages")
        assertFalse(history.getJSONObject(1).has("reasoning_content"))
        assertFalse(body.has("tools"))
        assertEquals("low", body.getString("reasoning_effort"))
    }

    @Test
    fun historyWithTools_omitsReasoningFieldWhenTurnWasNotThinking() {
        val body = DeepSeekChatRequest.buildJson(
            messages = listOf(
                ChatRequestMessage(ChatRole.USER, "第一问"),
                ChatRequestMessage(ChatRole.ASSISTANT, "第一答", reasoningContent = null),
                ChatRequestMessage(ChatRole.USER, "第二问"),
            ),
            settings = AppSettings(webSearchEnabled = true, thinkingEnabled = false),
        )

        val assistant = body.getJSONArray("messages").getJSONObject(1)
        assertEquals("assistant", assistant.getString("role"))
        assertFalse(assistant.has("reasoning_content"))
        assertEquals("none", body.getString("reasoning_effort"))
        assertTrue(body.getJSONArray("tools").getJSONObject(0).has("type"))
    }

    @Test
    fun requestJson_isSerializableForTheNetwork() {
        val body = DeepSeekChatRequest.buildJson(
            listOf(ChatRequestMessage(ChatRole.USER, "你好\n世界")),
            AppSettings(defaultPrompt = "规则", thinkingEnabled = true, webSearchEnabled = true),
        )
        val roundTrip = JSONObject(body.toString())

        assertEquals("low", roundTrip.getString("reasoning_effort"))
        assertEquals("你好\n世界", roundTrip.getJSONArray("messages").getJSONObject(1).getString("content"))
        assertTrue(roundTrip.toString().contains("\"stream\":true"))
    }
}
