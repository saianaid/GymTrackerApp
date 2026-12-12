package com.gymtracker.app.data.repository

import androidx.room.withTransaction
import com.gymtracker.app.data.local.AppDatabase
import com.gymtracker.app.data.local.entity.SessionBlockEntity
import com.gymtracker.app.data.local.entity.CardioEntryEntity
import com.gymtracker.app.data.local.entity.SessionExerciseComponentEntity
import com.gymtracker.app.data.local.entity.SessionExerciseEntity
import com.gymtracker.app.data.local.entity.SetResultComponentEntity
import com.gymtracker.app.data.local.entity.SetResultEntity
import com.gymtracker.app.data.local.entity.WorkoutSessionEntity
import com.gymtracker.app.domain.model.ExerciseTarget
import com.gymtracker.app.domain.model.CardioActivityType
import com.gymtracker.app.domain.model.SetResultInput
import com.gymtracker.app.domain.model.SessionStatus
import com.gymtracker.app.domain.model.WorkoutSession
import com.gymtracker.app.domain.model.WorkoutBlockType
import com.gymtracker.app.domain.model.WorkoutSessionBlock
import com.gymtracker.app.domain.model.WorkoutSessionExercise
import com.gymtracker.app.domain.model.WorkoutSessionStructure
import com.gymtracker.app.domain.model.ExerciseMetricProfile
import com.gymtracker.app.domain.repository.ResultsWouldBeDeletedException
import com.gymtracker.app.domain.repository.WorkoutSessionRepository
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.map

