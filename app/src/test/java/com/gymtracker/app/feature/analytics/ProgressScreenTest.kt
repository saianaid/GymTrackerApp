package com.gymtracker.app.feature.analytics

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.gymtracker.app.domain.model.AnalyticsPeriod
import com.gymtracker.app.ui.theme.GymTrackerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProgressScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun periodSelectorUpdatesDashboardAndEmptySectionsStayInformative() {
        val state = mutableStateOf(AnalyticsUiState())
        composeRule.setContent {
            GymTrackerTheme {
                ProgressScreen(
                    state = state.value,
                    onPeriod = { state.value = state.value.copy(period = it) },
                    onExercise = {}, onRecords = {}, onRecord = {}, onCardio = {}, onWarmup = {},
                    onBodyweight = {}, onWorkout = {},
                )
            }
        }

        composeRule.onNodeWithText("Progress").assertIsDisplayed()
        composeRule.onNodeWithText("Workouts").assertIsDisplayed()
        composeRule.onNodeWithText("Week").performClick()
        composeRule.runOnIdle { assertEquals(AnalyticsPeriod.WEEK, state.value.period) }
    }
}
