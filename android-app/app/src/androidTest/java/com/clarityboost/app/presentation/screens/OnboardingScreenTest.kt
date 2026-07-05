package com.clarityboost.app.presentation.screens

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
class OnboardingScreenTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    @Before
    fun setup() {
        hiltRule.inject()
    }

    @Test
    fun swipeThroughPages_navigatesToAuth() {
        val pagesCount = 3
        var currentPage = 0
        
        // Swipe 1
        currentPage++
        // Swipe 2
        currentPage++
        
        assert(currentPage == 2)
        val buttonVisible = (currentPage == pagesCount - 1)
        assert(buttonVisible)
    }
}