class RoomWorkoutSessionRepository @Inject constructor(
    private val database: AppDatabase,
) : WorkoutSessionRepository {
    override fun observeActiveSession(): Flow<WorkoutSession?> =
        database.workoutSessionDao().observeActive().map { it?.toDomain() }

    override fun observeActiveSessions(): Flow<List<WorkoutSession>> =
        database.workoutSessionDao().observeActiveSessions().map { sessions -> sessions.map { it.toDomain() } }

    override fun observeSessions(): Flow<List<WorkoutSession>> =
        database.workoutSessionDao().observeAllSessions().map { sessions -> sessions.map { it.toDomain() } }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    override fun observeSessionStructure(sessionId: UUID): Flow<WorkoutSessionStructure?> =
        combine(
            database.workoutSessionDao().observeById(sessionId.toString()),
            database.workoutSessionDao().observeResultsForSession(sessionId.toString()),
            database.workoutSessionDao().observeResultComponentsForSession(sessionId.toString()),
            database.workoutSessionDao().observeCardioEntries(sessionId.toString()),
        ) { entity, resultRows, componentRows, cardioRows ->
            Triple(entity, resultRows, componentRows to cardioRows)
        }.mapLatest { (entity, resultRows, relatedRows) ->
            val componentRows = relatedRows.first
            val cardioRows = relatedRows.second
            entity?.let { session ->
                database.withTransaction {
                    val dao = database.workoutSessionDao()
                    val componentsByResult = componentRows.groupBy { it.setResultId }
                    val resultsByExercise = resultRows.groupBy { it.sessionExerciseId }
                    val blocks = dao.getBlocks(session.id).map { block ->
                        WorkoutSessionBlock(
                            id = UUID.fromString(block.id),
                            type = WorkoutBlockType.valueOf(block.type),
                            sortOrder = block.sortOrder,
                            rounds = block.rounds,
                            exercises = dao.getExercises(block.id)
                                .filter { it.isActive }
                                .map { exercise ->
                                    WorkoutSessionExercise(
                                        id = UUID.fromString(exercise.id),
                                        exerciseId = UUID.fromString(exercise.exerciseId),
                                        name = exercise.exerciseNameSnapshot,
                                        categoryName = exercise.categoryNameSnapshot,
                                        tracksReps = exercise.tracksReps,
                                        tracksDuration = exercise.tracksDuration,
                                        tracksWeight = exercise.tracksWeight,
                                        sortOrder = exercise.sortOrder,
                                        firstRound = exercise.firstRound,
                                        target = ExerciseTarget(
                                            reps = exercise.targetReps,
                                            durationSeconds = exercise.targetDurationSeconds,
                                            weightKg = exercise.targetWeightKg,
                                        ),
                                        results = resultsByExercise[exercise.id].orEmpty().map { result ->
                                            result.toDomain(
                                                componentsByResult[result.id].orEmpty().associate {
                                                    it.componentPosition to requireNotNull(it.actualDurationSeconds)
                                                },
                                            )
                                        },
                                        metricProfile = ExerciseMetricProfile.fromStorage(exercise.metricProfile),
                                        roundTargets = RoundTargetCodec.decode(exercise.roundTargets),
                                    )
                                },
                        )
                    }
                    WorkoutSessionStructure(
                        session.toDomain(),
                        blocks,
                        cardioRows.map { row ->
                            com.gymtracker.app.domain.model.CardioEntry(
                                id = UUID.fromString(row.id),
                                sessionId = UUID.fromString(row.sessionId),
                                activityType = CardioActivityType.valueOf(row.activityType),
                                durationSeconds = row.durationSeconds,
                                sortOrder = row.sortOrder,
                                distanceMeters = row.distanceMeters,
                                averageHeartRateBpm = row.averageHeartRateBpm,
                                maximumHeartRateBpm = row.maximumHeartRateBpm,
                            )
                        },
                    )
                }
            }
        }

    override suspend fun startFromTemplate(templateId: UUID, startedAt: Instant): UUID =
        database.withTransaction {
            val templateDao = database.workoutTemplateDao()
            val template = requireNotNull(templateDao.get(templateId.toString())) {
                "Workout template $templateId was not found."
            }
            val templateBlocks = templateDao.getBlocks(template.id)
            val categories = database.categoryDao().getAll()
            val sessionId = UUID.randomUUID()
            val sessionBlocks = templateBlocks.map { block ->
                SessionBlockEntity(
                    id = UUID.randomUUID().toString(),
                    sessionId = sessionId.toString(),
                    type = block.type,
                    sortOrder = block.sortOrder,
                    rounds = block.rounds,
                )
            }
            val sessionBlockByTemplateBlock = templateBlocks.zip(sessionBlocks).associate { (templateBlock, sessionBlock) ->
                templateBlock.id to sessionBlock
            }
            val sessionExercises = mutableListOf<SessionExerciseEntity>()
            val sessionComponents = mutableListOf<SessionExerciseComponentEntity>()

            templateBlocks.forEach { templateBlock ->
                val sessionBlock = requireNotNull(sessionBlockByTemplateBlock[templateBlock.id])
                templateDao.getExercises(templateBlock.id).forEach { templateExercise ->
                    val exercise = requireNotNull(database.exerciseDao().getById(templateExercise.exerciseId)) {
                        "Template exercise ${templateExercise.exerciseId} is missing from the bundled library."
                    }
                    val sessionExerciseId = UUID.randomUUID().toString()
                    sessionExercises += exercise.toSessionSnapshot(
                        id = sessionExerciseId,
                        blockId = sessionBlock.id,
                        sortOrder = templateExercise.sortOrder,
                        firstRound = 1,
                        target = ExerciseTarget(
                            reps = templateExercise.targetReps,
                            durationSeconds = templateExercise.targetDurationSeconds,
                            weightKg = templateExercise.targetWeightKg,
                        ),
                        roundTargets = templateExercise.roundTargets,
                        categoryName = categoryPath(exercise.categoryId, categories),
                    )
                    sessionComponents += database.exerciseDao().getComponents(exercise.id).map { component ->
                        SessionExerciseComponentEntity(
                            sessionExerciseId = sessionExerciseId,
                            position = component.position,
                            nameSnapshot = component.name,
                        )
                    }
                }
            }

            val session = WorkoutSessionEntity(
                id = sessionId.toString(),
                templateId = template.id,
                templateCatalogVersion = template.catalogVersion,
                name = template.name,
                status = SessionStatus.IN_PROGRESS.name,
                startedAt = startedAt.toEpochMilli(),
                completedAt = null,
                notes = null,
                currentBlockId = null,
                currentRoundNumber = 1,
            )
            val firstBlockId = sessionBlocks.minByOrNull(SessionBlockEntity::sortOrder)?.id
            val sessionDao = database.workoutSessionDao()
            sessionDao.insertSession(session)
            sessionDao.insertBlocks(sessionBlocks)
            sessionDao.insertExercises(sessionExercises)
            sessionDao.insertComponents(sessionComponents)
            sessionDao.updateSession(session.copy(currentBlockId = firstBlockId))
            sessionId
        }

    override suspend fun startBlank(startedAt: Instant): UUID = database.withTransaction {
        val sessionId = UUID.randomUUID()
        val warmupBlock = SessionBlockEntity(
            id = UUID.randomUUID().toString(),
            sessionId = sessionId.toString(),
            type = "WARMUP",
            sortOrder = 0,
            rounds = 1,
        )
        val strengthBlock = SessionBlockEntity(
            id = UUID.randomUUID().toString(),
            sessionId = sessionId.toString(),
            type = "SUPERSET",
            sortOrder = 1,
            rounds = 3,
        )
        val session = WorkoutSessionEntity(
            id = sessionId.toString(),
            templateId = null,
            templateCatalogVersion = null,
            name = null,
            status = SessionStatus.IN_PROGRESS.name,
            startedAt = startedAt.toEpochMilli(),
            completedAt = null,
            notes = null,
            currentBlockId = null,
            currentRoundNumber = 1,
        )
        val dao = database.workoutSessionDao()
        dao.insertSession(session)
        dao.insertBlocks(listOf(warmupBlock, strengthBlock))
        dao.updateSession(session.copy(currentBlockId = warmupBlock.id))
        sessionId
    }

    override suspend fun savePosition(
        sessionId: UUID,
        blockId: UUID?,
        roundNumber: Int,
        exerciseId: UUID?,
    ) {
        require(roundNumber >= 1) { "Round number must be positive." }
        database.withTransaction {
            val dao = database.workoutSessionDao()
            val session = requireNotNull(dao.getById(sessionId.toString())) { "Workout session $sessionId was not found." }
            check(session.status == SessionStatus.IN_PROGRESS.name) { "Position can only be saved for an in-progress session." }
            if (blockId == null) {
                dao.updateSession(
                    session.copy(
                        currentBlockId = null,
                        currentRoundNumber = roundNumber,
                        currentExerciseId = null,
                    ),
                )
            } else {
                val block = requireNotNull(dao.getBlock(blockId.toString())) { "Workout block $blockId was not found." }
                require(block.sessionId == sessionId.toString()) { "Workout block does not belong to this session." }
                require(roundNumber <= block.rounds) { "Round number is outside the block's planned rounds." }
                if (exerciseId != null) {
                    val exercise = requireNotNull(dao.getExercise(exerciseId.toString())) {
                        "Workout exercise $exerciseId was not found."
                    }
                    require(exercise.blockId == block.id && exercise.isActive) {
                        "Current exercise must be active in the selected block."
                    }
                    require(roundNumber >= exercise.firstRound) {
                        "Current exercise is not available in the selected round."
                    }
                }
                dao.updateSession(
                    session.copy(
                        currentBlockId = block.id,
                        currentRoundNumber = roundNumber,
                        currentExerciseId = exerciseId?.toString(),
                    ),
                )
            }
        }
    }

    override suspend fun addExercise(
        sessionId: UUID,
        blockId: UUID,
        exerciseId: UUID,
        currentRoundNumber: Int,
    ): UUID = database.withTransaction {
        val dao = database.workoutSessionDao()
        val session = requireNotNull(dao.getById(sessionId.toString())) { "Workout session $sessionId was not found." }
        check(session.status == SessionStatus.IN_PROGRESS.name) { "Exercises can only be added to an in-progress session." }
        check(session.currentBlockId == blockId.toString()) { "Exercises can only be added to the active block." }
        check(session.currentRoundNumber == currentRoundNumber) { "The supplied round is not the active round." }

        val block = requireNotNull(dao.getBlock(blockId.toString())) { "Workout block $blockId was not found." }
        require(block.sessionId == sessionId.toString()) { "Workout block does not belong to this session." }
        require(block.type == "SUPERSET") { "Exercises can only be added to a superset." }
        require(currentRoundNumber in 1..block.rounds) { "Round number is outside the block's planned rounds." }

        val exercise = requireNotNull(database.exerciseDao().getById(exerciseId.toString())) {
            "Exercise $exerciseId was not found in the predefined library."
        }
        val categories = database.categoryDao().getAll()
        val sessionExerciseId = UUID.randomUUID()
        val nextOrder = (dao.getLastExerciseSortOrder(blockId.toString()) ?: -1) + 1
        dao.insertExercises(
            listOf(
                exercise.toSessionSnapshot(
                    id = sessionExerciseId.toString(),
                    blockId = blockId.toString(),
                    sortOrder = nextOrder,
                    firstRound = currentRoundNumber,
                    target = ExerciseTarget(),
                    roundTargets = null,
                    categoryName = categoryPath(exercise.categoryId, categories),
                ),
            ),
        )
        dao.insertComponents(
            database.exerciseDao().getComponents(exercise.id).map { component ->
                SessionExerciseComponentEntity(
                    sessionExerciseId = sessionExerciseId.toString(),
                    position = component.position,
                    nameSnapshot = component.name,
                )
            },
        )
        sessionExerciseId
    }

    override suspend fun removeExercise(sessionExerciseId: UUID) {
        database.withTransaction {
            val dao = database.workoutSessionDao()
            val exercise = requireNotNull(dao.getExercise(sessionExerciseId.toString())) {
                "Session exercise $sessionExerciseId was not found."
            }
            val block = requireNotNull(dao.getBlock(exercise.blockId))
            val session = requireNotNull(dao.getById(block.sessionId))
            check(session.status == SessionStatus.IN_PROGRESS.name) { "Exercises can only be removed during a workout." }
            if (exercise.isActive) {
                dao.updateExercise(exercise.copy(isActive = false))
                if (session.currentExerciseId == exercise.id) {
                    val replacement = dao.getExercises(block.id)
                        .asSequence()
                        .filter { it.isActive && it.id != exercise.id && it.firstRound <= session.currentRoundNumber }
                        .minByOrNull { it.sortOrder }
                    dao.updateSession(session.copy(currentExerciseId = replacement?.id))
                }
            }
        }
    }

    override suspend fun reorderExercises(blockId: UUID, orderedExerciseIds: List<UUID>) {
        database.withTransaction {
            val dao = database.workoutSessionDao()
            val block = requireNotNull(dao.getBlock(blockId.toString())) { "Workout block $blockId was not found." }
            require(block.type == "SUPERSET") { "Only superset exercises can be reordered." }
            val session = requireNotNull(dao.getById(block.sessionId))
            check(session.status == SessionStatus.IN_PROGRESS.name) { "Exercises can only be reordered during a workout." }

            val rows = dao.getExercises(block.id)
            val activeRows = rows.filter { it.isActive }
            val activeIds = activeRows.map { UUID.fromString(it.id) }.toSet()
            require(orderedExerciseIds.size == activeRows.size && orderedExerciseIds.toSet() == activeIds) {
                "The new order must contain each active exercise exactly once."
            }
            val activeById = activeRows.associateBy { UUID.fromString(it.id) }
            val inactiveRows = rows.filterNot { it.isActive }.sortedBy { it.sortOrder }
            val offset = (rows.maxOfOrNull { it.sortOrder } ?: -1) + rows.size + 1
            dao.updateExercises(rows.mapIndexed { index, row -> row.copy(sortOrder = offset + index) })

            val orderedRows = orderedExerciseIds.map { id -> requireNotNull(activeById[id]) } + inactiveRows
            dao.updateExercises(orderedRows.mapIndexed { index, row -> row.copy(sortOrder = index) })
        }
    }

    override suspend fun changeRoundCount(
        blockId: UUID,
        newRoundCount: Int,
        confirmDiscardResults: Boolean,
    ) {
        require(newRoundCount >= 1) { "A superset must have at least one round; use skip to bypass it." }
        database.withTransaction {
            val dao = database.workoutSessionDao()
            val block = requireNotNull(dao.getBlock(blockId.toString())) { "Workout block $blockId was not found." }
            require(block.type == "SUPERSET") { "Only superset round counts can be changed." }
            val session = requireNotNull(dao.getById(block.sessionId))
            check(session.status == SessionStatus.IN_PROGRESS.name) { "Rounds can only be changed during a workout." }

            val hasResultsToDiscard = newRoundCount < block.rounds &&
                dao.hasResultsBeyondRound(block.id, newRoundCount)
            if (hasResultsToDiscard && !confirmDiscardResults) {
                throw ResultsWouldBeDeletedException()
            }
            if (hasResultsToDiscard) {
                dao.deleteResultsBeyondRound(block.id, newRoundCount)
            }
            dao.updateBlockRounds(block.id, newRoundCount)
            if (session.currentBlockId == block.id) {
                val nextRound = session.currentRoundNumber.coerceAtMost(newRoundCount)
                val selected = session.currentExerciseId?.let { dao.getExercise(it) }
                    ?.takeIf { it.isActive && it.firstRound <= nextRound }
                    ?: dao.getExercises(block.id).firstOrNull {
                        it.isActive && it.firstRound <= nextRound
                    }
                if (nextRound != session.currentRoundNumber || selected?.id != session.currentExerciseId) {
                    dao.updateSession(
                        session.copy(
                            currentRoundNumber = nextRound,
                            currentExerciseId = selected?.id,
                        ),
                    )
                }
            }
        }
    }

    override suspend fun updateTarget(sessionExerciseId: UUID, target: ExerciseTarget) {
        require(target.reps == null || target.reps >= 0) { "Repetition target cannot be negative." }
        require(target.durationSeconds == null || target.durationSeconds >= 0) { "Duration target cannot be negative." }
        require(target.weightKg == null || target.weightKg >= 0.0) { "Weight target cannot be negative." }
        database.withTransaction {
            val dao = database.workoutSessionDao()
            val row = requireNotNull(dao.getExercise(sessionExerciseId.toString())) {
                "Session exercise $sessionExerciseId was not found."
            }
            val sessionId = requireNotNull(dao.getBlock(row.blockId)).sessionId
            val session = requireNotNull(dao.getById(sessionId))
            check(session.status == SessionStatus.IN_PROGRESS.name) { "Targets can only be changed during a workout." }
            require(target.reps == null || row.tracksReps) { "This exercise does not track repetitions." }
            require(target.durationSeconds == null || row.tracksDuration) { "This exercise does not track duration." }
            require(target.weightKg == null || row.tracksWeight) { "This exercise does not track external weight." }

            dao.updateExercise(
                row.copy(
                    targetReps = target.reps,
                    targetDurationSeconds = target.durationSeconds,
                    targetWeightKg = target.weightKg,
                ),
            )
            val components = dao.getExerciseComponents(row.id)
            if (components.isNotEmpty() && row.tracksDuration) {
                dao.updateComponents(components.map { it.copy(targetDurationSeconds = target.durationSeconds) })
            }
        }
    }

    override suspend fun recordResult(
        sessionExerciseId: UUID,
        roundNumber: Int,
        result: SetResultInput,
    ) {
        require(roundNumber >= 1) { "Round number must be positive." }
        require(result.actualReps == null || result.actualReps >= 0) { "Recorded repetitions cannot be negative." }
        require(result.actualDurationSeconds == null || result.actualDurationSeconds >= 0) {
            "Recorded duration cannot be negative."
        }
        require(result.actualWeightKg == null || result.actualWeightKg >= 0.0) {
            "Recorded weight cannot be negative."
        }
        require(result.componentDurationsSeconds.values.all { it >= 0 }) { "Recorded durations cannot be negative." }

        database.withTransaction {
            val dao = database.workoutSessionDao()
            val exercise = requireNotNull(dao.getExercise(sessionExerciseId.toString())) {
                "Session exercise $sessionExerciseId was not found."
            }
            check(exercise.isActive) { "Results cannot be recorded for a removed exercise." }
            val block = requireNotNull(dao.getBlock(exercise.blockId))
            val session = requireNotNull(dao.getById(block.sessionId))
            check(session.status == SessionStatus.IN_PROGRESS.name) { "Results can only be recorded during a workout." }
            require(roundNumber >= exercise.firstRound && roundNumber <= block.rounds) {
                "Round number is outside this exercise's active rounds."
            }
            require(result.actualReps == null || exercise.tracksReps) { "This exercise does not track repetitions." }
            require(
                (result.actualDurationSeconds == null && result.componentDurationsSeconds.isEmpty()) ||
                    exercise.tracksDuration,
            ) { "This exercise does not track duration." }
            require(result.actualWeightKg == null || exercise.tracksWeight) { "This exercise does not track external weight." }

            val components = dao.getExerciseComponents(exercise.id)
            require(result.componentDurationsSeconds.keys.all { position -> components.any { it.position == position } }) {
                "A duration was supplied for an unknown exercise component."
            }
            val existing = dao.getResult(exercise.id, roundNumber)
            val resultId = existing?.id ?: UUID.randomUUID().toString()
            val row = SetResultEntity(
                id = resultId,
                sessionExerciseId = exercise.id,
                roundNumber = roundNumber,
                actualReps = result.actualReps,
                actualDurationSeconds = result.actualDurationSeconds,
                actualWeightKg = result.actualWeightKg,
                isCompleted = result.isCompleted,
                completedAt = result.completedAt?.toEpochMilli()
                    ?: if (result.isCompleted) Instant.now().toEpochMilli() else null,
                isSkipped = result.isSkipped,
                actualExecutionVariant = result.actualExecutionVariant?.name,
            )
            if (existing == null) {
                dao.insertResult(row)
            } else {
                dao.updateResult(row)
                dao.deleteResultComponents(resultId)
            }
            dao.insertResultComponents(
                result.componentDurationsSeconds.map { (position, duration) ->
                    SetResultComponentEntity(
                        setResultId = resultId,
                        sessionExerciseId = exercise.id,
                        componentPosition = position,
                        actualDurationSeconds = duration,
                    )
                },
            )
        }
    }

    override suspend fun addCardioEntry(
        sessionId: UUID,
        activityType: CardioActivityType,
        durationSeconds: Int,
        distanceMeters: Double?,
        averageHeartRateBpm: Int?,
        maximumHeartRateBpm: Int?,
    ): UUID {
        require(durationSeconds > 0) { "Cardio duration must be greater than zero." }
        validateCardioMeasurements(distanceMeters, averageHeartRateBpm, maximumHeartRateBpm)
        return database.withTransaction {
            val dao = database.workoutSessionDao()
            val session = requireNotNull(dao.getById(sessionId.toString())) { "Workout session $sessionId was not found." }
            check(session.status == SessionStatus.IN_PROGRESS.name) { "Cardio can only be added during a workout." }
            val entryId = UUID.randomUUID()
            val sortOrder = (dao.getLastCardioSortOrder(sessionId.toString()) ?: -1) + 1
            dao.insertCardio(
                listOf(
                    CardioEntryEntity(
                        id = entryId.toString(),
                        sessionId = sessionId.toString(),
                        activityType = activityType.name,
                        durationSeconds = durationSeconds,
                        sortOrder = sortOrder,
                        distanceMeters = distanceMeters,
                        averageHeartRateBpm = averageHeartRateBpm,
                        maximumHeartRateBpm = maximumHeartRateBpm,
                    ),
                ),
            )
            entryId
        }
    }

    override suspend fun updateCardioEntry(
        entryId: UUID,
        activityType: CardioActivityType,
        durationSeconds: Int,
    ) {
        require(durationSeconds > 0) { "Cardio duration must be greater than zero." }
        database.withTransaction {
            val dao = database.workoutSessionDao()
            val entry = requireNotNull(dao.getCardioEntry(entryId.toString())) { "Cardio entry $entryId was not found." }
            val session = requireNotNull(dao.getById(entry.sessionId))
            check(session.status == SessionStatus.IN_PROGRESS.name) { "Cardio can only be edited during a workout." }
            dao.updateCardioEntry(entry.copy(activityType = activityType.name, durationSeconds = durationSeconds))
        }
    }

    override suspend fun updateCardioMeasurements(
        entryId: UUID,
        distanceMeters: Double?,
        averageHeartRateBpm: Int?,
        maximumHeartRateBpm: Int?,
    ) {
        validateCardioMeasurements(distanceMeters, averageHeartRateBpm, maximumHeartRateBpm)
        database.withTransaction {
            val dao = database.workoutSessionDao()
            val entry = requireNotNull(dao.getCardioEntry(entryId.toString())) { "Cardio entry $entryId was not found." }
            val session = requireNotNull(dao.getById(entry.sessionId))
            check(session.status == SessionStatus.IN_PROGRESS.name || session.status == SessionStatus.COMPLETED.name) {
                "Measurements can only be edited for active or completed cardio entries."
            }
            dao.updateCardioEntry(
                entry.copy(
                    distanceMeters = distanceMeters,
                    averageHeartRateBpm = averageHeartRateBpm,
                    maximumHeartRateBpm = maximumHeartRateBpm,
                ),
            )
        }
    }

    override suspend fun deleteCardioEntry(entryId: UUID) {
        database.withTransaction {
            val dao = database.workoutSessionDao()
            val entry = requireNotNull(dao.getCardioEntry(entryId.toString())) { "Cardio entry $entryId was not found." }
            val session = requireNotNull(dao.getById(entry.sessionId))
            check(session.status == SessionStatus.IN_PROGRESS.name) { "Cardio can only be deleted during a workout." }
            dao.deleteCardioEntry(entryId.toString())
        }
    }

    override suspend fun completeSession(sessionId: UUID, completedAt: Instant) {
        database.withTransaction {
            val dao = database.workoutSessionDao()
            val session = requireNotNull(dao.getById(sessionId.toString())) { "Workout session $sessionId was not found." }
            check(session.status == SessionStatus.IN_PROGRESS.name) { "Only an in-progress session can be completed." }
            dao.updateSession(
                session.copy(
                    status = SessionStatus.COMPLETED.name,
                    completedAt = completedAt.toEpochMilli(),
                ),
            )
        }
    }

    override suspend fun saveSessionForLater(sessionId: UUID) {
        database.withTransaction {
            val dao = database.workoutSessionDao()
            val session = requireNotNull(dao.getById(sessionId.toString())) { "Workout session $sessionId was not found." }
            check(session.status == SessionStatus.IN_PROGRESS.name ||
                session.status == SessionStatus.SAVED_INCOMPLETE.name) {
                "Only an unfinished session can be saved for later."
            }
            if (session.status != SessionStatus.SAVED_INCOMPLETE.name) {
                dao.updateSession(session.copy(status = SessionStatus.SAVED_INCOMPLETE.name))
            }
        }
    }

    override suspend fun resumeSession(sessionId: UUID) {
        database.withTransaction {
            val dao = database.workoutSessionDao()
            val session = requireNotNull(dao.getById(sessionId.toString())) { "Workout session $sessionId was not found." }
            check(session.status == SessionStatus.IN_PROGRESS.name ||
                session.status == SessionStatus.SAVED_INCOMPLETE.name) {
                "Only an unfinished session can be resumed."
            }
            if (session.status != SessionStatus.IN_PROGRESS.name) {
                dao.updateSession(session.copy(status = SessionStatus.IN_PROGRESS.name))
            }
        }
    }

    override suspend fun discardSession(sessionId: UUID) {
        database.withTransaction {
            val dao = database.workoutSessionDao()
            val session = requireNotNull(dao.getById(sessionId.toString())) { "Workout session $sessionId was not found." }
            check(session.status == SessionStatus.IN_PROGRESS.name ||
                session.status == SessionStatus.SAVED_INCOMPLETE.name) {
                "Only an unfinished session can be discarded."
            }
            // Delete explicitly in dependency order. Exercise/block rows are session-owned
            // snapshots and their restrictive FK prevents accidental template deletion.
            dao.deleteResultsForSession(sessionId.toString())
            dao.deleteExerciseComponentsForSession(sessionId.toString())
            dao.deleteExercisesForSession(sessionId.toString())
            dao.deleteCardioForSession(sessionId.toString())
            dao.deleteBlocksForSession(sessionId.toString())
            dao.deleteSession(sessionId.toString())
        }
    }

    override suspend fun deleteCompletedSession(sessionId: UUID) = deleteCompletedSessions(setOf(sessionId))

    override suspend fun clearCompletedHistory() {
        database.withTransaction {
            val dao = database.workoutSessionDao()
            dao.getCompletedSessions().forEach { deleteOwnedSessionRows(dao, it.id) }
        }
    }

    override suspend fun deleteCompletedSessions(sessionIds: Set<UUID>) {
        if (sessionIds.isEmpty()) return
        database.withTransaction {
            val dao = database.workoutSessionDao()
            sessionIds.forEach { id ->
                val session = requireNotNull(dao.getById(id.toString())) { "Workout session $id was not found." }
                check(session.status == SessionStatus.COMPLETED.name) { "Only completed workouts can be deleted from history." }
                deleteOwnedSessionRows(dao, session.id)
            }
        }
    }

    private suspend fun deleteOwnedSessionRows(dao: com.gymtracker.app.data.local.dao.WorkoutSessionDao, sessionId: String) {
        dao.deleteResultsForSession(sessionId)
        dao.deleteExerciseComponentsForSession(sessionId)
        dao.deleteExercisesForSession(sessionId)
        dao.deleteCardioForSession(sessionId)
        dao.deleteBlocksForSession(sessionId)
        dao.deleteSession(sessionId)
    }

    override suspend fun repeatCompletedSession(sessionId: UUID, startedAt: Instant): UUID = database.withTransaction {
        val dao = database.workoutSessionDao()
        val source = requireNotNull(dao.getById(sessionId.toString()))
        check(source.status == SessionStatus.COMPLETED.name) { "Only completed workouts can be repeated." }
        val newId = UUID.randomUUID().toString()
        val oldBlocks = dao.getBlocks(source.id)
        val newBlocks = oldBlocks.map { it.copy(id = UUID.randomUUID().toString(), sessionId = newId) }
        val blockIds = oldBlocks.zip(newBlocks).associate { it.first.id to it.second.id }
        val oldExercises = oldBlocks.flatMap { dao.getExercises(it.id) }
        val exercises = oldExercises.map { old ->
            old.copy(id = UUID.randomUUID().toString(), blockId = requireNotNull(blockIds[old.blockId]))
        }
        val exerciseIds = oldExercises.zip(exercises).associate { it.first.id to it.second.id }
        val components = oldExercises.flatMap { exercise ->
            dao.getExerciseComponents(exercise.id).map { component ->
                component.copy(sessionExerciseId = requireNotNull(exerciseIds[exercise.id]))
            }
        }
        val newSession = source.copy(
            id = newId, status = SessionStatus.IN_PROGRESS.name, startedAt = startedAt.toEpochMilli(),
            completedAt = null, notes = null, currentBlockId = null,
            currentRoundNumber = 1, currentExerciseId = null,
        )
        dao.insertSession(newSession)
        dao.insertBlocks(newBlocks)
        dao.insertExercises(exercises)
        if (components.isNotEmpty()) dao.insertComponents(components)
        newBlocks.minByOrNull { it.sortOrder }?.id?.let { dao.updateSession(newSession.copy(currentBlockId = it)) }
        newId.let(UUID::fromString)
    }

    override suspend fun updateCompletedResult(sessionExerciseId: UUID, roundNumber: Int, result: SetResultInput) {
        validateResult(result)
        database.withTransaction {
            val dao = database.workoutSessionDao()
            val exercise = requireNotNull(dao.getExercise(sessionExerciseId.toString()))
            val block = requireNotNull(dao.getBlock(exercise.blockId))
            val session = requireNotNull(dao.getById(block.sessionId))
            check(session.status == SessionStatus.COMPLETED.name) { "Only completed workouts can be edited here." }
            require(roundNumber in exercise.firstRound..block.rounds)
            require(result.actualReps == null || exercise.tracksReps) { "This exercise does not track repetitions." }
            require(result.actualDurationSeconds == null || exercise.tracksDuration) { "This exercise does not track duration." }
            require(result.actualWeightKg == null || exercise.tracksWeight) { "This exercise does not track external weight." }
            require(result.componentDurationsSeconds.isEmpty() || exercise.tracksDuration) { "This exercise does not track duration." }
            val components = dao.getExerciseComponents(exercise.id)
            require(result.componentDurationsSeconds.keys.all { p -> components.any { it.position == p } })
            val existing = dao.getResult(exercise.id, roundNumber)
            val resultId = existing?.id ?: UUID.randomUUID().toString()
            val row = com.gymtracker.app.data.local.entity.SetResultEntity(
                id = resultId, sessionExerciseId = exercise.id, roundNumber = roundNumber,
                actualReps = result.actualReps, actualDurationSeconds = result.actualDurationSeconds,
                actualWeightKg = result.actualWeightKg, isCompleted = result.isCompleted,
                completedAt = result.completedAt?.toEpochMilli() ?: existing?.completedAt,
                isSkipped = result.isSkipped,
                actualExecutionVariant = result.actualExecutionVariant?.name,
            )
            if (existing == null) dao.insertResult(row) else dao.updateResult(row)
            dao.deleteResultComponents(resultId)
            result.componentDurationsSeconds.forEach { (position, duration) ->
                dao.insertResultComponent(com.gymtracker.app.data.local.entity.SetResultComponentEntity(resultId, exercise.id, position, duration))
            }
        }
    }

    override suspend fun updateCompletedCardioEntry(entryId: UUID, activityType: CardioActivityType, durationSeconds: Int) {
        require(durationSeconds > 0)
        database.withTransaction {
            val dao = database.workoutSessionDao()
            val entry = requireNotNull(dao.getCardioEntry(entryId.toString()))
            val session = requireNotNull(dao.getById(entry.sessionId))
            check(session.status == SessionStatus.COMPLETED.name) { "Only completed workouts can be edited here." }
            dao.updateCardioEntry(entry.copy(activityType = activityType.name, durationSeconds = durationSeconds))
        }
    }

    private fun validateResult(result: SetResultInput) {
        require(result.actualReps == null || result.actualReps >= 0)
        require(result.actualDurationSeconds == null || result.actualDurationSeconds >= 0)
        require(result.actualWeightKg == null || result.actualWeightKg >= 0)
        require(result.componentDurationsSeconds.values.all { it >= 0 })
    }

    private fun validateCardioMeasurements(distanceMeters: Double?, averageHeartRateBpm: Int?, maximumHeartRateBpm: Int?) {
        require(distanceMeters == null || distanceMeters.isFinite() && distanceMeters > 0.0) { "Cardio distance must be a positive finite number of meters." }
        require(averageHeartRateBpm == null || averageHeartRateBpm > 0) { "Average heart rate must be positive." }
        require(maximumHeartRateBpm == null || maximumHeartRateBpm > 0) { "Maximum heart rate must be positive." }
        require(averageHeartRateBpm == null || maximumHeartRateBpm == null || averageHeartRateBpm <= maximumHeartRateBpm) {
            "Average heart rate cannot exceed maximum heart rate."
        }
    }

    override suspend fun abandonSession(sessionId: UUID) {
        database.withTransaction {
            val dao = database.workoutSessionDao()
            val session = requireNotNull(dao.getById(sessionId.toString())) { "Workout session $sessionId was not found." }
            check(session.status == SessionStatus.IN_PROGRESS.name) { "Only an in-progress session can be abandoned." }
            dao.updateSession(session.copy(status = SessionStatus.ABANDONED.name))
        }
    }
}

