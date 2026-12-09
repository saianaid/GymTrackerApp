package com.gymtracker.app.data.catalogue

import androidx.room.withTransaction
import com.gymtracker.app.data.local.AppDatabase
import javax.inject.Inject

class CatalogueSeeder @Inject constructor(
    private val database: AppDatabase,
) {
    suspend fun seed() {
        database.withTransaction {
            val categoryDao = database.categoryDao()
            val exerciseDao = database.exerciseDao()
            val templateDao = database.workoutTemplateDao()
            categoryDao.upsertAll(CatalogueData.categories)
            exerciseDao.upsertAll(CatalogueData.exercises)
            CatalogueData.exercises.forEach { exercise ->
                exerciseDao.deleteComponents(exercise.id)
                exerciseDao.upsertComponents(CatalogueData.exerciseComponents.filter { it.exerciseId == exercise.id })
            }
            CatalogueData.templates.forEach { template ->
                val current = templateDao.get(template.id)
                if (current == null) {
                    templateDao.insertAll(listOf(template))
                    templateDao.insertBlocks(CatalogueData.templateBlocks.filter { it.templateId == template.id })
                    templateDao.insertExercises(CatalogueData.templateExercises.filter { exercise ->
                        CatalogueData.templateBlocks.any { block ->
                            block.templateId == template.id && block.id == exercise.blockId
                        }
                    })
                } else if (current.catalogVersion != template.catalogVersion) {
                    templateDao.deleteBlocks(template.id)
                    templateDao.update(template)
                    templateDao.insertBlocks(CatalogueData.templateBlocks.filter { it.templateId == template.id })
                    templateDao.insertExercises(CatalogueData.templateExercises.filter { exercise ->
                        CatalogueData.templateBlocks.any { block ->
                            block.templateId == template.id && block.id == exercise.blockId
                        }
                    })
                }
            }
            exerciseDao.deleteNotIn(CatalogueData.exercises.map { it.id })
        }
    }
}
