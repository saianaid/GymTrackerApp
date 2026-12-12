package com.gymtracker.app.domain.model

import java.time.Instant
import java.util.UUID

data class WorkoutSession(
    val id: UUID,
    val templateId: UUID?,
    val templateCatalogVersion: Int?,
    val name: String?,
    val status: SessionStatus,
    val startedAt: Instant,
    val completedAt: Instant?,
    val notes: String?,
    val currentBlockId: UUID?,
    val currentRoundNumber: Int,
    val currentExerciseId: UUID? = null,
)

data class WorkoutSessionStructure(
    val session: WorkoutSession,
    val blocks: List<WorkoutSessionBlock>,
    val cardioEntries: List<CardioEntry> = emptyList(),
)

data class WorkoutSessionBlock(
    val id: UUID,
    val type: WorkoutBlockType,
    val sortOrder: Int,
    val rounds: Int,
    val exercises: List<WorkoutSessionExercise>,
)

data class WorkoutSessionExercise(
    val id: UUID,
    val exerciseId: UUID = id,
    val name: String,
    val categoryName: String,
    val tracksReps: Boolean,
    val tracksDuration: Boolean,
    val tracksWeight: Boolean,
    val sortOrder: Int,
    val firstRound: Int,
    val target: ExerciseTarget,
    val results: List<SetResult> = emptyList(),
    val metricProfile: ExerciseMetricProfile = ExerciseMetricProfile.BODYWEIGHT_STRENGTH,
    val roundTargets: Map<Int, RoundTarget> = emptyMap(),
)

enum class SessionStatus {
    IN_PROGRESS,
    SAVED_INCOMPLETE,
    COMPLETED,
    ABANDONED,
}

data class SetResult(
    val id: UUID,
    val sessionExerciseId: UUID,
    val roundNumber: Int,
    val actualReps: Int?,
    val actualDurationSeconds: Int?,
    val actualWeightKg: Double?,
    val isCompleted: Boolean,
    val completedAt: Instant?,
    val componentDurationsSeconds: Map<Int, Int>,
    val isSkipped: Boolean = false,
    val actualExecutionVariant: ExecutionVariant? = null,
)

data class SetResultInput(
    val actualReps: Int? = null,
    val actualDurationSeconds: Int? = null,
    val actualWeightKg: Double? = null,
    val componentDurationsSeconds: Map<Int, Int> = emptyMap(),
    val isCompleted: Boolean = false,
    val completedAt: Instant? = null,
    val isSkipped: Boolean = false,
    val actualExecutionVariant: ExecutionVariant? = null,
)

data class PreviousPerformance(
    val sessionStartedAt: Instant,
    val results: List<SetResult>,
)

data class CardioEntry(
    val id: UUID,
    val sessionId: UUID,
    val activityType: CardioActivityType,
    val durationSeconds: Int,
    val sortOrder: Int,
    val distanceMeters: Double? = null,
    val averageHeartRateBpm: Int? = null,
    val maximumHeartRateBpm: Int? = null,
)

enum class CardioActivityType(val displayName: String) {
    ELLIPTICAL("Elliptical"),
    SPINNING("Spinning"),
}