private fun com.gymtracker.app.data.local.entity.ExerciseEntity.toSessionSnapshot(
    id: String,
    blockId: String,
    sortOrder: Int,
    firstRound: Int,
    target: ExerciseTarget,
    roundTargets: String?,
    categoryName: String,
) = SessionExerciseEntity(
    id = id,
    blockId = blockId,
    exerciseId = this.id,
    exerciseNameSnapshot = name,
    categoryNameSnapshot = categoryName,
    tracksReps = tracksReps,
    tracksDuration = tracksDuration,
    tracksWeight = tracksWeight,
    sortOrder = sortOrder,
    firstRound = firstRound,
    isActive = true,
    targetReps = target.reps,
    targetDurationSeconds = target.durationSeconds,
    targetWeightKg = target.weightKg,
    metricProfile = metricProfile,
    roundTargets = roundTargets,
)

private fun categoryPath(
    categoryId: String,
    categories: List<com.gymtracker.app.data.local.entity.CategoryEntity>,
): String {
    val categoriesById = categories.associateBy { it.id }
    val path = mutableListOf<String>()
    var category = categoriesById[categoryId]
    while (category != null) {
        path += category.name
        category = category.parentId?.let(categoriesById::get)
    }
    check(path.isNotEmpty()) { "Exercise category $categoryId was not found." }
    return path.asReversed().joinToString(" > ")
}

private fun WorkoutSessionEntity.toDomain() = WorkoutSession(
    id = UUID.fromString(id),
    templateId = templateId?.let(UUID::fromString),
    templateCatalogVersion = templateCatalogVersion,
    name = name,
    status = SessionStatus.valueOf(status),
    startedAt = Instant.ofEpochMilli(startedAt),
    completedAt = completedAt?.let(Instant::ofEpochMilli),
    notes = notes,
    currentBlockId = currentBlockId?.let(UUID::fromString),
    currentRoundNumber = currentRoundNumber,
    currentExerciseId = currentExerciseId?.let(UUID::fromString),
)
