package com.nofluffgym.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nofluffgym.data.local.NoFluffGymDatabase
import com.nofluffgym.data.local.entity.ExerciseEntity
import com.nofluffgym.data.local.entity.SetLogEntity
import com.nofluffgym.data.local.entity.WorkoutSessionEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NoFluffGymDatabaseTest {

    private lateinit var db: NoFluffGymDatabase

    @Before
    fun setup() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            NoFluffGymDatabase::class.java
        ).allowMainThreadQueries().build()
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun stoppingSession_preservesLoggedSetsWithForeignKeyCascade() = runBlocking {
        val exercise = ExerciseEntity("ex-1", "Bench Press", "Chest", 90, updatedAt = 100L)
        val session = WorkoutSessionEntity("s-1", startedAt = 1000L, endedAt = null, updatedAt = 1000L)
        val set1 = SetLogEntity("l-1", "s-1", "ex-1", reps = 10, weight = 135.0, loggedAt = 1100L, updatedAt = 1100L)
        val set2 = SetLogEntity("l-2", "s-1", "ex-1", reps = 8, weight = 155.0, loggedAt = 1200L, updatedAt = 1200L)

        db.exerciseDao().upsert(exercise)
        db.workoutSessionDao().upsert(session)
        db.setLogDao().upsertAll(listOf(set1, set2))

        // Stop session via @Upsert (must NOT trigger ON DELETE CASCADE)
        db.workoutSessionDao().upsert(session.copy(endedAt = 2000L, updatedAt = 2000L))

        val remainingLogs = db.setLogDao().getLogsForSession("s-1")
        assertEquals(2, remainingLogs.size)
        assertEquals(155.0, remainingLogs[1].weight, 0.01)

        // Updating exercise via @Upsert (must NOT violate ON DELETE RESTRICT)
        db.exerciseDao().upsert(exercise.copy(defaultRestSeconds = 120, updatedAt = 3000L))
        assertEquals(120, db.exerciseDao().getById("ex-1")?.defaultRestSeconds)
    }
}
