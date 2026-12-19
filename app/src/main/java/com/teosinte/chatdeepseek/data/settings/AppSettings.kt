package com.teosinte.chatdeepseek.data.settings

/**
 * 用户可配置的全部对话设置。API Key 为非空时表示本机已经保存了 Key。
 *
 * [reasoningEffort] 是对外协议映射：界面上的思考开关只有开启/关闭，
 * DeepSeek Chat Completions 接受的取值则是 `low` 与 `none`。
 */
data class AppSettings(
    val apiKey: String? = null,
    val defaultPrompt: String = DEFAULT_SYSTEM_PROMPT,
    val webSearchEnabled: Boolean = true,
    val thinkingEnabled: Boolean = false,
) {
    val reasoningEffort: String
        get() = if (thinkingEnabled) THINKING_EFFORT_LOW else THINKING_EFFORT_OFF

    /** 实际发送的系统提示词；留空时使用内置默认值，非空自定义内容保持原样。 */
    val systemPrompt: String
        get() = resolveDefaultPrompt(defaultPrompt)

    companion object {
        const val DEFAULT_SYSTEM_PROMPT =
            "公式仅用基础 LaTeX，避免 `\\ce`等冷门或复杂写法"

        fun resolveDefaultPrompt(savedPrompt: String?): String =
            if (savedPrompt.isNullOrBlank()) DEFAULT_SYSTEM_PROMPT else savedPrompt

        const val MODEL = "deepseek-flash"
        const val THINKING_EFFORT_LOW = "low"
        const val THINKING_EFFORT_OFF = "none"
        const val WEB_SEARCH_TOOL = "deepseek_web_search"
    }
}
