package com.teosinte.chatdeepseek

import android.widget.EditText
import android.widget.TextView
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
