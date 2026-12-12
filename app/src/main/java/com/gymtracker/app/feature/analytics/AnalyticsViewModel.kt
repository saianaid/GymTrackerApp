package com.gymtracker.app.feature.analytics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gymtracker.app.domain.model.*
import com.gymtracker.app.domain.repository.*
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class AnalyticsUiState(
    val period: AnalyticsPeriod = AnalyticsPeriod.MONTH,
    val training: TrainingStatistics? = null,
    val consistency: TrainingConsistency? = null,
    val records: List<PersonalRecord> = emptyList(),
    val cardio: CardioStatistics? = null,
    val warmup: WarmupStatistics? = null,
    val recent: List<WorkoutSession> = emptyList(),
    val exercises: List<Exercise> = emptyList(),
    val categories: List<ExerciseCategory> = emptyList(),
    val histories: Map<UUID, ExercisePerformanceHistory> = emptyMap(),
    val bodyweight: List<BodyweightMeasurement> = emptyList(),
)

@HiltViewModel
class AnalyticsViewModel @Inject constructor(
    private val analytics: AnalyticsRepository,
    private val exercisesRepo: ExerciseRepository,
    private val sessionsRepo: WorkoutSessionRepository,
    private val bodyweightRepo: BodyweightRepository,
) : ViewModel() {
    private val period = MutableStateFlow(AnalyticsPeriod.MONTH)
    private val _state = MutableStateFlow(AnalyticsUiState())
    val state: StateFlow<AnalyticsUiState> = _state.asStateFlow()
    private val zone = ZoneId.systemDefault()

    init {
        viewModelScope.launch {
            combine(period, sessionsRepo.observeSessions()) { selected, sessions -> selected to sessions }
                .collectLatest { (selected, sessions) ->
                val today = LocalDate.now(zone)
                val range = selected.range(today)
                val training = analytics.trainingStatistics(range, zone)
                val consistency = analytics.trainingConsistency(today, zone, 3)
                val records = analytics.personalRecords().sortedByDescending { it.achievedAt }
                val cardio = analytics.cardioStatistics(range, zone)
                val warmup = analytics.warmupStatistics(range, zone)
                _state.update { it.copy(period=selected,training=training,consistency=consistency,records=records,cardio=cardio,warmup=warmup,
                    recent=sessions.filter { it.status == SessionStatus.COMPLETED }.sortedByDescending { it.completedAt }.take(5)) }
            }
        }
        viewModelScope.launch {
            combine(exercisesRepo.observeExercises(), exercisesRepo.observeCategories()) { exercises, categories -> exercises to categories }
                .collectLatest { (exercises, categories) ->
                    val histories = exercises.mapNotNull { exercise ->
                        analytics.exerciseHistory(exercise.id, AnalyticsDateRange.allTime(), zone)?.let { exercise.id to it }
                    }.filter { it.second.workouts.isNotEmpty() }.toMap()
                    _state.update { it.copy(exercises=exercises,categories=categories,histories=histories) }
                }
        }
        viewModelScope.launch {
            bodyweightRepo.observeMeasurements().collect { measurements ->
                _state.update { it.copy(bodyweight=measurements.sortedBy { it.measuredAt }) }
            }
        }
    }

    fun selectPeriod(value: AnalyticsPeriod) { period.value = value }
    suspend fun exerciseHistory(id: UUID, range: AnalyticsDateRange = AnalyticsDateRange.allTime()) = analytics.exerciseHistory(id, range, zone)
    suspend fun allRecords() = analytics.personalRecords().sortedByDescending { it.achievedAt }
    fun recordBodyweight(kg: Double, date: LocalDate) { viewModelScope.launch { bodyweightRepo.add(kg, date.atStartOfDay(zone).toInstant()) } }
    fun updateBodyweight(id: UUID, kg: Double, date: LocalDate) { viewModelScope.launch { bodyweightRepo.update(id, kg, date.atStartOfDay(zone).toInstant()) } }
    fun deleteBodyweight(id: UUID) { viewModelScope.launch { bodyweightRepo.delete(id) } }
}
