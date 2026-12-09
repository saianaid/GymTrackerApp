package com.gymtracker.app.domain.usecase

import com.gymtracker.app.domain.repository.WorkoutSessionRepository
import java.util.UUID
import javax.inject.Inject

class ChangeRoundCount @Inject constructor(
    private val sessionRepository: WorkoutSessionRepository,
) {
    suspend operator fun invoke(
        blockId: UUID,
        newRoundCount: Int,
        confirmDiscardResults: Boolean = false,
    ) = sessionRepository.changeRoundCount(blockId, newRoundCount, confirmDiscardResults)
}
