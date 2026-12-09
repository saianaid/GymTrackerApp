package com.gymtracker.app.domain.usecase

import com.gymtracker.app.domain.repository.WorkoutSessionRepository
import java.time.Instant
import java.util.UUID
import javax.inject.Inject

class StartWorkoutFromTemplate @Inject constructor(
    private val sessionRepository: WorkoutSessionRepository,
) {
    suspend operator fun invoke(templateId: UUID, startedAt: Instant = Instant.now()): UUID =
        sessionRepository.startFromTemplate(templateId, startedAt)
}
