package com.gymtracker.app.feature.workout

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gymtracker.app.domain.model.Exercise
import com.gymtracker.app.domain.model.ExerciseTarget
import com.gymtracker.app.domain.model.PreviousPerformance
import com.gymtracker.app.domain.model.SetResultInput
import com.gymtracker.app.domain.model.WorkoutSessionStructure
import com.gymtracker.app.domain.repository.ExerciseRepository
import com.gymtracker.app.domain.repository.ResultsWouldBeDeletedException
import com.gymtracker.app.domain.repository.WorkoutSessionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@HiltViewModel
class ActiveWorkoutViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val sessionRepository: WorkoutSessionRepository,
    exerciseRepository: ExerciseRepository,
) : ViewModel() {
    private val sessionId = UUID.fromString(checkNotNull(savedStateHandle["sessionId"]))
    private val operationMutex = Mutex()
    private val pendingRoundCountConfirmation = MutableStateFlow<UUID?>(null)
    private val errorMessage = MutableStateFlow<String?>(null)

    init {
        perform { sessionRepository.resumeSession(sessionId) }
    }

    val session: StateFlow<WorkoutSessionStructure?> = sessionRepository.observeSessionStructure(sessionId)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null,
        )

    val exercises: StateFlow<List<Exercise>> = exerciseRepository.observeExercises()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val previousPerformance: StateFlow<Map<UUID, PreviousPerformance?>> = session.flatMapLatest { structure ->
        val ids = structure?.blocks.orEmpty().flatMap { it.exercises }.map { it.id }.distinct()
        if (structure == null || ids.isEmpty()) {
            flowOf(emptyMap())
        } else {
            val exerciseIds = structure.blocks.flatMap { it.exercises }
                .associate { it.id to it.exerciseId }
            combine(ids.map { id -> exerciseRepository.observePreviousPerformance(exerciseIds.getValue(id), sessionId) }) {
                values -> ids.zip(values).toMap()
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val pendingRoundConfirmation: StateFlow<UUID?> = pendingRoundCountConfirmation
    val error: StateFlow<String?> = errorMessage

    fun savePosition(blockId: UUID?, round: Int, exerciseId: UUID?) {
        perform {
            sessionRepository.savePosition(sessionId, blockId, round, exerciseId)
        }
    }

    fun record(exerciseId: UUID, round: Int, result: SetResultInput) {
        perform { sessionRepository.recordResult(exerciseId, round, result) }
    }

    fun markComplete(
        exerciseId: UUID,
        round: Int,
        result: SetResultInput,
        nextBlockId: UUID?,
        nextRound: Int,
        nextExerciseId: UUID?,
        onSaved: () -> Unit,
    ) {
        viewModelScope.launch {
            operationMutex.withLock {
                try {
                    errorMessage.value = null
                    sessionRepository.recordResult(exerciseId, round, result.copy(isCompleted = true, isSkipped = false))
                    if (nextBlockId != null) {
                        sessionRepository.savePosition(sessionId, nextBlockId, nextRound, nextExerciseId)
                    }
                    onSaved()
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (exception: Exception) {
                    errorMessage.value = exception.message ?: "Could not complete this exercise."
                }
            }
        }
    }

    fun skipAndAdvance(
        exerciseId: UUID,
        round: Int,
        nextBlockId: UUID?,
        nextRound: Int,
        nextExerciseId: UUID?,
        onSaved: () -> Unit,
    ) {
        viewModelScope.launch {
            operationMutex.withLock {
                try {
                    errorMessage.value = null
                    val current = session.value?.blocks?.asSequence()
                        ?.flatMap { it.exercises.asSequence() }
                        ?.firstOrNull { it.id == exerciseId }
                        ?.results?.firstOrNull { it.roundNumber == round }
                    sessionRepository.recordResult(
                        exerciseId,
                        round,
                        SetResultInput(
                            actualReps = current?.actualReps,
                            actualDurationSeconds = current?.actualDurationSeconds,
                            actualWeightKg = current?.actualWeightKg,
                            componentDurationsSeconds = current?.componentDurationsSeconds.orEmpty(),
                            isSkipped = true,
                        ),
                    )
                    if (nextBlockId != null) {
                        sessionRepository.savePosition(sessionId, nextBlockId, nextRound, nextExerciseId)
                    }
                    onSaved()
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (exception: Exception) {
                    errorMessage.value = exception.message ?: "Could not skip this exercise."
                }
            }
        }
    }

    fun addCardio(type: com.gymtracker.app.domain.model.CardioActivityType, minutes: Int) {
        perform { sessionRepository.addCardioEntry(sessionId, type, minutes * 60) }
    }

    fun editCardio(id: UUID, type: com.gymtracker.app.domain.model.CardioActivityType, minutes: Int) {
        perform { sessionRepository.updateCardioEntry(id, type, minutes * 60) }
    }

    fun deleteCardio(id: UUID) {
        perform { sessionRepository.deleteCardioEntry(id) }
    }

    fun complete(onCompleted: () -> Unit) {
        viewModelScope.launch {
            operationMutex.withLock {
                try {
                    errorMessage.value = null
                    sessionRepository.completeSession(sessionId)
                    onCompleted()
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (exception: Exception) {
                    errorMessage.value = exception.message ?: "Could not complete this workout."
                }
            }
        }
    }

    fun skip(exerciseId: UUID, round: Int) {
        val current = session.value?.blocks?.asSequence()
            ?.flatMap { it.exercises.asSequence() }
            ?.firstOrNull { it.id == exerciseId }
            ?.results?.firstOrNull { it.roundNumber == round }
        record(
            exerciseId,
            round,
            SetResultInput(
                actualReps = current?.actualReps,
                actualDurationSeconds = current?.actualDurationSeconds,
                actualWeightKg = current?.actualWeightKg,
                componentDurationsSeconds = current?.componentDurationsSeconds.orEmpty(),
                isSkipped = true,
            ),
        )
    }

    fun changeRounds(blockId: UUID, count: Int) {
        perform {
            try {
                sessionRepository.changeRoundCount(blockId, count, confirmDiscardResults = false)
            } catch (_: ResultsWouldBeDeletedException) {
                pendingRoundCountConfirmation.value = blockId
            }
        }
    }

    fun confirmRoundChange(blockId: UUID, count: Int) {
        pendingRoundCountConfirmation.value = null
        perform { sessionRepository.changeRoundCount(blockId, count, confirmDiscardResults = true) }
    }

    fun cancelRoundChange() {
        pendingRoundCountConfirmation.value = null
    }

    fun addExercise(blockId: UUID, exerciseId: UUID, round: Int) {
        perform { sessionRepository.addExercise(sessionId, blockId, exerciseId, round) }
    }

    fun removeExercise(exerciseId: UUID) {
        perform { sessionRepository.removeExercise(exerciseId) }
    }

    fun reorderExercises(blockId: UUID, orderedIds: List<UUID>) {
        perform { sessionRepository.reorderExercises(blockId, orderedIds) }
    }

    fun updateTarget(exerciseId: UUID, target: ExerciseTarget) {
        perform { sessionRepository.updateTarget(exerciseId, target) }
    }

    fun clearError() {
        errorMessage.value = null
    }

    fun saveForLater(onSaved: () -> Unit) {
        viewModelScope.launch {
            operationMutex.withLock {
                try {
                    errorMessage.value = null
                    sessionRepository.saveSessionForLater(sessionId)
                    onSaved()
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (exception: Exception) {
                    errorMessage.value = exception.message ?: "Could not save this workout for later."
                }
            }
        }
    }

    fun discard(onDiscarded: () -> Unit) {
        viewModelScope.launch {
            operationMutex.withLock {
                try {
                    sessionRepository.discardSession(sessionId)
                    onDiscarded()
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (exception: Exception) {
                    errorMessage.value = exception.message ?: "Could not discard this workout."
                }
            }
        }
    }

    private fun perform(operation: suspend () -> Unit) {
        viewModelScope.launch {
            operationMutex.withLock {
                try {
                    errorMessage.value = null
                    operation()
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (exception: Exception) {
                    errorMessage.value = exception.message ?: "Could not save this workout change."
                }
            }
        }
    }
}
