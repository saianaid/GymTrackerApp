package com.gymtracker.app.feature.workout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gymtracker.app.domain.model.WorkoutSession
import com.gymtracker.app.domain.model.WorkoutSessionStructure
import com.gymtracker.app.domain.model.SetResultInput
import com.gymtracker.app.domain.model.CardioActivityType
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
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
    private val csvImporter: WorkoutHistoryCsvImporter,
) : ViewModel() {
    private val deleting = AtomicBoolean(false)
    val sessions: StateFlow<List<WorkoutSession>> = sessionRepository.observeSessions()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )
    private val _structures = MutableStateFlow<Map<UUID, WorkoutSessionStructure>>(emptyMap())
    val structures: StateFlow<Map<UUID, WorkoutSessionStructure>> = _structures

    init {
        viewModelScope.launch {
            sessions.collect { rows ->
                val loaded = rows.filter { it.status == com.gymtracker.app.domain.model.SessionStatus.COMPLETED }
                    .mapNotNull { session -> sessionRepository.observeSessionStructure(session.id).first()?.let { session.id to it } }
                    .toMap()
                _structures.value = loaded
            }
        }
    }

    fun saveForLater(session: WorkoutSession) {
        viewModelScope.launch { sessionRepository.saveSessionForLater(session.id) }
    }

    fun discard(session: WorkoutSession) {
        viewModelScope.launch { sessionRepository.discardSession(session.id) }
    }

    fun delete(ids: Set<UUID>) {
        if (!deleting.compareAndSet(false, true)) return
        viewModelScope.launch { try { sessionRepository.deleteCompletedSessions(ids) } finally { deleting.set(false) } }
    }
    fun clearHistory() {
        if (!deleting.compareAndSet(false, true)) return
        viewModelScope.launch { try { sessionRepository.clearCompletedHistory() } finally { deleting.set(false) } }
    }
    fun repeat(session: WorkoutSession, onStarted: (UUID) -> Unit) {
        viewModelScope.launch { onStarted(sessionRepository.repeatCompletedSession(session.id)) }
    }
    fun updateResult(exerciseId: UUID, round: Int, result: SetResultInput) {
        viewModelScope.launch { sessionRepository.updateCompletedResult(exerciseId, round, result) }
    }
    fun updateCardio(id: UUID, type: CardioActivityType, seconds: Int) {
        viewModelScope.launch { sessionRepository.updateCompletedCardioEntry(id, type, seconds) }
    }

    suspend fun csv(ids: Set<UUID>): String {
        val selected = if (ids.isEmpty()) sessions.value.filter { it.status == com.gymtracker.app.domain.model.SessionStatus.COMPLETED }
            else sessions.value.filter { it.id in ids && it.status == com.gymtracker.app.domain.model.SessionStatus.COMPLETED }
        val structures = selected.mapNotNull { session -> sessionRepository.observeSessionStructure(session.id).first() }
        return WorkoutHistoryCsv.render(structures)
    }
    fun exportCsv(ids: Set<UUID>, onReady: (String) -> Unit) {
        viewModelScope.launch { onReady(csv(ids)) }
    }
    fun importCsv(preview: WorkoutHistoryCsv.Preview, onDone: (String) -> Unit) {
        viewModelScope.launch {
            runCatching { csvImporter.import(preview) }
                .onSuccess { onDone("Imported ${it.imported} workout${if (it.imported == 1) "" else "s"}; skipped ${it.skipped} duplicate${if (it.skipped == 1) "" else "s"}.") }
                .onFailure { onDone("Could not import CSV: ${it.message ?: "unknown error"}") }
        }
    }
}

@HiltViewModel
class WorkoutSummaryViewModel @Inject constructor(
    savedStateHandle: androidx.lifecycle.SavedStateHandle,
    private val repository: WorkoutSessionRepository,
) : ViewModel() {
    private val deleting = AtomicBoolean(false)
    private val sessionId = java.util.UUID.fromString(checkNotNull(savedStateHandle["sessionId"]))
    val structure = repository.observeSessionStructure(sessionId).stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        null,
    )
    fun repeat(onStarted: (UUID) -> Unit) { viewModelScope.launch { onStarted(repository.repeatCompletedSession(sessionId)) } }
    fun delete(onDeleted: () -> Unit) {
        if (!deleting.compareAndSet(false, true)) return
        viewModelScope.launch { try { repository.deleteCompletedSession(sessionId); onDeleted() } finally { deleting.set(false) } }
    }
    fun updateResult(exerciseId: UUID, round: Int, result: SetResultInput) { viewModelScope.launch { repository.updateCompletedResult(exerciseId, round, result) } }
    fun updateCardio(id: UUID, type: CardioActivityType, seconds: Int) { viewModelScope.launch { repository.updateCompletedCardioEntry(id, type, seconds) } }
}
