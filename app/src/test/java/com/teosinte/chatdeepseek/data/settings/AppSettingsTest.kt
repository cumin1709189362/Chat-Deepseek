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
        assertEquals("", settings.defaultPrompt)
        assertEquals(null, settings.apiKey)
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
