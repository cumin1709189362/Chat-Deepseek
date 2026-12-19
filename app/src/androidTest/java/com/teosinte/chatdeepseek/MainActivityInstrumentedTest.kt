package com.teosinte.chatdeepseek

import android.view.View
import android.widget.EditText
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.closeSoftKeyboard
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.assertion.ViewAssertions.doesNotExist
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isChecked
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.isEnabled
import androidx.test.espresso.matcher.ViewMatchers.isNotChecked
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.android.material.chip.Chip
import com.google.android.material.R as MaterialR
import org.hamcrest.Matchers.not
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivityInstrumentedTest {

    @get:Rule
    val activityRule = ActivityScenarioRule(MainActivity::class.java)

    @Test
    fun stageAShell_showsRequiredEntryPointsAndOnlyTheDeepThinkChip() {
        onView(withId(R.id.historyButton)).check(matches(isDisplayed()))
        onView(withId(R.id.newChatButton)).check(matches(isDisplayed()))
        onView(withId(R.id.settingsButton)).check(matches(isDisplayed()))
        onView(withId(R.id.addButton)).check(matches(isDisplayed()))
        onView(withId(R.id.messageInput)).check(matches(isDisplayed()))
        onView(withId(R.id.sendButton)).check(matches(isDisplayed()))
        onView(withId(R.id.deepThinkChip)).check(matches(isDisplayed()))
            .check(matches(isNotChecked()))

        onView(withText("智能搜索")).check(doesNotExist())
        onView(withText("搜索")).check(doesNotExist())
    }

    @Test
    fun deepThinkChip_togglesBetweenUnselectedAndSelectedStates() {
        onView(withId(R.id.deepThinkChip)).check(matches(isNotChecked()))

        onView(withId(R.id.deepThinkChip)).perform(click())
        onView(withId(R.id.deepThinkChip)).check(matches(isChecked()))

        onView(withId(R.id.deepThinkChip)).perform(click())
        onView(withId(R.id.deepThinkChip)).check(matches(isNotChecked()))
    }

    @Test
    fun deepThinkChip_disablesMaterialElevationOverlaySoUncheckedFillMatchesComposer() {
        activityRule.scenario.onActivity { activity ->
            val chip = activity.findViewById<Chip>(R.id.deepThinkChip)
            val overlayAttrs = chip.context.obtainStyledAttributes(
                intArrayOf(MaterialR.attr.elevationOverlayEnabled),
            )
            val overlayEnabled = try {
                overlayAttrs.getBoolean(0, true)
            } finally {
                overlayAttrs.recycle()
            }
            assertEquals("Chip must not receive primary elevation tint", false, overlayEnabled)

            val background = ContextCompat.getColorStateList(chip.context, R.color.deep_think_chip_background)!!
            assertEquals(
                "Unchecked chip must use the same color as the composer card",
                ContextCompat.getColor(activity, R.color.chat_composer_surface),
                background.getColorForState(intArrayOf(), 0),
            )
        }
    }

    @Test
    fun deepThinkChip_isInsetAndSmallerWhileKeepingA48dpTouchTarget() {
        activityRule.scenario.onActivity { activity ->
            val card = activity.findViewById<View>(R.id.composerCard)
            val chip = activity.findViewById<Chip>(R.id.deepThinkChip)
            val addButton = activity.findViewById<View>(R.id.addButton)
            val resources = activity.resources
            val expectedChipRadius = resources.getDimension(R.dimen.chat_deep_think_corner_radius)
            val visualHeight = resources.getDimension(R.dimen.chat_deep_think_height)
            val startInset = resources.getDimension(R.dimen.chat_deep_think_start_inset)
            val minimumTouchTarget = resources.getDimension(R.dimen.chat_action_button_size)

            assertEquals("Chip should be a compact pill", expectedChipRadius, chip.chipCornerRadius, 0.5f)
            assertEquals("Chip visual height should be smaller than before", visualHeight, chip.chipMinHeight, 0.5f)
            assertEquals("Touch target must stay 48dp", minimumTouchTarget, chip.height.toFloat(), 1f)

            val cardLocation = IntArray(2)
            val chipLocation = IntArray(2)
            val addButtonLocation = IntArray(2)
            card.getLocationInWindow(cardLocation)
            chip.getLocationInWindow(chipLocation)
            addButton.getLocationInWindow(addButtonLocation)

            assertEquals("Chip should be inset from the card's left edge", startInset, (chipLocation[0] - cardLocation[0]).toFloat(), 1f)
            val touchInsetY = (chip.height - visualHeight) / 2f
            val chipVisualCenterY = chipLocation[1] + touchInsetY + visualHeight / 2f
            val addButtonCenterY = addButtonLocation[1] + addButton.height / 2f
            assertEquals("Inset chip should align vertically with the add/send row", addButtonCenterY, chipVisualCenterY, 1f)
        }
    }

    @Test
    fun sendButton_followsNonBlankInputState() {
        onView(withId(R.id.sendButton)).check(matches(not(isEnabled())))

        onView(withId(R.id.messageInput))
            .perform(replaceText("你好"), closeSoftKeyboard())
        onView(withId(R.id.sendButton)).check(matches(isEnabled()))

        onView(withId(R.id.messageInput)).perform(replaceText("   "))
        onView(withId(R.id.sendButton)).check(matches(not(isEnabled())))
    }

    @Test
    fun baseTextViews_useBundledMiSansRegular() {
        activityRule.scenario.onActivity { activity ->
            val expected = ResourcesCompat.getFont(activity, R.font.misans_regular)
            assertNotNull("MiSans Regular must be loadable", expected)

            val greeting = activity.findViewById<TextView>(R.id.welcomeGreeting)
            val messageInput = activity.findViewById<EditText>(R.id.messageInput)
            assertEquals("Welcome greeting should use MiSans Regular", expected, greeting.typeface)
            assertEquals("Message input should use MiSans Regular", expected, messageInput.typeface)
        }
    }
}
