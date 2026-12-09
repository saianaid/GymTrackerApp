package com.gymtracker.app.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gymtracker.app.domain.model.WorkoutSession
import com.gymtracker.app.domain.repository.WorkoutSessionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class HomeUiState(
    val activeSessions: List<WorkoutSession> = emptyList(),
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    sessionRepository: WorkoutSessionRepository,
) : ViewModel() {
    val uiState: StateFlow<HomeUiState> = sessionRepository.observeActiveSessions()
        .map { sessions -> HomeUiState(activeSessions = sessions) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = HomeUiState(),
        )
}
