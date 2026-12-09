package com.nofluffgym.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.nofluffgym.data.local.entity.SetLogEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SetLogDao {
    @Query("SELECT * FROM set_logs WHERE deletedAt IS NULL ORDER BY loggedAt ASC")
    fun observeAllActiveLogs(): Flow<List<SetLogEntity>>

    @Query("SELECT * FROM set_logs WHERE sessionId = :sessionId AND deletedAt IS NULL ORDER BY loggedAt ASC")
    suspend fun getLogsForSession(sessionId: String): List<SetLogEntity>

    @Query("SELECT * FROM set_logs")
    suspend fun getAllIncludingDeleted(): List<SetLogEntity>

    @Query("SELECT * FROM set_logs WHERE updatedAt > :since")
    suspend fun getUpdatedSince(since: Long): List<SetLogEntity>

    @Query("SELECT * FROM set_logs WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SetLogEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(setLog: SetLogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(setLogs: List<SetLogEntity>)

    @Query("UPDATE set_logs SET exerciseId = :targetExerciseId, updatedAt = :updatedAt WHERE exerciseId = :sourceExerciseId")
    suspend fun remapExercise(sourceExerciseId: String, targetExerciseId: String, updatedAt: Long)
}
