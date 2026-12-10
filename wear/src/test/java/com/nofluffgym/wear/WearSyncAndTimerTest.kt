package com.nofluffgym.wear

import com.nofluffgym.wear.data.WearExerciseEntity
import com.nofluffgym.wear.data.WearSetLogEntity
import com.nofluffgym.wear.data.WearWorkoutSessionEntity
import com.nofluffgym.wear.sync.WearLocalSnapshot
import com.nofluffgym.wear.sync.WearSyncEnvelope
import com.nofluffgym.wear.sync.WearSyncMergeEngine
import com.nofluffgym.wear.timer.WearRestTimerManager
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WearSyncAndTimerTest {

    @Test
    fun wearTimer_preservesExerciseIdAndFiresHapticOnFinish() {
        var fakeElapsed = 5_000L
        var buzzed = 0
        val manager = WearRestTimerManager(
            scope = TestScope(StandardTestDispatcher()),
            onFinishedHaptic = { buzzed++ },
            elapsedRealtimeMs = { fakeElapsed },
            tickIntervalMs = 500L
        )

        manager.start(45, exerciseId = "ex-bench", exerciseName = "Bench Press")
        assertTrue(manager.state.value.isActive)
        assertEquals(45, manager.state.value.remainingSeconds)

        fakeElapsed += 15_000L
        manager.refreshNow()
        assertEquals(30, manager.state.value.remainingSeconds)

        manager.addSeconds(15)
        assertEquals(45, manager.state.value.remainingSeconds)

        fakeElapsed += 46_000L
        manager.refreshNow()
        assertFalse(manager.state.value.isActive)
        assertEquals(1, manager.state.value.finishedCounter)
        assertEquals("ex-bench", manager.state.value.exerciseId)
        assertEquals(1, buzzed)
    }

    @Test
    fun wearMergeEngine_mergesPhoneExercisesAndSessions() {
        val watchEx = WearExerciseEntity("ex-1", "Bench Press", "Chest", 90, updatedAt = 1L)
        val phoneCustomEx = WearExerciseEntity("ex-custom", "Cable Row", "Back", 60, updatedAt = 2000L)
        val phoneSession = WearWorkoutSessionEntity("s-phone", startedAt = 1000L, endedAt = 2000L, updatedAt = 2000L)
        val phoneLog = WearSetLogEntity("l-phone", "s-phone", "ex-custom", reps = 12, weight = 100.0, loggedAt = 1500L, updatedAt = 1500L)

        val plan = WearSyncMergeEngine.computeMerge(
            local = WearLocalSnapshot(
                exercises = listOf(watchEx),
                sessions = emptyList(),
                setLogs = emptyList()
            ),
            remote = WearSyncEnvelope(
                deviceId = "phone-1",
                deviceName = "Galaxy S23",
                sentAt = 3000L,
                exercises = listOf(watchEx, phoneCustomEx),
                sessions = listOf(phoneSession),
                setLogs = listOf(phoneLog)
            )
        )

        assertEquals(1, plan.exercisesToUpsert.size)
        assertEquals("Cable Row", plan.exercisesToUpsert.first().name)
        assertEquals(1, plan.sessionsToUpsert.size)
        assertEquals(1, plan.setLogsToUpsert.size)
    }
}
