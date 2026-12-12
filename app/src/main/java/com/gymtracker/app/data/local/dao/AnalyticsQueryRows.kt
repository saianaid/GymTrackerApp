package com.gymtracker.app.data.local.dao

data class ExerciseSetHistoryRow(
    val sessionId: String,
    val workoutName: String?,
    val completedAt: Long,
    val sessionExerciseId: String,
    val exerciseId: String,
    val exerciseName: String,
    val categoryName: String,
    val metricProfile: String,
    val roundNumber: Int,
    val actualReps: Int?,
    val actualWeightKg: Double?,
    val actualDurationSeconds: Int?,
    val componentPosition: Int?,
    val componentName: String?,
    val componentDurationSeconds: Int?,
    val executionVariant: String? = null,
)

data class ExerciseSessionAggregateRow(
    val sessionId: String,
    val workoutName: String?,
    val completedAt: Long,
    val exerciseId: String,
    val exerciseName: String,
    val metricProfile: String,
    val setCount: Int,
    val totalRepetitions: Int?,
    val maximumRepetitions: Int?,
    val maximumExternalWeightKg: Double?,
    val externalLoadVolumeKgReps: Double?,
    val addedWeightVolumeKgReps: Double?,
    val maximumHoldSeconds: Int?,
    val executionVariant: String? = null,
)

data class SessionTrainingAggregateRow(
    val sessionId: String,
    val completedAt: Long,
    val startedAt: Long,
    val completedSets: Int,
    val repetitions: Long?,
    val externalLoadVolumeKgReps: Double?,
    val addedWeightVolumeKgReps: Double?,
)

data class CardioAnalyticsRow(
    val sessionId: String,
    val completedAt: Long,
    val activityType: String,
    val durationSeconds: Int,
    val distanceMeters: Double?,
    val averageHeartRateBpm: Int?,
)
