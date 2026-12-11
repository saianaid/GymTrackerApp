package com.gymtracker.app.domain.repository

import com.gymtracker.app.domain.model.ExerciseTarget
import com.gymtracker.app.domain.model.CardioActivityType
import com.gymtracker.app.domain.model.SetResultInput
import com.gymtracker.app.domain.model.WorkoutSession
import com.gymtracker.app.domain.model.WorkoutSessionStructure
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.flow.Flow

interface WorkoutSessionRepository {
    fun observeActiveSession(): Flow<WorkoutSession?>

    fun observeActiveSessions(): Flow<List<WorkoutSession>>

    fun observeSessions(): Flow<List<WorkoutSession>>

    fun observeSessionStructure(sessionId: UUID): Flow<WorkoutSessionStructure?>

    suspend fun startFromTemplate(templateId: UUID, startedAt: Instant = Instant.now()): UUID

    suspend fun startBlank(startedAt: Instant = Instant.now()): UUID

    suspend fun savePosition(
        sessionId: UUID,
        blockId: UUID?,
        roundNumber: Int,
        exerciseId: UUID? = null,
    )

    suspend fun addExercise(
        sessionId: UUID,
        blockId: UUID,
        exerciseId: UUID,
        currentRoundNumber: Int,
    ): UUID

    suspend fun removeExercise(sessionExerciseId: UUID)

    suspend fun reorderExercises(blockId: UUID, orderedExerciseIds: List<UUID>)

    suspend fun changeRoundCount(
        blockId: UUID,
        newRoundCount: Int,
        confirmDiscardResults: Boolean,
    )

    suspend fun updateTarget(sessionExerciseId: UUID, target: ExerciseTarget)

    suspend fun recordResult(
        sessionExerciseId: UUID,
        roundNumber: Int,
        result: SetResultInput,
    )

    suspend fun addCardioEntry(
        sessionId: UUID,
        activityType: CardioActivityType,
        durationSeconds: Int,
        distanceMeters: Double? = null,
        averageHeartRateBpm: Int? = null,
        maximumHeartRateBpm: Int? = null,
    ): UUID

    suspend fun updateCardioEntry(entryId: UUID, activityType: CardioActivityType, durationSeconds: Int)

    suspend fun updateCardioMeasurements(
        entryId: UUID,
        distanceMeters: Double?,
        averageHeartRateBpm: Int?,
        maximumHeartRateBpm: Int?,
    )

    suspend fun deleteCardioEntry(entryId: UUID)

    suspend fun completeSession(sessionId: UUID, completedAt: Instant = Instant.now())

    suspend fun saveSessionForLater(sessionId: UUID)

    suspend fun resumeSession(sessionId: UUID)

    suspend fun discardSession(sessionId: UUID)

    suspend fun deleteCompletedSession(sessionId: UUID)

    suspend fun clearCompletedHistory()

    suspend fun deleteCompletedSessions(sessionIds: Set<UUID>)

    suspend fun repeatCompletedSession(sessionId: UUID, startedAt: Instant = Instant.now()): UUID

    suspend fun updateCompletedResult(sessionExerciseId: UUID, roundNumber: Int, result: SetResultInput)

    suspend fun updateCompletedCardioEntry(entryId: UUID, activityType: CardioActivityType, durationSeconds: Int)

    suspend fun abandonSession(sessionId: UUID)
}

class ResultsWouldBeDeletedException : IllegalStateException(
    "Changing the round count would remove recorded results; confirmation is required.",
)
