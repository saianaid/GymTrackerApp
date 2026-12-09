package com.gymtracker.app.data.catalogue

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.gymtracker.app.data.local.AppDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
        assertEquals(1, template.catalogVersion)
        val blocks = database.workoutTemplateDao().getBlocks(template.id)
        assertEquals(listOf("WARMUP", "SUPERSET", "SUPERSET", "SUPERSET"), blocks.map { it.type })
        assertEquals(listOf(1, 3, 3, 3), blocks.map { it.rounds })
        assertEquals(7, blocks.sumOf { database.workoutTemplateDao().getExercises(it.id).size })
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
