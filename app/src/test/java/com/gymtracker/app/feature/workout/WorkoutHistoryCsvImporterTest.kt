package com.gymtracker.app.feature.workout

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.gymtracker.app.data.local.AppDatabase
import com.gymtracker.app.data.repository.RoomWorkoutSessionRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WorkoutHistoryCsvImporterTest {
    private lateinit var db: AppDatabase
    private lateinit var importer: WorkoutHistoryCsvImporter
    private val session = UUID.fromString("124572e5-d527-4f42-ba90-bc5372983841")
    private val unknown = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa")
    private val supersetIds = listOf("946595d1-4af9-4151-8bdc-a4d266f9dfa8", "a69595d1-4af9-4151-8bdc-a4d266f9dfa8", "b69595d1-4af9-4151-8bdc-a4d266f9dfa8")
    private val cardioId = "67f56481-ab38-443f-b093-ae365f9cd1c5"

    @Before fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        importer = WorkoutHistoryCsvImporter(db)
    }
    @After fun tearDown() = db.close()

    @Test fun restoresComponentsSupersetsCardioAndRoundTripsAndSkipsDuplicate() = runBlocking {
        val preview = WorkoutHistoryCsv.parse(fixture())
        val result = importer.import(preview)
        assertEquals(1, result.imported)
        assertEquals(0, result.skipped)

        val dao = db.workoutSessionDao()
        val restored = requireNotNull(dao.getById(session.toString()))
        assertEquals("COMPLETED", restored.status)
        assertNull(restored.templateId)
        val blocks = dao.getBlocks(session.toString())
        assertEquals(4, blocks.size)
        assertEquals(3, blocks.count { it.type == "SUPERSET" })
        assertEquals(supersetIds.toSet(), blocks.filter { it.type == "SUPERSET" }.map { it.id }.toSet())
        assertTrue(blocks.filter { it.type == "SUPERSET" }.all { it.rounds == 3 })
        val firstSupersetExercise = dao.getExercises(blocks[1].id).single()
        for (round in 1..3) assertEquals(5 + round, dao.getResult(firstSupersetExercise.id, round)?.actualReps)
        val warmupExercise = dao.getExercises(blocks.first().id).single()
        assertEquals(unknown.toString(), warmupExercise.exerciseId)
        assertEquals("Plank sequence", warmupExercise.exerciseNameSnapshot)
        assertEquals("0:60; 1:55; 2:60; 3:60; 4:60; 5:60", dao.getResultComponents(
            requireNotNull(dao.getResult(warmupExercise.id, 1)).id,
        ).joinToString("; ") { "${it.componentPosition}:${it.actualDurationSeconds}" })
        val cardio = dao.getCardioEntries(session.toString()).single()
        assertEquals(cardioId, cardio.id)
        assertEquals(1200, cardio.durationSeconds)
        assertEquals(140, cardio.averageHeartRateBpm)

        val structure = RoomWorkoutSessionRepository(db).observeSessionStructure(session).first()!!
        val exportedThenParsed = WorkoutHistoryCsv.parse(WorkoutHistoryCsv.render(listOf(structure))).workouts.single()
        assertEquals(6, exportedThenParsed.exercises.first().results.first().components.size)
        assertEquals(9, exportedThenParsed.exercises.filter { it.section == "SUPERSET" }.sumOf { it.results.size })
        assertEquals(1, exportedThenParsed.cardio.size)
        assertEquals(3821, exportedThenParsed.durationSeconds)

        val duplicate = importer.import(preview)
        assertEquals(0, duplicate.imported)
        assertEquals(1, duplicate.skipped)
        assertEquals(4, dao.getBlocks(session.toString()).size)
        assertEquals(1, dao.getCardioEntries(session.toString()).size)
    }

    @Test fun rollsBackWholeSessionIfAChildInsertFails() = runBlocking {
        val duplicatedCardio = fixture(includeSecondCardio = true)
        val preview = WorkoutHistoryCsv.parse(duplicatedCardio)
        val failure = runCatching { importer.import(preview) }.exceptionOrNull()
        assertTrue("duplicate cardio primary key should fail", failure != null)
        assertNull(db.workoutSessionDao().getById(session.toString()))
        assertTrue(db.workoutSessionDao().getBlocks(session.toString()).isEmpty())
    }

    @Test fun importsMultipleWorkoutsFromOneCsv() {
        val csv = fixture()
        val secondSession = "224572e5-d527-4f42-ba90-bc5372983841"
        val secondEntry = "77f56481-ab38-443f-b093-ae365f9cd1c5"
        val secondRow = listOf(secondSession, "Workout two", "2026-12-13T11:17:52.785Z", "60", "", "", "", "", "", "", "", "", "", "", "Spinning", "600", "", "120", secondEntry).joinToString(",")
        val preview = WorkoutHistoryCsv.parse("$csv\n$secondRow")
        assertEquals(2, preview.workouts.size)
        assertEquals(setOf(session.toString(), secondSession), preview.workouts.map { it.id.toString() }.toSet())
    }

    private fun fixture(includeSecondCardio: Boolean = false): String {
        val header = "session_id,workout_name,session_date,duration_seconds,exercise_id,exercise_name,category,section,superset_id,round,repetitions,external_weight_kg,hold_duration_seconds,component_durations_seconds,cardio_activity,cardio_duration_seconds,distance_meters,heart_rate_bpm,cardio_entry_id"
        val lines = mutableListOf(header)
        val base = arrayOf(session.toString(), "Workout history", "2026-12-12T11:17:52.785Z", "3821")
        for (round in 1..3) {
            val fields = MutableList(19) { "" }
            base.forEachIndexed { index, value -> fields[index] = value }
            fields[4] = unknown.toString(); fields[5] = "Plank sequence"; fields[6] = "Core stability"; fields[7] = "WARMUP"
            fields[9] = round.toString(); fields[13] = "0:60; 1:55; 2:60; 3:60; 4:60; 5:60"
            lines += fields.joinToString(",")
        }
        supersetIds.forEachIndexed { block, superset ->
            val exerciseId = UUID.nameUUIDFromBytes("exercise-$block".toByteArray()).toString()
            for (round in 1..3) {
                val fields = MutableList(19) { "" }
                base.forEachIndexed { index, value -> fields[index] = value }
                fields[4] = exerciseId; fields[5] = "Exercise $block"; fields[6] = "Strength"; fields[7] = "SUPERSET"
                fields[8] = superset; fields[9] = round.toString(); fields[10] = (5 + round).toString()
                lines += fields.joinToString(",")
            }
        }
        val cardio = MutableList(19) { "" }
        base.forEachIndexed { index, value -> cardio[index] = value }
        cardio[14] = "Elliptical"; cardio[15] = "1200"; cardio[17] = "140"; cardio[18] = cardioId
        lines += cardio.joinToString(",")
        if (includeSecondCardio) lines += cardio.joinToString(",")
        return lines.joinToString("\n")
    }
}
