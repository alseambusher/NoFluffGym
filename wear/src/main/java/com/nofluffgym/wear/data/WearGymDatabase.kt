package com.nofluffgym.wear.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "exercises")
data class WearExerciseEntity(
    @PrimaryKey val id: String,
    val name: String,
    val muscleGroup: String,
    val defaultRestSeconds: Int? = null,
    val updatedAt: Long,
    val deletedAt: Long? = null
)

@Serializable
@Entity(tableName = "workout_sessions")
data class WearWorkoutSessionEntity(
    @PrimaryKey val id: String,
    val startedAt: Long,
    val endedAt: Long? = null,
    val notes: String? = null,
    val originDeviceId: String = "",
    val updatedAt: Long,
    val deletedAt: Long? = null
)

@Serializable
@Entity(
    tableName = "set_logs",
    foreignKeys = [
        ForeignKey(
            entity = WearWorkoutSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = WearExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exerciseId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["sessionId"]),
        Index(value = ["exerciseId"]),
        Index(value = ["loggedAt"])
    ]
)
data class WearSetLogEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val exerciseId: String,
    val reps: Int,
    val weight: Double,
    val restTimerSeconds: Int? = null,
    val loggedAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null
)

@Dao
interface WearExerciseDao {
    @Query("SELECT * FROM exercises WHERE deletedAt IS NULL ORDER BY name COLLATE NOCASE ASC")
    fun observeActiveExercises(): Flow<List<WearExerciseEntity>>

    @Query("SELECT * FROM exercises")
    suspend fun getAllIncludingDeleted(): List<WearExerciseEntity>

    @Upsert
    suspend fun upsert(exercise: WearExerciseEntity)

    @Upsert
    suspend fun upsertAll(exercises: List<WearExerciseEntity>)
}

@Dao
interface WearWorkoutSessionDao {
    @Query("SELECT * FROM workout_sessions WHERE deletedAt IS NULL ORDER BY startedAt DESC")
    fun observeSessions(): Flow<List<WearWorkoutSessionEntity>>

    @Query("SELECT * FROM workout_sessions WHERE endedAt IS NULL AND deletedAt IS NULL ORDER BY startedAt DESC LIMIT 1")
    fun observeActiveSession(): Flow<WearWorkoutSessionEntity?>

    @Query("SELECT * FROM workout_sessions WHERE endedAt IS NULL AND deletedAt IS NULL ORDER BY startedAt DESC LIMIT 1")
    suspend fun getActiveSession(): WearWorkoutSessionEntity?

    @Query("SELECT * FROM workout_sessions")
    suspend fun getAllIncludingDeleted(): List<WearWorkoutSessionEntity>

    @Upsert
    suspend fun upsert(session: WearWorkoutSessionEntity)

    @Upsert
    suspend fun upsertAll(sessions: List<WearWorkoutSessionEntity>)
}

@Dao
interface WearSetLogDao {
    @Query("SELECT * FROM set_logs WHERE deletedAt IS NULL ORDER BY loggedAt ASC")
    fun observeAllActiveLogs(): Flow<List<WearSetLogEntity>>

    @Query("SELECT * FROM set_logs WHERE sessionId = :sessionId AND deletedAt IS NULL ORDER BY loggedAt ASC")
    suspend fun getLogsForSession(sessionId: String): List<WearSetLogEntity>

    @Query("SELECT * FROM set_logs")
    suspend fun getAllIncludingDeleted(): List<WearSetLogEntity>

    @Upsert
    suspend fun upsert(setLog: WearSetLogEntity)

    @Upsert
    suspend fun upsertAll(setLogs: List<WearSetLogEntity>)
}

@Database(
    entities = [
        WearExerciseEntity::class,
        WearWorkoutSessionEntity::class,
        WearSetLogEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class WearGymDatabase : RoomDatabase() {
    abstract fun exerciseDao(): WearExerciseDao
    abstract fun sessionDao(): WearWorkoutSessionDao
    abstract fun setLogDao(): WearSetLogDao

    suspend fun applySyncMerge(
        exercises: List<WearExerciseEntity>,
        sessions: List<WearWorkoutSessionEntity>,
        setLogs: List<WearSetLogEntity>
    ) {
        withTransaction {
            if (exercises.isNotEmpty()) exerciseDao().upsertAll(exercises)
            if (sessions.isNotEmpty()) sessionDao().upsertAll(sessions)
            if (setLogs.isNotEmpty()) setLogDao().upsertAll(setLogs)
        }
    }

    companion object {
        private const val DB_NAME = "nofluffgym_wear.db"

        // Identical deterministic starter UUIDs as :app so watch & phone match seamlessly
        val STARTER_EXERCISES: List<WearExerciseEntity> = listOf(
            WearExerciseEntity("00000000-0000-4000-8000-000000000001", "Bench Press", "Chest", 90, 1L),
            WearExerciseEntity("00000000-0000-4000-8000-000000000002", "Incline Dumbbell Press", "Chest", 90, 1L),
            WearExerciseEntity("00000000-0000-4000-8000-000000000003", "Cable Fly", "Chest", 60, 1L),
            WearExerciseEntity("00000000-0000-4000-8000-000000000004", "Back Squat", "Legs", 120, 1L),
            WearExerciseEntity("00000000-0000-4000-8000-000000000005", "Romanian Deadlift", "Legs", 90, 1L),
            WearExerciseEntity("00000000-0000-4000-8000-000000000006", "Leg Press", "Legs", 90, 1L),
            WearExerciseEntity("00000000-0000-4000-8000-000000000007", "Deadlift", "Back", 120, 1L),
            WearExerciseEntity("00000000-0000-4000-8000-000000000008", "Pull-ups", "Back", 90, 1L),
            WearExerciseEntity("00000000-0000-4000-8000-000000000009", "Barbell Row", "Back", 90, 1L),
            WearExerciseEntity("00000000-0000-4000-8000-000000000010", "Lat Pulldown", "Back", 60, 1L),
            WearExerciseEntity("00000000-0000-4000-8000-000000000011", "Overhead Press", "Shoulders", 90, 1L),
            WearExerciseEntity("00000000-0000-4000-8000-000000000012", "Lateral Raise", "Shoulders", 60, 1L),
            WearExerciseEntity("00000000-0000-4000-8000-000000000013", "Dumbbell Curl", "Arms", 60, 1L),
            WearExerciseEntity("00000000-0000-4000-8000-000000000014", "Tricep Pushdown", "Arms", 60, 1L),
            WearExerciseEntity("00000000-0000-4000-8000-000000000015", "Hanging Leg Raise", "Core", 60, 1L)
        )

        fun build(context: Context): WearGymDatabase {
            lateinit var db: WearGymDatabase
            db = Room.databaseBuilder(
                context.applicationContext,
                WearGymDatabase::class.java,
                DB_NAME
            ).addCallback(object : Callback() {
                override fun onCreate(sqliteDb: SupportSQLiteDatabase) {
                    super.onCreate(sqliteDb)
                    CoroutineScope(Dispatchers.IO).launch {
                        db.exerciseDao().upsertAll(STARTER_EXERCISES)
                    }
                }
            }).build()
            return db
        }
    }
}
