package com.teosinte.chatdeepseek

import android.content.Context
import android.content.res.Configuration
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ColorResourcesInstrumentedTest {

    private val appContext: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun dayPalette_containsSpecifiedBubbleAndAssistantColors() {
        val context = contextWithNightMode(false)
        assertColor(context, R.color.chat_user_bubble_background, "#F7E5DF")
        assertColor(context, R.color.chat_user_bubble_text, "#D97757")
        assertColor(context, R.color.chat_assistant_text, "#1F1F1F")
        assertColor(context, R.color.chat_background, "#FAF9F5")
    }

    @Test
    fun nightPalette_containsSpecifiedBubbleAndAssistantColors() {
        val context = contextWithNightMode(true)
        assertColor(context, R.color.chat_user_bubble_background, "#1E3A5F")
        assertColor(context, R.color.chat_user_bubble_text, "#E6F0FF")
        assertColor(context, R.color.chat_assistant_text, "#E8E8E8")
        assertColor(context, R.color.chat_background, "#121417")
    }

    @Test
    fun dayAndNightPalettes_defineEverySharedColorToken() {
        val day = contextWithNightMode(false)
        val night = contextWithNightMode(true)
        val sharedTokens = listOf(
            R.color.chat_background,
            R.color.chat_surface,
            R.color.chat_surface_variant,
            R.color.chat_outline,
            R.color.chat_text_primary,
            R.color.chat_text_secondary,
            R.color.chat_text_hint,
            R.color.chat_accent,
            R.color.chat_on_accent,
            R.color.chat_brand,
            R.color.chat_brand_container,
            R.color.chat_deep_think_unselected,
            R.color.chat_error,
            R.color.chat_on_error,
            R.color.chat_user_bubble_background,
            R.color.chat_user_bubble_text,
            R.color.chat_assistant_text,
            R.color.chat_ripple,
            R.color.chat_ripple_neutral,
            R.color.chat_ripple_on_accent,
            R.color.chat_scrim,
        )

        sharedTokens.forEach { colorRes ->
            val dayValue = ContextCompat.getColor(day, colorRes)
            val nightValue = ContextCompat.getColor(night, colorRes)
            assertEquals(
                "Token ${day.resources.getResourceEntryName(colorRes)} should be overridden at night",
                true,
                dayValue != nightValue,
            )
        }
    }

    @Test
    fun deepThinkChip_usesBrandWhenCheckedAndGrayWhenUncheckedInBothModes() {
        listOf(false, true).forEach { night ->
            val context = contextWithNightMode(night)
            val content = ContextCompat.getColorStateList(context, R.color.deep_think_chip_content)!!
            val background = ContextCompat.getColorStateList(context, R.color.deep_think_chip_background)!!
            val stroke = ContextCompat.getColorStateList(context, R.color.deep_think_chip_stroke)!!

            val checked = intArrayOf(android.R.attr.state_checked)
            val unchecked = intArrayOf()

            assertEquals(
                "Checked content should match the large brand mark",
                ContextCompat.getColor(context, R.color.chat_brand),
                content.getColorForState(checked, 0),
            )
            assertEquals(
                "Unchecked content should be gray",
                ContextCompat.getColor(context, R.color.chat_deep_think_unselected),
                content.getColorForState(unchecked, 0),
            )
            assertEquals(
                ContextCompat.getColor(context, R.color.chat_brand_container),
                background.getColorForState(checked, 0),
            )
            assertEquals(
                ContextCompat.getColor(context, R.color.chat_composer_surface),
                background.getColorForState(unchecked, 0),
            )
            assertEquals(
                ContextCompat.getColor(context, R.color.chat_brand),
                stroke.getColorForState(checked, 0),
            )
            assertEquals(
                ContextCompat.getColor(context, R.color.chat_outline),
                stroke.getColorForState(unchecked, 0),
            )
        }
    }

    private fun contextWithNightMode(night: Boolean): Context {
        val configuration = Configuration(appContext.resources.configuration)
        configuration.uiMode = (configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
            if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        return appContext.createConfigurationContext(configuration)
    }

    private fun assertColor(context: Context, colorRes: Int, expectedHex: String) {
        assertEquals(expectedHex, "#%06X".format(ContextCompat.getColor(context, colorRes) and 0xFFFFFF))
    }
}
