package com.gymtracker.app.data.repository

import com.gymtracker.app.data.local.AppDatabase
import com.gymtracker.app.domain.model.ExerciseTarget
import com.gymtracker.app.domain.model.TemplateBlock
import com.gymtracker.app.domain.model.TemplateExercise
import com.gymtracker.app.domain.model.WorkoutBlockType
import com.gymtracker.app.domain.model.WorkoutTemplate
import com.gymtracker.app.domain.repository.WorkoutTemplateRepository
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomWorkoutTemplateRepository @Inject constructor(
    private val database: AppDatabase,
) : WorkoutTemplateRepository {
    override fun observeTemplates(): Flow<List<WorkoutTemplate>> =
        database.workoutTemplateDao().observeAll().map { templates ->
            templates.mapNotNull { template -> getTemplate(UUID.fromString(template.id)) }
        }

    override suspend fun getTemplate(templateId: UUID): WorkoutTemplate? {
        val templateDao = database.workoutTemplateDao()
        val template = templateDao.get(templateId.toString()) ?: return null
        val blocks = templateDao.getBlocks(template.id).map { block ->
            TemplateBlock(
                id = UUID.fromString(block.id),
                type = WorkoutBlockType.valueOf(block.type),
                sortOrder = block.sortOrder,
                rounds = block.rounds,
                exercises = templateDao.getExercises(block.id).map { exercise ->
                    TemplateExercise(
                        id = UUID.fromString(exercise.id),
                        exerciseId = UUID.fromString(exercise.exerciseId),
                        sortOrder = exercise.sortOrder,
                        target = ExerciseTarget(
                            reps = exercise.targetReps,
                            durationSeconds = exercise.targetDurationSeconds,
                            weightKg = exercise.targetWeightKg,
                        ),
                        roundTargets = RoundTargetCodec.decode(exercise.roundTargets),
                    )
                },
            )
        }
        return WorkoutTemplate(
            id = UUID.fromString(template.id),
            name = template.name,
            description = template.description,
            catalogVersion = template.catalogVersion,
            blocks = blocks,
        )
    }
}
