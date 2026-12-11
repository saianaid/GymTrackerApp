package com.gymtracker.app.feature.workout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gymtracker.app.domain.model.WorkoutSession
import com.gymtracker.app.domain.repository.WorkoutSessionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class WorkoutHistoryViewModel @Inject constructor(
    private val sessionRepository: WorkoutSessionRepository,
) : ViewModel() {
    val sessions: StateFlow<List<WorkoutSession>> = sessionRepository.observeSessions()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    fun saveForLater(session: WorkoutSession) {
        viewModelScope.launch { sessionRepository.saveSessionForLater(session.id) }
    }

    fun discard(session: WorkoutSession) {
        viewModelScope.launch { sessionRepository.discardSession(session.id) }
    }
}

@HiltViewModel
class WorkoutSummaryViewModel @Inject constructor(
    savedStateHandle: androidx.lifecycle.SavedStateHandle,
    repository: WorkoutSessionRepository,
) : ViewModel() {
    private val sessionId = java.util.UUID.fromString(checkNotNull(savedStateHandle["sessionId"]))
    val structure = repository.observeSessionStructure(sessionId).stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        null,
    )
}
