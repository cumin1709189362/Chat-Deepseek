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
        assertEquals(2, messages.length())
        assertEquals("system", messages.getJSONObject(0).getString("role"))
        assertEquals(AppSettings.DEFAULT_SYSTEM_PROMPT, messages.getJSONObject(0).getString("content"))
        assertEquals("user", messages.getJSONObject(1).getString("role"))
        assertEquals("你好", messages.getJSONObject(1).getString("content"))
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
    fun builtInPrompt_isSentAsLeadingSystemMessageWhenPromptIsOmittedOrBlank() {
        val messages = listOf(ChatRequestMessage(ChatRole.USER, "你好"))
        listOf(AppSettings(), AppSettings(defaultPrompt = ""), AppSettings(defaultPrompt = " \n ")).forEach { settings ->
            val body = DeepSeekChatRequest.buildJson(messages, settings)
            val wireMessages = body.getJSONArray("messages")

            assertEquals(2, wireMessages.length())
            assertEquals("system", wireMessages.getJSONObject(0).getString("role"))
            assertEquals(AppSettings.DEFAULT_SYSTEM_PROMPT, wireMessages.getJSONObject(0).getString("content"))
            assertEquals("user", wireMessages.getJSONObject(1).getString("role"))
        }
    }

    @Test
    fun customPrompt_isSentVerbatimWithoutForcingBuiltInRules() {
        val customPrompt = "你是一位严谨的助手。"
        val body = DeepSeekChatRequest.buildJson(
            listOf(ChatRequestMessage(ChatRole.USER, "你好")),
            AppSettings(defaultPrompt = customPrompt),
        )
        val system = body.getJSONArray("messages").getJSONObject(0)

        assertEquals("system", system.getString("role"))
        assertEquals(customPrompt, system.getString("content"))
        assertEquals(2, body.getJSONArray("messages").length())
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
        assertEquals(4, history.length())
        assertEquals("system", history.getJSONObject(0).getString("role"))
        assertEquals("assistant", history.getJSONObject(2).getString("role"))
        assertEquals("第一答", history.getJSONObject(2).getString("content"))
        assertEquals("推理内容", history.getJSONObject(2).getString("reasoning_content"))
        assertFalse(history.getJSONObject(1).has("reasoning_content"))
        assertFalse(history.getJSONObject(3).has("reasoning_content"))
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
        assertEquals(4, history.length())
        assertFalse(history.getJSONObject(2).has("reasoning_content"))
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

        val assistant = body.getJSONArray("messages").getJSONObject(2)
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
