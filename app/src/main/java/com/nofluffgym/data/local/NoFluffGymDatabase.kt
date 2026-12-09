package com.nofluffgym.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.nofluffgym.data.local.dao.ExerciseDao
import com.nofluffgym.data.local.dao.SetLogDao
import com.nofluffgym.data.local.dao.SyncPeerDao
import com.nofluffgym.data.local.dao.WorkoutSessionDao
import com.nofluffgym.data.local.entity.ExerciseEntity
import com.nofluffgym.data.local.entity.SetLogEntity
import com.nofluffgym.data.local.entity.SyncPeerEntity
import com.nofluffgym.data.local.entity.WorkoutSessionEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        ExerciseEntity::class,
        WorkoutSessionEntity::class,
        SetLogEntity::class,
        SyncPeerEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class NoFluffGymDatabase : RoomDatabase() {
    abstract fun exerciseDao(): ExerciseDao
    abstract fun workoutSessionDao(): WorkoutSessionDao
    abstract fun setLogDao(): SetLogDao
    abstract fun syncPeerDao(): SyncPeerDao

    companion object {
        private const val DB_NAME = "nofluffgym.db"

        /**
         * Fixed starter UUIDs so freshly installed devices share identical IDs
         * for built-in exercises before their first Wi-Fi / Nearby sync.
         */
        val STARTER_EXERCISES: List<ExerciseEntity> = listOf(
            ExerciseEntity("00000000-0000-4000-8000-000000000001", "Bench Press", "Chest", 90, 1L),
            ExerciseEntity("00000000-0000-4000-8000-000000000002", "Incline Dumbbell Press", "Chest", 90, 1L),
            ExerciseEntity("00000000-0000-4000-8000-000000000003", "Cable Fly", "Chest", 60, 1L),
            ExerciseEntity("00000000-0000-4000-8000-000000000004", "Back Squat", "Legs", 120, 1L),
            ExerciseEntity("00000000-0000-4000-8000-000000000005", "Romanian Deadlift", "Legs", 90, 1L),
            ExerciseEntity("00000000-0000-4000-8000-000000000006", "Leg Press", "Legs", 90, 1L),
            ExerciseEntity("00000000-0000-4000-8000-000000000007", "Deadlift", "Back", 120, 1L),
            ExerciseEntity("00000000-0000-4000-8000-000000000008", "Pull-ups", "Back", 90, 1L),
            ExerciseEntity("00000000-0000-4000-8000-000000000009", "Barbell Row", "Back", 90, 1L),
            ExerciseEntity("00000000-0000-4000-8000-000000000010", "Lat Pulldown", "Back", 60, 1L),
            ExerciseEntity("00000000-0000-4000-8000-000000000011", "Overhead Press", "Shoulders", 90, 1L),
            ExerciseEntity("00000000-0000-4000-8000-000000000012", "Lateral Raise", "Shoulders", 60, 1L),
            ExerciseEntity("00000000-0000-4000-8000-000000000013", "Dumbbell Curl", "Arms", 60, 1L),
            ExerciseEntity("00000000-0000-4000-8000-000000000014", "Tricep Pushdown", "Arms", 60, 1L),
            ExerciseEntity("00000000-0000-4000-8000-000000000015", "Hanging Leg Raise", "Core", 60, 1L)
        )

        fun build(context: Context): NoFluffGymDatabase {
            lateinit var db: NoFluffGymDatabase
            db = Room.databaseBuilder(
                context.applicationContext,
                NoFluffGymDatabase::class.java,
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
