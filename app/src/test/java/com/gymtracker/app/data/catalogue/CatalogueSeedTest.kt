package com.gymtracker.app.data.catalogue

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.gymtracker.app.data.local.AppDatabase
import com.gymtracker.app.data.repository.RoundTargetCodec
import com.gymtracker.app.data.local.entity.TemplateExerciseEntity
import com.gymtracker.app.domain.model.ExecutionVariant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CatalogueSeedTest {
    private lateinit var database: AppDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun seedCreatesThePredefinedHierarchyExercisesAndVersionedTemplate() = runBlocking {
        CatalogueSeeder(database).seed()

        assertEquals(17, database.categoryDao().observeAll().first().size)
        val exercises = database.exerciseDao().observeAll().first()
        assertEquals(12, exercises.size)
        assertEquals(
            listOf(
                "standard plank",
                "side plank 1",
                "side plank 2",
                "inverted plank",
                "boat",
                "superman",
            ),
            database.exerciseDao().getComponents(CatalogueIds.SIX_PLANK_VARIATIONS)
                .map { it.name.lowercase() },
        )
        assertTrue(exercises.first { it.id == CatalogueIds.PULL_UPS }.tracksWeight)
        assertTrue(exercises.first { it.id == CatalogueIds.HIP_FLEXOR_COMPRESSION }.durationOptional)
        assertFalse(exercises.first { it.id == CatalogueIds.PUSH_UPS }.tracksWeight)

        val template = requireNotNull(database.workoutTemplateDao().get(CatalogueIds.WORKOUT_TEMPLATE_1))
        assertEquals(CatalogueData.TEMPLATE_VERSION, template.catalogVersion)
        val blocks = database.workoutTemplateDao().getBlocks(template.id)
        assertEquals(listOf("WARMUP", "SUPERSET", "SUPERSET", "SUPERSET"), blocks.map { it.type })
        assertEquals(listOf(1, 3, 3, 3), blocks.map { it.rounds })
        assertEquals(7, blocks.sumOf { database.workoutTemplateDao().getExercises(it.id).size })
        assertEquals(
            listOf(
                CatalogueIds.SIX_PLANK_VARIATIONS,
                CatalogueIds.PULL_UPS, CatalogueIds.WEIGHTED_PUSH_UPS,
                CatalogueIds.DIPS, CatalogueIds.DEADLIFTS,
                CatalogueIds.BODYWEIGHT_ROWS, CatalogueIds.HIP_FLEXOR_COMPRESSION,
            ),
            blocks.flatMap { block ->
                database.workoutTemplateDao().getExercises(block.id).map { it.exerciseId }
            },
        )
        val pullUps = database.workoutTemplateDao().getExercises(CatalogueIds.SUPERSET_1_BLOCK)
            .first { it.exerciseId == CatalogueIds.PULL_UPS }
        assertTrue(pullUps.roundTargets.orEmpty().contains("NEGATIVE"))
        val superset1 = database.workoutTemplateDao().getExercises(CatalogueIds.SUPERSET_1_BLOCK)
        val pushUps = superset1.first { it.exerciseId == CatalogueIds.WEIGHTED_PUSH_UPS }
        val pushTargets = RoundTargetCodec.decode(pushUps.roundTargets)
        (1..3).forEach { round ->
            assertEquals(12, pushTargets[round]?.reps)
            assertEquals(5.0, requireNotNull(pushTargets[round]?.externalWeightKg), 0.0)
            assertEquals(ExecutionVariant.WEIGHTED, pushTargets[round]?.executionVariant)
        }
        val superset2 = database.workoutTemplateDao().getExercises(CatalogueIds.SUPERSET_2_BLOCK)
        assertEquals(9, superset2.first { it.exerciseId == CatalogueIds.DIPS }.targetReps)
        assertEquals(10, superset2.first { it.exerciseId == CatalogueIds.DEADLIFTS }.targetReps)
        assertEquals(80.0, requireNotNull(superset2.first { it.exerciseId == CatalogueIds.DEADLIFTS }.targetWeightKg), 0.0)
        val superset3 = database.workoutTemplateDao().getExercises(CatalogueIds.SUPERSET_3_BLOCK)
        assertEquals(
            listOf(CatalogueIds.BODYWEIGHT_ROWS, CatalogueIds.HIP_FLEXOR_COMPRESSION),
            superset3.map { it.exerciseId },
        )
        val rows = RoundTargetCodec.decode(superset3.first { it.exerciseId == CatalogueIds.BODYWEIGHT_ROWS }.roundTargets)
        (1..3).forEach { round ->
            assertEquals(9, rows[round]?.reps)
            assertEquals(ExecutionVariant.BODYWEIGHT, rows[round]?.executionVariant)
            assertNull(rows[round]?.externalWeightKg)
        }
        val hipTargets = RoundTargetCodec.decode(superset3.first { it.exerciseId == CatalogueIds.HIP_FLEXOR_COMPRESSION }.roundTargets)
        assertEquals(12, hipTargets[1]?.durationSeconds)
        assertEquals(12, hipTargets[2]?.reps)
        assertEquals(12, hipTargets[3]?.durationSeconds)
    }

    @Test
    fun upgradingVersionThreeTemplateRemovesAccidentallyAddedBoxJumps() = runBlocking {
        CatalogueSeeder(database).seed()
        val dao = database.workoutTemplateDao()
        val template = requireNotNull(dao.get(CatalogueIds.WORKOUT_TEMPLATE_1))
        dao.update(template.copy(catalogVersion = 3))
        dao.insertExercises(listOf(
            TemplateExerciseEntity(
                CatalogueIds.TEMPLATE_BOX_JUMPS,
                CatalogueIds.SUPERSET_3_BLOCK,
                CatalogueIds.BOX_JUMPS,
                2,
                targetReps = 10,
            ),
        ))

        CatalogueSeeder(database).seed()

        assertEquals(CatalogueData.TEMPLATE_VERSION, dao.get(CatalogueIds.WORKOUT_TEMPLATE_1)?.catalogVersion)
        val superset3 = dao.getExercises(CatalogueIds.SUPERSET_3_BLOCK)
        assertEquals(
            listOf(CatalogueIds.BODYWEIGHT_ROWS, CatalogueIds.HIP_FLEXOR_COMPRESSION),
            superset3.map { it.exerciseId },
        )
    }

    @Test
    fun reseedingIsIdempotent() = runBlocking {
        val seeder = CatalogueSeeder(database)
        seeder.seed()
        seeder.seed()

        assertEquals(17, database.categoryDao().observeAll().first().size)
        assertEquals(12, database.exerciseDao().observeAll().first().size)
        assertEquals(4, database.workoutTemplateDao().getBlocks(CatalogueIds.WORKOUT_TEMPLATE_1).size)
    }
}
