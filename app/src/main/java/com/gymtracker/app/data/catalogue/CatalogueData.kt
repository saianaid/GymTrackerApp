package com.gymtracker.app.data.catalogue

import com.gymtracker.app.data.local.entity.CategoryEntity
import com.gymtracker.app.data.local.entity.ExerciseComponentEntity
import com.gymtracker.app.data.local.entity.ExerciseEntity
import com.gymtracker.app.data.local.entity.TemplateBlockEntity
import com.gymtracker.app.data.local.entity.TemplateExerciseEntity
import com.gymtracker.app.data.local.entity.WorkoutTemplateEntity
import com.gymtracker.app.data.repository.RoundTargetCodec
import com.gymtracker.app.domain.model.ExecutionVariant
import com.gymtracker.app.domain.model.RoundTarget

object CatalogueData {
    const val TEMPLATE_VERSION = 3

    val categories = listOf(
        CategoryEntity(CatalogueIds.UPPER_BODY, "Upper body", null, 0),
        CategoryEntity(CatalogueIds.PULL, "Pull", CatalogueIds.UPPER_BODY, 0),
        CategoryEntity(CatalogueIds.PULL_VERTICAL, "Vertical", CatalogueIds.PULL, 0),
        CategoryEntity(CatalogueIds.PULL_HORIZONTAL, "Horizontal", CatalogueIds.PULL, 1),
        CategoryEntity(CatalogueIds.PUSH, "Push", CatalogueIds.UPPER_BODY, 1),
        CategoryEntity(CatalogueIds.PUSH_VERTICAL, "Vertical", CatalogueIds.PUSH, 0),
        CategoryEntity(CatalogueIds.PUSH_HORIZONTAL, "Horizontal", CatalogueIds.PUSH, 1),
        CategoryEntity(CatalogueIds.SHOULDER_ISOLATION, "Shoulder isolation", CatalogueIds.UPPER_BODY, 2),
        CategoryEntity(CatalogueIds.ISOMETRIC_SUPPORT, "Isometric support", CatalogueIds.UPPER_BODY, 3),
        CategoryEntity(CatalogueIds.LOWER_BODY, "Lower body", null, 1),
        CategoryEntity(CatalogueIds.LOWER_COMPOUND, "Compound", CatalogueIds.LOWER_BODY, 0),
        CategoryEntity(CatalogueIds.LOWER_EXPLOSIVE, "Explosive", CatalogueIds.LOWER_BODY, 1),
        CategoryEntity(CatalogueIds.LOWER_OTHER, "Other", CatalogueIds.LOWER_BODY, 2),
        CategoryEntity(CatalogueIds.CORE_HIP_FLEXORS, "Core and hip flexors", null, 2),
        CategoryEntity(CatalogueIds.CORE_STABILITY, "Core stability", CatalogueIds.CORE_HIP_FLEXORS, 0),
        CategoryEntity(CatalogueIds.HIP_FLEXORS, "Hip flexors", CatalogueIds.CORE_HIP_FLEXORS, 1),
        CategoryEntity(CatalogueIds.CORE_OTHER, "Other", CatalogueIds.CORE_HIP_FLEXORS, 2),
    )

    val exercises = listOf(
        ExerciseEntity(CatalogueIds.PULL_UPS, "Pull-ups", CatalogueIds.PULL_VERTICAL, true, false, true, externalWeightOptional = true, metricProfile = "BODYWEIGHT_STRENGTH"),
        ExerciseEntity(CatalogueIds.DIPS, "Dips", CatalogueIds.PUSH_VERTICAL, true, false, true, externalWeightOptional = true, metricProfile = "BODYWEIGHT_STRENGTH"),
        ExerciseEntity(CatalogueIds.PUSH_UPS, "Push-ups", CatalogueIds.PUSH_HORIZONTAL, true, false, false, metricProfile = "BODYWEIGHT_STRENGTH"),
        ExerciseEntity(CatalogueIds.WEIGHTED_PUSH_UPS, "Weighted push-ups", CatalogueIds.PUSH_HORIZONTAL, true, false, true, metricProfile = "BODYWEIGHT_STRENGTH"),
        ExerciseEntity(CatalogueIds.BODYWEIGHT_ROWS, "Bodyweight Rows", CatalogueIds.PULL_HORIZONTAL, true, false, false, metricProfile = "BODYWEIGHT_STRENGTH"),
        ExerciseEntity(CatalogueIds.LATERAL_RAISES, "Lateral raises", CatalogueIds.SHOULDER_ISOLATION, true, false, true, metricProfile = "WEIGHTED_STRENGTH"),
        ExerciseEntity(CatalogueIds.DEADLIFTS, "Deadlifts", CatalogueIds.LOWER_COMPOUND, true, false, true, metricProfile = "WEIGHTED_STRENGTH"),
        ExerciseEntity(CatalogueIds.BOX_JUMPS, "Box jumps", CatalogueIds.LOWER_EXPLOSIVE, true, false, false, metricProfile = "EXPLOSIVE"),
        ExerciseEntity(CatalogueIds.HIP_FLEXOR_COMPRESSION, "Hip flexor compression", CatalogueIds.HIP_FLEXORS, true, true, false, durationOptional = true, metricProfile = "REP_AND_ISOMETRIC"),
        ExerciseEntity(CatalogueIds.SIX_PLANK_VARIATIONS, "Plank sequence", CatalogueIds.CORE_STABILITY, false, true, false, metricProfile = "ISOMETRIC"),
        ExerciseEntity(CatalogueIds.RING_HOLDS, "Ring holds", CatalogueIds.ISOMETRIC_SUPPORT, false, true, false, metricProfile = "ISOMETRIC"),
        ExerciseEntity(CatalogueIds.HANDSTAND_HOLDS, "Handstand holds", CatalogueIds.PUSH_VERTICAL, false, true, false, metricProfile = "ISOMETRIC"),
    )

