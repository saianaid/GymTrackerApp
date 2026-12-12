package com.gymtracker.app.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gymtracker.app.domain.model.WorkoutSession
import com.gymtracker.app.domain.repository.WorkoutSessionRepository
import com.gymtracker.app.data.repository.SyntheticDatasetManager
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    val activeSessions: List<WorkoutSession> = emptyList(),
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val sessionRepository: WorkoutSessionRepository,
    private val syntheticDatasetManager: SyntheticDatasetManager,
) : ViewModel() {
    val uiState: StateFlow<HomeUiState> = sessionRepository.observeSessions()
        .map { sessions -> HomeUiState(activeSessions = sessions.filter {
            it.status == com.gymtracker.app.domain.model.SessionStatus.IN_PROGRESS ||
                it.status == com.gymtracker.app.domain.model.SessionStatus.SAVED_INCOMPLETE
        }) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = HomeUiState(),
        )

    fun saveForLater(session: WorkoutSession) {
        viewModelScope.launch { sessionRepository.saveSessionForLater(session.id) }
    }

    fun discard(session: WorkoutSession) {
        viewModelScope.launch { sessionRepository.discardSession(session.id) }
    }

    fun regenerateSyntheticData() { viewModelScope.launch { syntheticDatasetManager.regenerate() } }

    fun removeSyntheticData() { viewModelScope.launch { syntheticDatasetManager.removeAll() } }
}
