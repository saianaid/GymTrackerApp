package com.gymtracker.app.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.gymtracker.app.data.catalogue.CatalogueIds
import com.gymtracker.app.data.catalogue.CatalogueData
import com.gymtracker.app.data.catalogue.CatalogueSeeder
import com.gymtracker.app.data.local.AppDatabase
import com.gymtracker.app.domain.model.ExerciseTarget
import com.gymtracker.app.domain.model.CardioActivityType
import com.gymtracker.app.domain.model.SetResultInput
import com.gymtracker.app.domain.model.SessionStatus
import com.gymtracker.app.domain.model.ExecutionVariant
import com.gymtracker.app.domain.model.WorkoutBlockType
import com.gymtracker.app.domain.repository.ResultsWouldBeDeletedException
import com.gymtracker.app.domain.usecase.StartBlankWorkout
import com.gymtracker.app.domain.usecase.StartWorkoutFromTemplate
import com.gymtracker.app.data.repository.RoomWorkoutTemplateRepository
import com.gymtracker.app.feature.workout.TemplateSelectionViewModel
import com.gymtracker.app.feature.workout.WorkoutHistoryCsv
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RoomWorkoutSessionRepositoryTest {
    private lateinit var database: AppDatabase
    private lateinit var repository: RoomWorkoutSessionRepository

    @Before
    fun setUp() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        CatalogueSeeder(database).seed()
        repository = RoomWorkoutSessionRepository(database)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun templateStartCreatesIndependentSessionSnapshotsAndAddsAnExerciseInCurrentRound() = runBlocking {
        database.openHelper.writableDatabase.execSQL(
            "UPDATE template_exercises SET targetReps = 10, targetWeightKg = 5.0 WHERE id = ?",
            arrayOf(CatalogueIds.TEMPLATE_PULL_UPS),
        )
        val sessionId = repository.startFromTemplate(
            CatalogueIds.WORKOUT_TEMPLATE_1.asUuid(),
            Instant.parse("2026-01-01T10:00:00Z"),
        )
        val dao = database.workoutSessionDao()
        val session = requireNotNull(dao.getById(sessionId.toString()))
        assertEquals(CatalogueIds.WORKOUT_TEMPLATE_1, session.templateId)
        assertEquals(CatalogueData.TEMPLATE_VERSION, session.templateCatalogVersion)

        val templateBlocks = database.workoutTemplateDao().getBlocks(CatalogueIds.WORKOUT_TEMPLATE_1)
        val sessionBlocks = dao.getBlocks(sessionId.toString())
        assertEquals(4, sessionBlocks.size)
        assertEquals("WARMUP", sessionBlocks.first().type)
        assertEquals(templateBlocks.first().rounds, sessionBlocks.first().rounds)
        assertEquals(sessionBlocks.first().id, session.currentBlockId)
        assertEquals(1, session.currentRoundNumber)

        val targetExercise = dao.getExercises(sessionBlocks[1].id).first()
        assertEquals("Pull-ups", targetExercise.exerciseNameSnapshot)
        assertEquals("Upper body > Pull > Vertical", targetExercise.categoryNameSnapshot)
        assertTrue(targetExercise.tracksReps)
        assertTrue(targetExercise.tracksWeight)
        assertEquals(10, targetExercise.targetReps)
        assertEquals(5.0, requireNotNull(targetExercise.targetWeightKg), 0.0)
        sessionBlocks.forEach { block ->
            dao.getExercises(block.id).forEach { exercise ->
                (1..block.rounds).forEach { round ->
                    assertNull(dao.getResult(exercise.id, round))
                }
            }
        }
        repository.updateTarget(
            targetExercise.id.asUuid(),
            ExerciseTarget(reps = 8, weightKg = 2.5),
        )
        val unchangedTemplateTarget = database.workoutTemplateDao()
            .getExercises(templateBlocks[1].id)
            .first()
        assertEquals(10, unchangedTemplateTarget.targetReps)
        assertEquals(5.0, requireNotNull(unchangedTemplateTarget.targetWeightKg), 0.0)

        repository.savePosition(
            sessionId,
            sessionBlocks[1].id.asUuid(),
            roundNumber = 2,
            exerciseId = targetExercise.id.asUuid(),
        )
        assertEquals(targetExercise.id, requireNotNull(dao.getById(sessionId.toString())).currentExerciseId)
        val addedExerciseId = repository.addExercise(
            sessionId = sessionId,
            blockId = sessionBlocks[1].id.asUuid(),
            exerciseId = CatalogueIds.LATERAL_RAISES.asUuid(),
            currentRoundNumber = 2,
        )
        val added = requireNotNull(dao.getExercise(addedExerciseId.toString()))
        assertEquals(2, added.firstRound)
        assertEquals("Lateral raises", added.exerciseNameSnapshot)
        assertEquals("Upper body > Shoulder isolation", added.categoryNameSnapshot)
        assertNull(dao.getResult(addedExerciseId.toString(), 1))
        repository.recordResult(
            addedExerciseId,
            roundNumber = 2,
            result = SetResultInput(actualReps = 12, actualWeightKg = 5.0, isCompleted = true),
        )
        assertEquals(12, dao.getResult(addedExerciseId.toString(), 2)?.actualReps)
        assertEquals(5.0, requireNotNull(dao.getResult(addedExerciseId.toString(), 2)).actualWeightKg!!, 0.0)
        assertEquals(2, database.workoutTemplateDao().getExercises(templateBlocks[1].id).size)
    }

    @Test
    fun roundTargetsAndVariantsAreSnapshottedWhileActualResultsRemainIndependent() = runBlocking {
        val sessionId = repository.startFromTemplate(CatalogueIds.WORKOUT_TEMPLATE_1.asUuid())
        val dao = database.workoutSessionDao()
        val blocks = dao.getBlocks(sessionId.toString())
        val firstBlockExercises = dao.getExercises(blocks[1].id)
        val pullUps = firstBlockExercises.first { it.exerciseId == CatalogueIds.PULL_UPS }
        val snapshot = RoundTargetCodec.decode(pullUps.roundTargets)
        assertEquals(5, snapshot[1]?.reps)
        assertEquals(ExecutionVariant.REGULAR, snapshot[1]?.executionVariant)
        assertEquals(7, snapshot[2]?.reps)
        assertEquals(ExecutionVariant.NEGATIVE, snapshot[2]?.executionVariant)

        database.openHelper.writableDatabase.execSQL(
            "UPDATE template_exercises SET roundTargets = NULL, targetReps = 99 WHERE id = ?",
            arrayOf(CatalogueIds.TEMPLATE_PULL_UPS),
        )
        assertEquals(snapshot, RoundTargetCodec.decode(dao.getExercise(pullUps.id)?.roundTargets))

        repository.recordResult(
            pullUps.id.asUuid(), 2,
            SetResultInput(actualReps = 3, isCompleted = true, actualExecutionVariant = ExecutionVariant.NEGATIVE),
        )
        val recorded = requireNotNull(dao.getResult(pullUps.id, 2))
        assertEquals(3, recorded.actualReps)
        assertEquals("NEGATIVE", recorded.actualExecutionVariant)
        assertNull(recorded.actualDurationSeconds)

        val thirdBlockExercises = dao.getExercises(blocks[3].id)
        val hipFlexors = thirdBlockExercises.first { it.exerciseId == CatalogueIds.HIP_FLEXOR_COMPRESSION }
        val mixedTargets = RoundTargetCodec.decode(hipFlexors.roundTargets)
        assertEquals(12, mixedTargets[1]?.durationSeconds)
        assertEquals(12, mixedTargets[2]?.reps)
        assertEquals(12, mixedTargets[3]?.durationSeconds)
    }

    @Test
    fun decreasingRoundsRequiresConfirmationAndOnlyDeletesOutOfRangeResults() = runBlocking {
        val sessionId = repository.startFromTemplate(CatalogueIds.WORKOUT_TEMPLATE_1.asUuid())
        val dao = database.workoutSessionDao()
        val strengthBlock = dao.getBlocks(sessionId.toString())[1]
        val pullUps = dao.getExercises(strengthBlock.id).first()
        repository.recordResult(
            pullUps.id.asUuid(),
            roundNumber = 1,
            result = SetResultInput(actualReps = 12, isCompleted = true),
        )
        repository.recordResult(
            pullUps.id.asUuid(),
            roundNumber = 3,
            result = SetResultInput(actualReps = 8, isCompleted = true),
        )

        assertThrows(ResultsWouldBeDeletedException::class.java) {
            runBlocking {
                repository.changeRoundCount(strengthBlock.id.asUuid(), 2, confirmDiscardResults = false)
            }
        }
        assertNotNull(dao.getResult(pullUps.id, 3))

        repository.changeRoundCount(strengthBlock.id.asUuid(), 2, confirmDiscardResults = true)
        assertEquals(2, requireNotNull(dao.getBlock(strengthBlock.id)).rounds)
        assertNotNull(dao.getResult(pullUps.id, 1))
        assertNull(dao.getResult(pullUps.id, 3))
    }

    @Test
    fun roundCountCanIncreaseAndDecreaseWithoutRecordedResults() = runBlocking {
        val sessionId = repository.startFromTemplate(CatalogueIds.WORKOUT_TEMPLATE_1.asUuid())
        val block = database.workoutSessionDao().getBlocks(sessionId.toString())[1]

        repository.changeRoundCount(block.id.asUuid(), 4, confirmDiscardResults = false)
        repository.changeRoundCount(block.id.asUuid(), 2, confirmDiscardResults = false)

        assertEquals(2, requireNotNull(database.workoutSessionDao().getBlock(block.id)).rounds)
    }

    @Test
    fun decreasingRoundsPreservesResultsForRemovedExercises() = runBlocking {
        val sessionId = repository.startFromTemplate(CatalogueIds.WORKOUT_TEMPLATE_1.asUuid())
        val dao = database.workoutSessionDao()
        val block = dao.getBlocks(sessionId.toString())[1]
        val pullUps = dao.getExercises(block.id).first()
        repository.recordResult(
            pullUps.id.asUuid(),
            3,
            SetResultInput(actualReps = 7, isCompleted = true),
        )
        repository.removeExercise(pullUps.id.asUuid())

        repository.changeRoundCount(block.id.asUuid(), 2, confirmDiscardResults = false)

        assertNotNull(dao.getResult(pullUps.id, 3))
    }

    @Test
    fun recordingAgainEditsTheSameRoundResult() = runBlocking {
        val sessionId = repository.startFromTemplate(CatalogueIds.WORKOUT_TEMPLATE_1.asUuid())
        val dao = database.workoutSessionDao()
        val exercise = dao.getExercises(dao.getBlocks(sessionId.toString())[1].id).first()

        repository.recordResult(
            exercise.id.asUuid(),
            1,
            SetResultInput(actualReps = 8, actualWeightKg = 2.0),
        )
        repository.recordResult(
            exercise.id.asUuid(),
            1,
            SetResultInput(actualReps = 10, actualWeightKg = 4.5, isCompleted = true),
        )

        val results = dao.getResult(exercise.id, 1)
        assertEquals(10, results?.actualReps)
        assertEquals(4.5, results?.actualWeightKg!!, 0.0)
        assertTrue(results.isCompleted)
    }

    @Test
    fun compositePlankResultStoresDurationForEachHold() = runBlocking {
        val sessionId = repository.startFromTemplate(CatalogueIds.WORKOUT_TEMPLATE_1.asUuid())
        val warmupBlock = database.workoutSessionDao().getBlocks(sessionId.toString()).first()
        val plankExercise = database.workoutSessionDao().getExercises(warmupBlock.id).first()

        repository.recordResult(
            sessionExerciseId = plankExercise.id.asUuid(),
            roundNumber = 1,
            result = SetResultInput(
                componentDurationsSeconds = (0..5).associateWith { 25 + it * 5 },
                isCompleted = true,
            ),
        )

        val result = requireNotNull(database.workoutSessionDao().getResult(plankExercise.id, 1))
        assertEquals(6, database.workoutSessionDao().getExerciseComponents(plankExercise.id).size)
        val resultComponents = database.workoutSessionDao().getResultComponents(result.id)
        assertEquals(6, resultComponents.size)
        assertEquals(listOf(25, 30, 35, 40, 45, 50), resultComponents.map { it.actualDurationSeconds })
        assertEquals(1, result.roundNumber)
    }

    @Test
    fun resultValuesAndSkippedStateAppearInTheActiveSession() = runBlocking {
        val sessionId = repository.startFromTemplate(CatalogueIds.WORKOUT_TEMPLATE_1.asUuid())
        val dao = database.workoutSessionDao()
        val warmupBlock = dao.getBlocks(sessionId.toString()).first()
        val exercise = dao.getExercises(warmupBlock.id).first()
        repository.recordResult(
            exercise.id.asUuid(),
            roundNumber = 1,
            result = SetResultInput(componentDurationsSeconds = mapOf(0 to 8), isCompleted = true),
        )

        val recorded = repository.observeSessionStructure(sessionId).first()
            ?.blocks?.first()?.exercises?.first()?.results?.single()
        assertEquals(8, recorded?.componentDurationsSeconds?.get(0))
        assertTrue(recorded?.isCompleted == true)

        repository.recordResult(
            exercise.id.asUuid(),
            roundNumber = 1,
            result = SetResultInput(componentDurationsSeconds = mapOf(0 to 8), isSkipped = true),
        )
        val skipped = repository.observeSessionStructure(sessionId).first()
            ?.blocks?.first()?.exercises?.first()?.results?.single()
        assertTrue(skipped?.isSkipped == true)
    }

    @Test
    fun removingExerciseKeepsItsRecordedResultsAndReorderingOnlyChangesTheSession() = runBlocking {
        val sessionId = repository.startFromTemplate(CatalogueIds.WORKOUT_TEMPLATE_1.asUuid())
        val dao = database.workoutSessionDao()
        val templateBlock = database.workoutTemplateDao().getBlocks(CatalogueIds.WORKOUT_TEMPLATE_1)[1]
        val sessionBlock = dao.getBlocks(sessionId.toString())[1]
        val originalTemplateOrder = database.workoutTemplateDao().getExercises(templateBlock.id)
            .map { it.exerciseId }
        val exercises = dao.getExercises(sessionBlock.id)
        val pullUps = exercises.first()
        repository.recordResult(
            pullUps.id.asUuid(),
            roundNumber = 1,
            result = SetResultInput(actualReps = 12, isCompleted = true),
        )

        repository.reorderExercises(
            sessionBlock.id.asUuid(),
            exercises.map { it.id.asUuid() }.reversed(),
        )
        repository.removeExercise(pullUps.id.asUuid())

        assertEquals(
            exercises.map { it.id }.reversed(),
            dao.getExercises(sessionBlock.id).map { it.id },
        )
        assertFalse(requireNotNull(dao.getExercise(pullUps.id)).isActive)
        assertNotNull(dao.getResult(pullUps.id, 1))
        assertEquals(
            originalTemplateOrder,
            database.workoutTemplateDao().getExercises(templateBlock.id).map { it.exerciseId },
        )
    }

    @Test
    fun sessionCanStoreMultipleCardioEntriesWithoutDurationLimits() = runBlocking {
        val sessionId = repository.startBlank()
        repository.addCardioEntry(sessionId, CardioActivityType.ELLIPTICAL, 8 * 60)
        repository.addCardioEntry(sessionId, CardioActivityType.SPINNING, 90 * 60)

        val entries = database.workoutSessionDao().getCardioEntries(sessionId.toString())

        assertEquals(listOf("ELLIPTICAL", "SPINNING"), entries.map { it.activityType })
        assertEquals(listOf(480, 5400), entries.map { it.durationSeconds })
    }

    @Test
    fun previousPerformanceComesFromTheMostRecentCompletedSession() = runBlocking {
        val firstSession = repository.startFromTemplate(
            CatalogueIds.WORKOUT_TEMPLATE_1.asUuid(),
            Instant.parse("2026-01-01T10:00:00Z"),
        )
        val dao = database.workoutSessionDao()
        val firstStrengthBlock = dao.getBlocks(firstSession.toString())[1]
        val firstPullUps = dao.getExercises(firstStrengthBlock.id).first()
        listOf(12, 10, 8).forEachIndexed { index, reps ->
            repository.recordResult(
                firstPullUps.id.asUuid(),
                roundNumber = index + 1,
                result = SetResultInput(actualReps = reps, isCompleted = true),
            )
        }
        repository.completeSession(firstSession, Instant.parse("2026-01-01T10:30:00Z"))

        val currentSession = repository.startFromTemplate(
            CatalogueIds.WORKOUT_TEMPLATE_1.asUuid(),
            Instant.parse("2026-01-02T10:00:00Z"),
        )
        val previous = RoomExerciseRepository(database)
            .observePreviousPerformance(CatalogueIds.PULL_UPS.asUuid(), currentSession)
            .first()

        assertEquals(Instant.parse("2026-01-01T10:00:00Z"), previous?.sessionStartedAt)
        assertEquals(listOf(12, 10, 8), previous?.results?.map { it.actualReps })
        assertEquals(listOf(1, 2, 3), previous?.results?.map { it.roundNumber })
    }

    @Test
    fun newestCompletedSessionWithoutCompletedResultsDoesNotFallBackToOlderPerformance() = runBlocking {
        val olderSession = repository.startFromTemplate(
            CatalogueIds.WORKOUT_TEMPLATE_1.asUuid(),
            Instant.parse("2026-01-01T10:00:00Z"),
        )
        val dao = database.workoutSessionDao()
        val olderBlock = dao.getBlocks(olderSession.toString())[1]
        val olderPullUps = dao.getExercises(olderBlock.id).first()
        repository.recordResult(
            olderPullUps.id.asUuid(),
            roundNumber = 1,
            result = SetResultInput(actualReps = 12, isCompleted = true),
        )
        repository.completeSession(olderSession, Instant.parse("2026-01-01T10:30:00Z"))

        val newerSession = repository.startFromTemplate(
            CatalogueIds.WORKOUT_TEMPLATE_1.asUuid(),
            Instant.parse("2026-01-02T10:00:00Z"),
        )
        repository.completeSession(newerSession, Instant.parse("2026-01-02T10:30:00Z"))
        val currentSession = repository.startFromTemplate(
            CatalogueIds.WORKOUT_TEMPLATE_1.asUuid(),
            Instant.parse("2026-01-03T10:00:00Z"),
        )

        val previous = RoomExerciseRepository(database)
            .observePreviousPerformance(CatalogueIds.PULL_UPS.asUuid(), currentSession)
            .first()

        assertTrue(previous?.results.isNullOrEmpty())
    }

    @Test
    fun updatingBundledTemplateDoesNotChangeExistingSessionSnapshots() = runBlocking {
        val sessionId = repository.startFromTemplate(CatalogueIds.WORKOUT_TEMPLATE_1.asUuid())
        val sessionDao = database.workoutSessionDao()
        val pullUps = sessionDao.getExercises(sessionDao.getBlocks(sessionId.toString())[1].id).first()
        val template = requireNotNull(database.workoutTemplateDao().get(CatalogueIds.WORKOUT_TEMPLATE_1))
        database.workoutTemplateDao().update(template.copy(catalogVersion = 0, name = "Old template"))

        CatalogueSeeder(database).seed()

        val storedSession = requireNotNull(sessionDao.getById(sessionId.toString()))
        assertEquals("Workout template 1", storedSession.name)
        assertEquals("Pull-ups", requireNotNull(sessionDao.getExercise(pullUps.id)).exerciseNameSnapshot)
        assertEquals(CatalogueData.TEMPLATE_VERSION, requireNotNull(database.workoutTemplateDao().get(CatalogueIds.WORKOUT_TEMPLATE_1)).catalogVersion)
    }

    @Test
    fun blankSessionCanBeRecoveredAsInProgress() = runBlocking {
        val sessionId = repository.startBlank(Instant.parse("2026-01-01T10:00:00Z"))

        val active = repository.observeActiveSession().first()
        val blocks = database.workoutSessionDao().getBlocks(sessionId.toString())

        assertEquals(sessionId, active?.id)
        assertNull(active?.templateId)
        assertEquals(1, active?.currentRoundNumber)
        assertEquals(listOf("WARMUP", "SUPERSET"), blocks.map { it.type })
        assertEquals(listOf(1, 3), blocks.map { it.rounds })
        assertTrue(blocks.all { database.workoutSessionDao().getExercises(it.id).isEmpty() })
        assertEquals(blocks.first().id, active?.currentBlockId.toString())
    }

    @Test
    fun unfinishedSessionPositionResultsAndChangesSurviveDatabaseReopen() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "workout-recovery-${UUID.randomUUID()}.db"
        context.deleteDatabase(databaseName)
        val firstOpen = Room.databaseBuilder(context, AppDatabase::class.java, databaseName)
            .allowMainThreadQueries()
            .build()
        try {
            CatalogueSeeder(firstOpen).seed()
            val firstRepository = RoomWorkoutSessionRepository(firstOpen)
            val sessionId = firstRepository.startFromTemplate(CatalogueIds.WORKOUT_TEMPLATE_1.asUuid())
            firstRepository.addCardioEntry(sessionId, CardioActivityType.ELLIPTICAL, 720)
            val expectedBlocks = firstOpen.workoutSessionDao().getBlocks(sessionId.toString())
            val strengthBlock = expectedBlocks[1]
            val pullUps = firstOpen.workoutSessionDao().getExercises(strengthBlock.id).first()
            firstRepository.savePosition(
                sessionId,
                strengthBlock.id.asUuid(),
                roundNumber = 2,
                exerciseId = pullUps.id.asUuid(),
            )
            firstRepository.recordResult(
                pullUps.id.asUuid(),
                2,
                SetResultInput(actualReps = 9, actualWeightKg = 5.0, isCompleted = true),
            )
            firstRepository.updateTarget(pullUps.id.asUuid(), ExerciseTarget(reps = 9, weightKg = 5.0))
            firstRepository.changeRoundCount(strengthBlock.id.asUuid(), 4, confirmDiscardResults = false)
            val savedExercise = firstOpen.workoutSessionDao().getExercises(strengthBlock.id).first()
            firstRepository.recordResult(
                savedExercise.id.asUuid(),
                2,
                SetResultInput(actualReps = 9, actualWeightKg = 5.0, isCompleted = true),
            )
            val addedExerciseId = firstRepository.addExercise(
                sessionId,
                strengthBlock.id.asUuid(),
                CatalogueIds.LATERAL_RAISES.asUuid(),
                currentRoundNumber = 2,
            )
            val activeExerciseIds = firstOpen.workoutSessionDao().getExercises(strengthBlock.id)
                .filter { it.isActive }.map { it.id.asUuid() }
            val expectedExerciseOrder = listOf(addedExerciseId, pullUps.id.asUuid()) +
                activeExerciseIds.filterNot { it == addedExerciseId || it == pullUps.id.asUuid() }
            firstRepository.reorderExercises(
                strengthBlock.id.asUuid(),
                expectedExerciseOrder,
            )
            firstRepository.saveSessionForLater(sessionId)
            firstOpen.close()

            val reopened = Room.databaseBuilder(context, AppDatabase::class.java, databaseName)
                .allowMainThreadQueries()
                .build()
            try {
                val reopenedRepository = RoomWorkoutSessionRepository(reopened)
                val recovered = reopenedRepository.observeActiveSession().first()
                assertEquals(sessionId, recovered?.id)
                assertEquals(com.gymtracker.app.domain.model.SessionStatus.SAVED_INCOMPLETE, recovered?.status)
                val recoveredStructure = reopenedRepository.observeSessionStructure(sessionId).first()
                assertEquals(720, recoveredStructure?.cardioEntries?.single()?.durationSeconds)
                val session = requireNotNull(reopened.workoutSessionDao().getById(sessionId.toString()))
                assertEquals(strengthBlock.id, session.currentBlockId)
                assertEquals(2, session.currentRoundNumber)
                assertEquals(pullUps.id, session.currentExerciseId)
                val recoveredBlocks = reopened.workoutSessionDao().getBlocks(sessionId.toString())
                assertEquals(expectedBlocks.first().id, recoveredBlocks.first().id)
                assertEquals(4, recoveredBlocks[1].rounds)
                val exercises = reopened.workoutSessionDao().getExercises(strengthBlock.id)
                assertEquals(expectedExerciseOrder.map(UUID::toString), exercises.filter { it.isActive }.map { it.id })
                val recoveredPullUps = requireNotNull(reopened.workoutSessionDao().getExercise(pullUps.id))
                assertEquals("Pull-ups", recoveredPullUps.exerciseNameSnapshot)
                assertEquals(9, recoveredPullUps.targetReps)
                assertEquals(9, reopened.workoutSessionDao().getResult(pullUps.id, 2)?.actualReps)
                assertTrue(reopened.workoutSessionDao().getResult(pullUps.id, 2)?.isCompleted == true)
                assertEquals(2, requireNotNull(reopened.workoutSessionDao().getExercise(addedExerciseId.toString())).firstRound)
                assertEquals(9, reopened.workoutSessionDao().getResult(pullUps.id, 2)?.actualReps)
                reopenedRepository.resumeSession(sessionId)
                assertEquals(
                    com.gymtracker.app.domain.model.SessionStatus.IN_PROGRESS,
                    reopenedRepository.observeActiveSession().first()?.status,
                )
            } finally {
                reopened.close()
            }
        } finally {
            if (firstOpen.isOpen) firstOpen.close()
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun discardingAnUnfinishedSessionDeletesOnlyItsOwnedRecords() = runBlocking {
        val unfinishedId = repository.startFromTemplate(CatalogueIds.WORKOUT_TEMPLATE_1.asUuid())
        val otherId = repository.startBlank()
        val completedId = repository.startFromTemplate(CatalogueIds.WORKOUT_TEMPLATE_1.asUuid())
        repository.completeSession(completedId)

        val dao = database.workoutSessionDao()
        val block = dao.getBlocks(unfinishedId.toString())[1]
        val exercise = dao.getExercises(block.id).first()
        repository.recordResult(
            exercise.id.asUuid(),
            1,
            SetResultInput(actualReps = 12, isCompleted = true),
        )
        repository.addCardioEntry(unfinishedId, CardioActivityType.SPINNING, 300)
        val templateBefore = database.workoutTemplateDao().get(CatalogueIds.WORKOUT_TEMPLATE_1)

        repository.discardSession(unfinishedId)

        assertNull(dao.getById(unfinishedId.toString()))
        assertNotNull(dao.getById(otherId.toString()))
        assertEquals(com.gymtracker.app.domain.model.SessionStatus.COMPLETED.name, dao.getById(completedId.toString())?.status)
        assertTrue(dao.getBlocks(unfinishedId.toString()).isEmpty())
        assertEquals(templateBefore, database.workoutTemplateDao().get(CatalogueIds.WORKOUT_TEMPLATE_1))
        assertEquals(2, repository.observeSessions().first().size)
    }

    @Test
    fun cardioCanBeEditedAndCompletionPreservesResultsAndMakesSessionReadOnly() = runBlocking {
        val sessionId = repository.startFromTemplate(CatalogueIds.WORKOUT_TEMPLATE_1.asUuid())
        val dao = database.workoutSessionDao()
        val strength = dao.getBlocks(sessionId.toString()).first { it.type == "SUPERSET" }
        val exercise = dao.getExercises(strength.id).first()
        repository.recordResult(exercise.id.asUuid(), 1, SetResultInput(actualReps = 8, isSkipped = true))
        val cardioId = repository.addCardioEntry(sessionId, CardioActivityType.ELLIPTICAL, 600)
        repository.updateCardioEntry(cardioId, CardioActivityType.SPINNING, 900)
        assertEquals("SPINNING", dao.getCardioEntry(cardioId.toString())?.activityType)
        assertEquals(900, dao.getCardioEntry(cardioId.toString())?.durationSeconds)
        val deletedCardioId = repository.addCardioEntry(sessionId, CardioActivityType.ELLIPTICAL, 300)
        repository.deleteCardioEntry(deletedCardioId)
        assertNull(dao.getCardioEntry(deletedCardioId.toString()))

        repository.completeSession(sessionId)
        val completed = repository.observeSessions().first().first { it.id == sessionId }
        assertEquals(com.gymtracker.app.domain.model.SessionStatus.COMPLETED, completed.status)
        val structure = repository.observeSessionStructure(sessionId).first()!!
        assertEquals(CardioActivityType.SPINNING, structure.cardioEntries.single().activityType)
        assertEquals(900, structure.cardioEntries.single().durationSeconds)
        assertTrue(structure.blocks.flatMap { it.exercises }.first { it.id == exercise.id.asUuid() }.results.single().isSkipped)
        try {
            repository.resumeSession(sessionId)
            throw AssertionError("Completed sessions must not resume")
        } catch (_: IllegalStateException) {
            // Expected: completed workouts are read only.
        }
        try {
            repository.deleteCardioEntry(cardioId)
            throw AssertionError("Completed cardio must not be editable")
        } catch (_: IllegalStateException) {
            // Expected: completed workouts are read only.
        }
    }

    @Test
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun repeatedStartTapCreatesOnlyOneSession() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val viewModel = TemplateSelectionViewModel(
                templateRepository = RoomWorkoutTemplateRepository(database),
                sessionRepository = repository,
                startWorkoutFromTemplate = StartWorkoutFromTemplate(repository),
                startBlankWorkout = StartBlankWorkout(repository),
            )

            viewModel.startBlank()
            viewModel.startBlank()
            advanceUntilIdle()

            assertEquals(1, database.workoutSessionDao().observeActiveSessions().first().size)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun completedHistoryCanBeEditedRepeatedAndDeletedWithoutTouchingOtherData() = runBlocking {
        val first = repository.startFromTemplate(CatalogueIds.WORKOUT_TEMPLATE_1.asUuid())
        val second = repository.startFromTemplate(CatalogueIds.WORKOUT_TEMPLATE_1.asUuid())
        val active = repository.startBlank()
        val dao = database.workoutSessionDao()
        val exercise = dao.getExercises(dao.getBlocks(first.toString())[1].id).first()
        repository.recordResult(exercise.id.asUuid(), 1, SetResultInput(actualReps = 8, actualWeightKg = 10.0, isCompleted = true))
        val cardioId = repository.addCardioEntry(first, CardioActivityType.SPINNING, 600)
        repository.completeSession(first)

        repository.updateCompletedResult(exercise.id.asUuid(), 1, SetResultInput(actualReps = 9, actualWeightKg = 12.5, isCompleted = true))
        repository.updateCompletedCardioEntry(cardioId, CardioActivityType.ELLIPTICAL, 720)
        val edited = repository.observeSessionStructure(first).first()!!
        assertEquals(9, edited.blocks[1].exercises.first().results.first().actualReps)
        assertEquals(12.5, edited.blocks[1].exercises.first().results.first().actualWeightKg)
        assertEquals(720, edited.cardioEntries.single().durationSeconds)

        val repeated = repository.repeatCompletedSession(first)
        val repeatedStructure = repository.observeSessionStructure(repeated).first()!!
        assertEquals(SessionStatus.IN_PROGRESS, repeatedStructure.session.status)
        assertEquals(edited.blocks.map { it.exercises.map { ex -> ex.exerciseId } }, repeatedStructure.blocks.map { it.exercises.map { ex -> ex.exerciseId } })
        assertTrue(repeatedStructure.blocks.flatMap { it.exercises }.all { it.results.isEmpty() })
        assertEquals(9, repository.observeSessionStructure(first).first()!!.blocks[1].exercises.first().results.first().actualReps)

        repository.deleteCompletedSession(first)
        assertNull(dao.getById(first.toString()))
        assertNotNull(dao.getById(second.toString()))
        assertNotNull(dao.getById(active.toString()))
        assertNotNull(dao.getById(repeated.toString()))
        assertTrue(dao.getBlocks(first.toString()).isEmpty())
        assertTrue(dao.getCardioEntries(first.toString()).isEmpty())
        assertNotNull(database.workoutTemplateDao().get(CatalogueIds.WORKOUT_TEMPLATE_1))
    }

    @Test
    fun clearHistoryOnlyDeletesCompletedSessionsAndCsvEscapesValues() = runBlocking {
        val completed = repository.startFromTemplate(CatalogueIds.WORKOUT_TEMPLATE_1.asUuid())
        val active = repository.startBlank()
        val dao = database.workoutSessionDao()
        dao.updateSession(requireNotNull(dao.getById(completed.toString())).copy(name = "Workout, \"A\""))
        repository.completeSession(completed)
        val csv = WorkoutHistoryCsv.render(listOf(repository.observeSessionStructure(completed).first()!!))
        assertTrue(csv.contains("\"Workout, \"\"A\"\"\""))
        assertTrue(csv.startsWith("session_id,workout_name"))

        repository.clearCompletedHistory()
        assertNull(dao.getById(completed.toString()))
        assertNotNull(dao.getById(active.toString()))
        assertNotNull(database.workoutTemplateDao().get(CatalogueIds.WORKOUT_TEMPLATE_1))
        assertTrue(database.exerciseDao().observeAll().first().isNotEmpty())
    }

    @Test
    fun completedSessionsAreOrderedByCompletionTimeNewestFirst() = runBlocking {
        val earlyStart = repository.startFromTemplate(CatalogueIds.WORKOUT_TEMPLATE_1.asUuid(), Instant.parse("2026-01-01T10:00:00Z"))
        val lateStart = repository.startBlank(Instant.parse("2026-01-02T10:00:00Z"))
        repository.completeSession(earlyStart, Instant.parse("2026-01-05T10:00:00Z"))
        repository.completeSession(lateStart, Instant.parse("2026-01-03T10:00:00Z"))

        val ordered = repository.observeSessions().first().filter { it.status == SessionStatus.COMPLETED }
        assertEquals(listOf(earlyStart, lateStart), ordered.map { it.id })
    }

    @Test
    fun earlyCompletionPreservesCompletedSkippedAndUnfinishedRounds() = runBlocking {
        val sessionId = repository.startFromTemplate(CatalogueIds.WORKOUT_TEMPLATE_1.asUuid())
        val dao = database.workoutSessionDao()
        val strength = dao.getBlocks(sessionId.toString()).first { it.type == "SUPERSET" }
        val exercise = dao.getExercises(strength.id).first()
        repository.recordResult(exercise.id.asUuid(), 1, SetResultInput(actualReps = 8, isCompleted = true))
        repository.recordResult(exercise.id.asUuid(), 2, SetResultInput(actualReps = 5, isSkipped = true))

        repository.completeSession(sessionId)

        val structure = repository.observeSessionStructure(sessionId).first()!!
        val saved = structure.blocks.first { it.type == WorkoutBlockType.SUPERSET }
            .exercises.first { it.id == exercise.id.asUuid() }
        assertEquals(SessionStatus.COMPLETED, structure.session.status)
        assertTrue(saved.results.single { it.roundNumber == 1 }.isCompleted)
        assertTrue(saved.results.single { it.roundNumber == 2 }.isSkipped)
        assertTrue(saved.results.none { it.roundNumber == 3 })
    }

    private fun String.asUuid() = java.util.UUID.fromString(this)
}
