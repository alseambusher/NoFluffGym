package com.nofluffgym.sync

import com.nofluffgym.data.local.entity.ExerciseEntity
import com.nofluffgym.data.local.entity.SetLogEntity
import com.nofluffgym.data.local.entity.WorkoutSessionEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncMergeEngineTest {

    @Test
    fun computeMerge_usesLastWriteWinsAndPreservesTombstones() {
        val localEx = ExerciseEntity("ex-1", "Bench Press", "Chest", 90, updatedAt = 100L)
        val localSession = WorkoutSessionEntity("s-1", startedAt = 1000L, endedAt = 2000L, updatedAt = 2000L)
        val localLogOlder = SetLogEntity("l-1", "s-1", "ex-1", reps = 8, weight = 150.0, loggedAt = 1100L, updatedAt = 1100L)
        val localLogNewer = SetLogEntity("l-2", "s-1", "ex-1", reps = 8, weight = 155.0, loggedAt = 1200L, updatedAt = 5000L)

        val remoteLogUpdate = localLogOlder.copy(weight = 160.0, updatedAt = 3000L)
        val remoteLogStale = localLogNewer.copy(weight = 140.0, updatedAt = 1500L)
        val remoteDeletedLog = SetLogEntity("l-3", "s-1", "ex-1", reps = 10, weight = 135.0, loggedAt = 1300L, updatedAt = 4000L, deletedAt = 4000L)

        val plan = SyncMergeEngine.computeMerge(
            local = LocalDatabaseSnapshot(
                exercises = listOf(localEx),
                sessions = listOf(localSession),
                setLogs = listOf(localLogOlder, localLogNewer)
            ),
            remote = SyncEnvelope(
                deviceId = "tablet-1",
                deviceName = "Pixel Tablet",
                sentAt = 6000L,
                exercises = listOf(localEx),
                sessions = listOf(localSession),
                setLogs = listOf(remoteLogUpdate, remoteLogStale, remoteDeletedLog)
            ),
            mergeTimestamp = 6000L
        )

        val mergedById = plan.setLogsToUpsert.associateBy { it.id }
        assertEquals(160.0, mergedById["l-1"]!!.weight, 0.01)
        assertTrue("Stale remote log must not overwrite newer local log", "l-2" !in mergedById)
        assertNotNull("Tombstone deletion should propagate", mergedById["l-3"]?.deletedAt)
    }

    @Test
    fun computeMerge_deduplicatesCustomExercisesByNameAndRemapsSetLogs() {
        val localCustom = ExerciseEntity("ex-b-uuid", "Bulgarian Split Squat", "Legs", null, updatedAt = 1000L)
        val remoteCustom = ExerciseEntity("ex-a-uuid", " bulgarian split squat ", "Legs", 90, updatedAt = 1200L)

        val localSession = WorkoutSessionEntity("s-local", startedAt = 1000L, endedAt = 2000L, updatedAt = 2000L)
        val remoteSession = WorkoutSessionEntity("s-remote", startedAt = 3000L, endedAt = 4000L, updatedAt = 4000L)

        val localLog = SetLogEntity("l-local", "s-local", "ex-b-uuid", reps = 10, weight = 40.0, loggedAt = 1100L, updatedAt = 1100L)
        val remoteLog = SetLogEntity("l-remote", "s-remote", "ex-a-uuid", reps = 10, weight = 45.0, loggedAt = 3100L, updatedAt = 3100L)

        val plan = SyncMergeEngine.computeMerge(
            local = LocalDatabaseSnapshot(
                exercises = listOf(localCustom),
                sessions = listOf(localSession),
                setLogs = listOf(localLog)
            ),
            remote = SyncEnvelope(
                deviceId = "tablet-1",
                deviceName = "Pixel Tablet",
                sentAt = 5000L,
                exercises = listOf(remoteCustom),
                sessions = listOf(remoteSession),
                setLogs = listOf(remoteLog)
            ),
            mergeTimestamp = 5000L
        )

        // Canonical ID is lexicographically smaller ("ex-a-uuid")
        assertEquals("ex-a-uuid", plan.exerciseRemaps["ex-b-uuid"])

        val exercisesById = plan.exercisesToUpsert.associateBy { it.id }
        assertEquals(null, exercisesById["ex-a-uuid"]?.deletedAt)
        assertEquals(90, exercisesById["ex-a-uuid"]?.defaultRestSeconds)
        assertNotNull(exercisesById["ex-b-uuid"]?.deletedAt)

        // Both local and remote set logs should now reference the canonical exercise ID
        val logsById = plan.setLogsToUpsert.associateBy { it.id }
        assertEquals("ex-a-uuid", logsById["l-local"]?.exerciseId)
        assertEquals("ex-a-uuid", logsById["l-remote"]?.exerciseId)
    }
}
