package com.teosinte.chatdeepseek.data.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSettingsTest {

    @Test
    fun defaults_matchStageBRequirements() {
        val settings = AppSettings()

        assertTrue("网络搜索默认开启", settings.webSearchEnabled)
        assertFalse("思考模式默认关闭", settings.thinkingEnabled)
        assertEquals(AppSettings.DEFAULT_SYSTEM_PROMPT, settings.defaultPrompt)
        assertEquals(null, settings.apiKey)
    }

    @Test
    fun defaultPrompt_usesShortLatexConstraint() {
        val prompt = AppSettings().systemPrompt

        assertEquals("公式仅用基础 LaTeX，避免 `\\ce`等冷门或复杂写法", prompt)
    }

    @Test
    fun promptResolution_usesBuiltInPromptOnlyWhenSavedPromptIsBlank() {
        assertEquals(AppSettings.DEFAULT_SYSTEM_PROMPT, AppSettings.resolveDefaultPrompt(null))
        assertEquals(AppSettings.DEFAULT_SYSTEM_PROMPT, AppSettings.resolveDefaultPrompt("  \n "))
        assertEquals(AppSettings.DEFAULT_SYSTEM_PROMPT, AppSettings.resolveDefaultPrompt(AppSettings.DEFAULT_SYSTEM_PROMPT))

        val custom = "只输出简洁的中文答案。"
        assertEquals(custom, AppSettings.resolveDefaultPrompt(custom))
        assertEquals(custom, AppSettings(defaultPrompt = custom).systemPrompt)
    }

    @Test
    fun thinkingSwitch_mapsToConfirmedApiEffortValues() {
        assertEquals("off（界面关闭）应映射为接口支持的 none", "none", AppSettings(thinkingEnabled = false).reasoningEffort)
        assertEquals("开启时应使用 low", "low", AppSettings(thinkingEnabled = true).reasoningEffort)
    }

    @Test
    fun confirmedModelAndSearchToolNames_areCentralized() {
        assertEquals("deepseek-flash", AppSettings.MODEL)
        assertEquals("deepseek_web_search", AppSettings.WEB_SEARCH_TOOL)
    }
}
