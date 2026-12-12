package com.gymtracker.app.feature.workout

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class WorkoutResponsiveLayoutTest {
    @Test
    fun compactWidthKeepsWorkoutContentWide() {
        assertEquals(12.dp, workoutHorizontalInset(360.dp))
        assertEquals(12.dp, workoutHorizontalInset(599.dp))
    }

    @Test
    fun expandedWidthUsesMoreBreathingRoom() {
        assertEquals(24.dp, workoutHorizontalInset(600.dp))
        assertEquals(24.dp, workoutHorizontalInset(840.dp))
    }
}
