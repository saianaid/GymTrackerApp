package com.gymtracker.app.feature.workout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutHistoryCsvTest {
    private val header = "session_id,workout_name,session_date,duration_seconds,exercise_id,exercise_name,category,section,superset_id,round,repetitions,external_weight_kg,hold_duration_seconds,component_durations_seconds,cardio_activity,cardio_duration_seconds,distance_meters,heart_rate_bpm,cardio_entry_id"
    private val sid = "124572e5-d527-4f42-ba90-bc5372983841"
    private val eid = "3ddb5a53-0db1-53d3-8bc1-ad9067d940e6"

    @Test fun parsesQuotedEscapedFieldsOptionalValuesAndComponentDurations() {
        val csv = "$header\n$sid,\"Workout, \"\"quoted\"\"\",2026-12-12T11:17:52.785Z,120,$eid,\"Plank, sequence\",Core,WARMUP,,1,,,,\"0:60; 1:55; 2:60; 3:60; 4:60; 5:60\",,,,,"
        val workout = WorkoutHistoryCsv.parse(csv).workouts.single()
        assertEquals("Workout, \"quoted\"", workout.name)
        assertEquals("Plank, sequence", workout.exercises.single().name)
        assertEquals(6, workout.exercises.single().results.single().components.size)
        assertEquals(55, workout.exercises.single().results.single().components[1])
        assertEquals(null, workout.exercises.single().results.single().reps)
    }

    @Test fun rejectsMissingHeadersAndMalformedRows() {
        assertTrue(assertThrows(IllegalArgumentException::class.java) { WorkoutHistoryCsv.parse("session_id,workout_name\n") }.message!!.contains("Missing required"))
        assertTrue(assertThrows(IllegalArgumentException::class.java) { WorkoutHistoryCsv.parse("$header\nshort,row") }.message!!.contains("Malformed CSV row"))
        assertTrue(assertThrows(IllegalArgumentException::class.java) { WorkoutHistoryCsv.parse("$header\n\"unterminated") }.message!!.contains("unterminated"))
    }

    @Test fun parsesTheSuppliedHistoryShapeWithSupersetsAndCardio() {
        val superset = "946595d1-4af9-4151-8bdc-a4d266f9dfa8"
        val cardio = "67f56481-ab38-443f-b093-ae365f9cd1c5"
        val csv = "$header\n" +
            "$sid,Workout,2026-12-12T11:17:52.785Z,3821,$eid,Plank,Core,WARMUP,,1,,,,\"0:60; 1:60; 2:60; 3:60; 4:60; 5:60\",,,,,\n" +
            "$sid,Workout,2026-12-12T11:17:52.785Z,3821,$eid,Pull-ups,Core,SUPERSET,$superset,1,6,,,,,,,,\n" +
            listOf(sid, "Workout", "2026-12-12T11:17:52.785Z", "3821", "", "", "", "", "", "", "", "", "", "", "Elliptical", "1200", "", "", cardio).joinToString(",")
        val preview = WorkoutHistoryCsv.parse(csv)
        assertEquals(1, preview.workouts.size)
        assertEquals(2, preview.exerciseRecords)
        assertEquals(1, preview.cardioEntries)
        assertEquals(superset, preview.workouts.single().exercises.last().supersetId)
        assertEquals(1200, preview.workouts.single().cardio.single().seconds)
    }
}
