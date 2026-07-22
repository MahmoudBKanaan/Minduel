package com.minduel.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import org.junit.Rule
import org.junit.Test

class MinduelAppInstrumentedTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun activityDisplaysMinduelAppRoot() {
        composeRule.onNodeWithTag(MINDUEL_APP_ROOT_TAG).assertIsDisplayed()
    }
}