    val exerciseComponents = listOf(
        ExerciseComponentEntity(CatalogueIds.SIX_PLANK_VARIATIONS, 0, "Standard plank", true),
        ExerciseComponentEntity(CatalogueIds.SIX_PLANK_VARIATIONS, 1, "Side plank 1", true),
        ExerciseComponentEntity(CatalogueIds.SIX_PLANK_VARIATIONS, 2, "Side plank 2", true),
        ExerciseComponentEntity(CatalogueIds.SIX_PLANK_VARIATIONS, 3, "Inverted plank", true),
        ExerciseComponentEntity(CatalogueIds.SIX_PLANK_VARIATIONS, 4, "Boat", true),
        ExerciseComponentEntity(CatalogueIds.SIX_PLANK_VARIATIONS, 5, "Superman", true),
    )

    val templates = listOf(
        WorkoutTemplateEntity(
            id = CatalogueIds.WORKOUT_TEMPLATE_1,
            name = "Workout template 1",
            description = null,
            catalogVersion = TEMPLATE_VERSION,
        ),
    )

    val templateBlocks = listOf(
        TemplateBlockEntity(CatalogueIds.WARMUP_BLOCK, CatalogueIds.WORKOUT_TEMPLATE_1, "WARMUP", 0, 1),
        TemplateBlockEntity(CatalogueIds.SUPERSET_1_BLOCK, CatalogueIds.WORKOUT_TEMPLATE_1, "SUPERSET", 1, 3),
        TemplateBlockEntity(CatalogueIds.SUPERSET_2_BLOCK, CatalogueIds.WORKOUT_TEMPLATE_1, "SUPERSET", 2, 3),
        TemplateBlockEntity(CatalogueIds.SUPERSET_3_BLOCK, CatalogueIds.WORKOUT_TEMPLATE_1, "SUPERSET", 3, 3),
    )

    val templateExercises = listOf(
        TemplateExerciseEntity(CatalogueIds.TEMPLATE_PLANKS, CatalogueIds.WARMUP_BLOCK, CatalogueIds.SIX_PLANK_VARIATIONS, 0),
        TemplateExerciseEntity(CatalogueIds.TEMPLATE_PULL_UPS, CatalogueIds.SUPERSET_1_BLOCK, CatalogueIds.PULL_UPS, 0, roundTargets = RoundTargetCodec.encode(mapOf(
            1 to RoundTarget(reps = 5, executionVariant = ExecutionVariant.REGULAR),
            2 to RoundTarget(reps = 7, executionVariant = ExecutionVariant.NEGATIVE),
            3 to RoundTarget(reps = 7, executionVariant = ExecutionVariant.NEGATIVE),
        ))),
        TemplateExerciseEntity(CatalogueIds.TEMPLATE_WEIGHTED_PUSH_UPS, CatalogueIds.SUPERSET_1_BLOCK, CatalogueIds.WEIGHTED_PUSH_UPS, 1, roundTargets = RoundTargetCodec.encode((1..3).associateWith { RoundTarget(reps = 12, externalWeightKg = 5.0, executionVariant = ExecutionVariant.WEIGHTED) })),
        TemplateExerciseEntity(CatalogueIds.TEMPLATE_DIPS, CatalogueIds.SUPERSET_2_BLOCK, CatalogueIds.DIPS, 0, targetReps = 9),
        TemplateExerciseEntity(CatalogueIds.TEMPLATE_DEADLIFTS, CatalogueIds.SUPERSET_2_BLOCK, CatalogueIds.DEADLIFTS, 1, targetReps = 10, targetWeightKg = 80.0),
        TemplateExerciseEntity(CatalogueIds.TEMPLATE_ROWS, CatalogueIds.SUPERSET_3_BLOCK, CatalogueIds.BODYWEIGHT_ROWS, 0, roundTargets = RoundTargetCodec.encode((1..3).associateWith { RoundTarget(reps = 9, executionVariant = ExecutionVariant.BODYWEIGHT) })),
        TemplateExerciseEntity(
            CatalogueIds.TEMPLATE_HIP_FLEXOR_COMPRESSION,
            CatalogueIds.SUPERSET_3_BLOCK,
            CatalogueIds.HIP_FLEXOR_COMPRESSION,
            1,
            roundTargets = RoundTargetCodec.encode(mapOf(
                1 to RoundTarget(durationSeconds = 12), 2 to RoundTarget(reps = 12), 3 to RoundTarget(durationSeconds = 12),
            )),
        ),
        TemplateExerciseEntity(CatalogueIds.TEMPLATE_BOX_JUMPS, CatalogueIds.SUPERSET_3_BLOCK, CatalogueIds.BOX_JUMPS, 2, targetReps = 10),
    )
}
