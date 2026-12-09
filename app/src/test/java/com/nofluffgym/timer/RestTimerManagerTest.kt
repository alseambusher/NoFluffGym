package com.nofluffgym.timer

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RestTimerManagerTest {

    @Test
    fun timer_tracksMonotonicTimePauseAddAndFinish() {
        var fakeElapsed = 10_000L
        var fakeWall = 1_000_000L
        var finishedEvents = 0

        val bridge = object : TimerNotificationBridge {
            override fun onTimerStarted(exerciseName: String, durationSeconds: Int, endWallTimeMs: Long) = Unit
            override fun onTimerPaused(exerciseName: String, remainingSeconds: Int) = Unit
            override fun onTimerCancelled() = Unit
            override fun onTimerFinished(exerciseName: String) {
                finishedEvents++
            }
        }

        val scope = TestScope(StandardTestDispatcher())
        val manager = RestTimerManager(
            scope = scope,
            notificationBridge = bridge,
            elapsedRealtimeMs = { fakeElapsed },
            wallClockMs = { fakeWall },
            tickIntervalMs = 500L
        )

        manager.start(60, "Bench Press", exerciseId = "ex-bench")
        assertTrue(manager.state.value.isActive)
        assertEquals(60, manager.state.value.remainingSeconds)
        assertEquals("ex-bench", manager.state.value.exerciseId)

        // Advance 25 seconds
        fakeElapsed += 25_000L
        manager.refreshNow()
        assertEquals(35, manager.state.value.remainingSeconds)

        // Add +15 seconds -> 50 remaining
        manager.addSeconds(15)
        assertEquals(50, manager.state.value.remainingSeconds)

        // Pause -> advancing monotonic clock should NOT reduce remaining time
        manager.togglePause()
        assertTrue(manager.state.value.isPaused)
        fakeElapsed += 30_000L
        manager.refreshNow()
        assertEquals(50, manager.state.value.remainingSeconds)

        // Resume and run past end
        manager.togglePause()
        assertFalse(manager.state.value.isPaused)
        fakeElapsed += 51_000L
        manager.refreshNow()

        assertFalse(manager.state.value.isActive)
        assertEquals(0, manager.state.value.remainingSeconds)
        assertEquals(1, manager.state.value.finishedCounter)
        assertEquals("ex-bench", manager.state.value.exerciseId)
        assertEquals(1, finishedEvents)
    }
}
