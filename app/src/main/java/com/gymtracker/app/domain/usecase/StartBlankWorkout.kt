package com.gymtracker.app.domain.usecase

import com.gymtracker.app.domain.repository.WorkoutSessionRepository
import java.time.Instant
import java.util.UUID
import javax.inject.Inject

class StartBlankWorkout @Inject constructor(
    private val sessionRepository: WorkoutSessionRepository,
) {
    suspend operator fun invoke(startedAt: Instant = Instant.now()): UUID =
        sessionRepository.startBlank(startedAt)
}
