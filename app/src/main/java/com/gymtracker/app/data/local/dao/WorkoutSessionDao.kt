package com.gymtracker.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.gymtracker.app.data.local.entity.CardioEntryEntity
import com.gymtracker.app.data.local.entity.SessionBlockEntity
import com.gymtracker.app.data.local.entity.SessionExerciseComponentEntity
import com.gymtracker.app.data.local.entity.SessionExerciseEntity
import com.gymtracker.app.data.local.entity.SetResultComponentEntity
import com.gymtracker.app.data.local.entity.SetResultEntity
import com.gymtracker.app.data.local.entity.WorkoutSessionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkoutSessionDao {
    @Query(
        """
        SELECT * FROM workout_sessions
        WHERE status IN ('IN_PROGRESS', 'SAVED_INCOMPLETE')
        ORDER BY startedAt DESC
        LIMIT 1
        """,
    )
    fun observeActive(): Flow<WorkoutSessionEntity?>

    @Query("SELECT * FROM workout_sessions WHERE status IN ('IN_PROGRESS', 'SAVED_INCOMPLETE') ORDER BY startedAt DESC")
    fun observeActiveSessions(): Flow<List<WorkoutSessionEntity>>

    @Query("SELECT * FROM workout_sessions ORDER BY COALESCE(completedAt, startedAt) DESC")
    fun observeAllSessions(): Flow<List<WorkoutSessionEntity>>

    @Query("SELECT * FROM workout_sessions WHERE id = :sessionId")
    fun observeById(sessionId: String): Flow<WorkoutSessionEntity?>

    @Query("SELECT * FROM workout_sessions WHERE id = :sessionId")
    suspend fun getById(sessionId: String): WorkoutSessionEntity?

    @Query("SELECT * FROM workout_sessions WHERE status = 'COMPLETED'")
    suspend fun getCompletedSessions(): List<WorkoutSessionEntity>

    @Query(
        """
        SELECT result.* FROM set_results AS result
        INNER JOIN session_exercises AS exercise ON exercise.id = result.sessionExerciseId
        INNER JOIN session_blocks AS block ON block.id = exercise.blockId
        WHERE block.sessionId = :sessionId
        ORDER BY result.roundNumber
        """,
    )
    fun observeResultsForSession(sessionId: String): Flow<List<SetResultEntity>>

    @Query(
        """
        SELECT component.* FROM set_result_components AS component
        INNER JOIN session_exercises AS exercise ON exercise.id = component.sessionExerciseId
        INNER JOIN session_blocks AS block ON block.id = exercise.blockId
        WHERE block.sessionId = :sessionId
        """,
    )
    fun observeResultComponentsForSession(sessionId: String): Flow<List<SetResultComponentEntity>>

    @Query("SELECT * FROM session_blocks WHERE sessionId = :sessionId ORDER BY sortOrder")
    suspend fun getBlocks(sessionId: String): List<SessionBlockEntity>

    @Query("SELECT * FROM session_blocks WHERE id = :blockId")
    suspend fun getBlock(blockId: String): SessionBlockEntity?

    @Query("SELECT * FROM cardio_entries WHERE sessionId = :sessionId ORDER BY sortOrder")
    suspend fun getCardioEntries(sessionId: String): List<CardioEntryEntity>

    @Query("SELECT * FROM cardio_entries WHERE sessionId = :sessionId ORDER BY sortOrder")
    fun observeCardioEntries(sessionId: String): Flow<List<CardioEntryEntity>>

    @Query("SELECT * FROM cardio_entries WHERE id = :entryId")
    suspend fun getCardioEntry(entryId: String): CardioEntryEntity?

    @Query("SELECT MAX(sortOrder) FROM cardio_entries WHERE sessionId = :sessionId")
    suspend fun getLastCardioSortOrder(sessionId: String): Int?

    @Query("SELECT * FROM session_exercises WHERE blockId = :blockId ORDER BY sortOrder")
    suspend fun getExercises(blockId: String): List<SessionExerciseEntity>

    @Query("SELECT * FROM session_exercises WHERE id = :sessionExerciseId")
    suspend fun getExercise(sessionExerciseId: String): SessionExerciseEntity?

    @Query("SELECT * FROM set_results WHERE sessionExerciseId = :sessionExerciseId AND roundNumber = :roundNumber")
    suspend fun getResult(sessionExerciseId: String, roundNumber: Int): SetResultEntity?

    @Query("SELECT * FROM set_result_components WHERE setResultId = :resultId ORDER BY componentPosition")
    suspend fun getResultComponents(resultId: String): List<SetResultComponentEntity>

    @Query("SELECT MAX(sortOrder) FROM session_exercises WHERE blockId = :blockId")
    suspend fun getLastExerciseSortOrder(blockId: String): Int?

    @Query("SELECT * FROM session_exercise_components WHERE sessionExerciseId = :sessionExerciseId ORDER BY position")
    suspend fun getExerciseComponents(sessionExerciseId: String): List<SessionExerciseComponentEntity>

    @Query(
        """
        SELECT EXISTS(
            SELECT 1 FROM set_results AS result
            INNER JOIN session_exercises AS exercise
                ON exercise.id = result.sessionExerciseId
            WHERE exercise.blockId = :blockId
                AND exercise.isActive = 1
                AND result.roundNumber > :roundCount
        )
        """,
    )
    suspend fun hasResultsBeyondRound(blockId: String, roundCount: Int): Boolean

    @Query(
        """
        DELETE FROM set_results
        WHERE sessionExerciseId IN (
            SELECT id FROM session_exercises WHERE blockId = :blockId AND isActive = 1
        ) AND roundNumber > :roundCount
        """,
    )
    suspend fun deleteResultsBeyondRound(blockId: String, roundCount: Int)

    @Query("UPDATE session_blocks SET rounds = :roundCount WHERE id = :blockId")
    suspend fun updateBlockRounds(blockId: String, roundCount: Int)

    @Query("DELETE FROM set_results WHERE sessionExerciseId IN (SELECT exercise.id FROM session_exercises AS exercise INNER JOIN session_blocks AS block ON block.id = exercise.blockId WHERE block.sessionId = :sessionId)")
    suspend fun deleteResultsForSession(sessionId: String)

    @Query("DELETE FROM session_exercise_components WHERE sessionExerciseId IN (SELECT exercise.id FROM session_exercises AS exercise INNER JOIN session_blocks AS block ON block.id = exercise.blockId WHERE block.sessionId = :sessionId)")
    suspend fun deleteExerciseComponentsForSession(sessionId: String)

    @Query("DELETE FROM session_exercises WHERE blockId IN (SELECT id FROM session_blocks WHERE sessionId = :sessionId)")
    suspend fun deleteExercisesForSession(sessionId: String)

    @Query("DELETE FROM session_blocks WHERE sessionId = :sessionId")
    suspend fun deleteBlocksForSession(sessionId: String)

    @Query("DELETE FROM cardio_entries WHERE sessionId = :sessionId")
    suspend fun deleteCardioForSession(sessionId: String)

    @Query("DELETE FROM cardio_entries WHERE id = :entryId")
    suspend fun deleteCardioEntry(entryId: String)

    @Query("DELETE FROM workout_sessions WHERE id = :sessionId")
    suspend fun deleteSession(sessionId: String)

    @Query(
        """
        SELECT result.* FROM set_results AS result
        INNER JOIN session_exercises AS exercise
            ON exercise.id = result.sessionExerciseId
        INNER JOIN session_blocks AS block
            ON block.id = exercise.blockId
        INNER JOIN workout_sessions AS session
            ON session.id = block.sessionId
        WHERE exercise.exerciseId = :exerciseId
            AND session.status = 'COMPLETED'
            AND session.id != :currentSessionId
            AND result.isCompleted = 1
            AND session.id = (
                SELECT previous.id
                FROM workout_sessions AS previous
                INNER JOIN session_blocks AS previousBlock
                    ON previousBlock.sessionId = previous.id
                INNER JOIN session_exercises AS previousExercise
                    ON previousExercise.blockId = previousBlock.id
                WHERE previousExercise.exerciseId = :exerciseId
                    AND previous.status = 'COMPLETED'
                    AND previous.id != :currentSessionId
                ORDER BY previous.startedAt DESC
                LIMIT 1
            )
        ORDER BY result.roundNumber
        """,
    )
    fun observePreviousPerformance(
        exerciseId: String,
        currentSessionId: String,
    ): Flow<List<SetResultEntity>>

    @Query(
        """
        SELECT component.* FROM set_result_components AS component
        INNER JOIN set_results AS result ON result.id = component.setResultId
        INNER JOIN session_exercises AS exercise
            ON exercise.id = result.sessionExerciseId
        INNER JOIN session_blocks AS block ON block.id = exercise.blockId
        INNER JOIN workout_sessions AS session ON session.id = block.sessionId
        WHERE exercise.exerciseId = :exerciseId
            AND session.status = 'COMPLETED'
            AND session.id != :currentSessionId
            AND result.isCompleted = 1
            AND session.id = (
                SELECT previous.id
                FROM workout_sessions AS previous
                INNER JOIN session_blocks AS previousBlock
                    ON previousBlock.sessionId = previous.id
                INNER JOIN session_exercises AS previousExercise
                    ON previousExercise.blockId = previousBlock.id
                WHERE previousExercise.exerciseId = :exerciseId
                    AND previous.status = 'COMPLETED'
                    AND previous.id != :currentSessionId
                ORDER BY previous.startedAt DESC
                LIMIT 1
            )
        ORDER BY component.componentPosition
        """,
    )
    fun observePreviousComponentPerformance(
        exerciseId: String,
        currentSessionId: String,
    ): Flow<List<SetResultComponentEntity>>

    @Query(
        """
        SELECT session.startedAt FROM workout_sessions AS session
        INNER JOIN session_blocks AS block ON block.sessionId = session.id
        INNER JOIN session_exercises AS exercise ON exercise.blockId = block.id
        WHERE exercise.exerciseId = :exerciseId
            AND session.status = 'COMPLETED'
            AND session.id != :currentSessionId
        ORDER BY session.startedAt DESC LIMIT 1
        """,
    )
    fun observePreviousSessionStartedAt(exerciseId: String, currentSessionId: String): Flow<Long?>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSession(session: WorkoutSessionEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertBlocks(blocks: List<SessionBlockEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertExercises(exercises: List<SessionExerciseEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertComponents(components: List<SessionExerciseComponentEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertResults(results: List<SetResultEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertResultComponents(components: List<SetResultComponentEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCardio(entries: List<CardioEntryEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertResult(result: SetResultEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertResultComponent(component: SetResultComponentEntity)

    @Query("DELETE FROM set_result_components WHERE setResultId = :resultId")
    suspend fun deleteResultComponents(resultId: String)

    @Update
    suspend fun updateResult(result: SetResultEntity)

    @Update
    suspend fun updateSession(session: WorkoutSessionEntity)

    @Update
    suspend fun updateExercise(exercise: SessionExerciseEntity)

    @Update
    suspend fun updateExercises(exercises: List<SessionExerciseEntity>)

    @Update
    suspend fun updateComponents(components: List<SessionExerciseComponentEntity>)

    @Update
    suspend fun updateBlock(block: SessionBlockEntity)

    @Update
    suspend fun updateCardioEntry(entry: CardioEntryEntity)
}
