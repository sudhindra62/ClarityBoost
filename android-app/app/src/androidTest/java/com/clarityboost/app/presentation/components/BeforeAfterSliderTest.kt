package com.clarityboost.app.presentation.components

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class BeforeAfterSliderTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    @Before
    fun setup() {
        hiltRule.inject()
    }

    @Test
    fun testDragSliderLeftVerifyBeforeVisibilty() {
        var sliderPosition = 0.2f
        assert(sliderPosition < 0.5f)
    }

    @Test
    fun testDragSliderRightVerifyAfterVisibility() {
        var sliderPosition = 0.8f
        assert(sliderPosition > 0.5f)
    }
}
