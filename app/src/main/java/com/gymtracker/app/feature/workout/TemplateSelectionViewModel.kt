package com.gymtracker.app.feature.workout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gymtracker.app.domain.model.WorkoutSession
import com.gymtracker.app.domain.model.WorkoutTemplate
import com.gymtracker.app.domain.repository.WorkoutSessionRepository
import com.gymtracker.app.domain.repository.WorkoutTemplateRepository
import com.gymtracker.app.domain.usecase.StartBlankWorkout
import com.gymtracker.app.domain.usecase.StartWorkoutFromTemplate
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class TemplateSelectionUiState(
    val templates: List<WorkoutTemplate> = emptyList(),
    val activeSessions: List<WorkoutSession> = emptyList(),
    val isStarting: Boolean = false,
    val startedSessionId: UUID? = null,
    val errorMessage: String? = null,
)

private data class StartOperationState(
    val isStarting: Boolean = false,
    val startedSessionId: UUID? = null,
    val errorMessage: String? = null,
)

@HiltViewModel
class TemplateSelectionViewModel @Inject constructor(
    templateRepository: WorkoutTemplateRepository,
    sessionRepository: WorkoutSessionRepository,
    private val startWorkoutFromTemplate: StartWorkoutFromTemplate,
    private val startBlankWorkout: StartBlankWorkout,
) : ViewModel() {
    private val operationState = MutableStateFlow(StartOperationState())

    val uiState: StateFlow<TemplateSelectionUiState> = combine(
        templateRepository.observeTemplates(),
        sessionRepository.observeActiveSessions(),
        operationState,
    ) { templates, activeSessions, operation ->
        TemplateSelectionUiState(
            templates = templates,
            activeSessions = activeSessions,
            isStarting = operation.isStarting,
            startedSessionId = operation.startedSessionId,
            errorMessage = operation.errorMessage,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TemplateSelectionUiState(),
    )

    fun startTemplate(templateId: UUID) {
        startWorkout { startWorkoutFromTemplate(templateId) }
    }

    fun startBlank() {
        startWorkout { startBlankWorkout() }
    }

    fun consumeStartedSession() {
        operationState.value = operationState.value.copy(startedSessionId = null)
    }

    private fun startWorkout(createSession: suspend () -> UUID) {
        if (operationState.value.isStarting || operationState.value.startedSessionId != null) return
        operationState.value = StartOperationState(isStarting = true)
        viewModelScope.launch {
            try {
                operationState.value = StartOperationState(startedSessionId = createSession())
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (exception: Exception) {
                operationState.value = StartOperationState(
                    errorMessage = exception.message ?: "Could not start the workout.",
                )
            }
        }
    }
}
