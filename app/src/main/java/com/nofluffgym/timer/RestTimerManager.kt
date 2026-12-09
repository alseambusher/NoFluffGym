package com.nofluffgym.timer

import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.ceil

data class RestTimerState(
    val isActive: Boolean = false,
    val isPaused: Boolean = false,
    val exerciseId: String = "",
    val exerciseName: String = "",
    val totalSeconds: Int = 0,
    val remainingSeconds: Int = 0,
    val targetEndWallTimeMs: Long = 0L,
    val finishedCounter: Int = 0
) {
    val progressFraction: Float
        get() = if (totalSeconds <= 0) 0f else (remainingSeconds.toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f)
}

interface TimerNotificationBridge {
    fun onTimerStarted(exerciseName: String, durationSeconds: Int, endWallTimeMs: Long)
    fun onTimerPaused(exerciseName: String, remainingSeconds: Int)
    fun onTimerCancelled()
    fun onTimerFinished(exerciseName: String)
}

object NoOpTimerNotificationBridge : TimerNotificationBridge {
    override fun onTimerStarted(exerciseName: String, durationSeconds: Int, endWallTimeMs: Long) = Unit
    override fun onTimerPaused(exerciseName: String, remainingSeconds: Int) = Unit
    override fun onTimerCancelled() = Unit
    override fun onTimerFinished(exerciseName: String) = Unit
}

class RestTimerManager(
    private val scope: CoroutineScope,
    private val notificationBridge: TimerNotificationBridge = NoOpTimerNotificationBridge,
    private val elapsedRealtimeMs: () -> Long = { SystemClock.elapsedRealtime() },
    private val wallClockMs: () -> Long = { System.currentTimeMillis() },
    private val tickIntervalMs: Long = 250L
) {
    private val _state = MutableStateFlow(RestTimerState())
    val state: StateFlow<RestTimerState> = _state.asStateFlow()

    private var tickerJob: Job? = null
    private var targetEndElapsedMs: Long = 0L
    private var pausedRemainingMs: Long = 0L

    fun start(seconds: Int, exerciseName: String, exerciseId: String = "") {
        if (seconds <= 0) return
        tickerJob?.cancel()
        val durationMs = seconds * 1000L
        targetEndElapsedMs = elapsedRealtimeMs() + durationMs
        val endWallMs = wallClockMs() + durationMs
        pausedRemainingMs = 0L

        _state.value = _state.value.copy(
            isActive = true,
            isPaused = false,
            exerciseId = exerciseId,
            exerciseName = exerciseName,
            totalSeconds = seconds,
            remainingSeconds = seconds,
            targetEndWallTimeMs = endWallMs
        )
        notificationBridge.onTimerStarted(exerciseName, seconds, endWallMs)
        launchTicker()
    }

    fun addSeconds(deltaSeconds: Int) {
        val current = _state.value
        if (!current.isActive || deltaSeconds == 0) return
        val deltaMs = deltaSeconds * 1000L
        if (current.isPaused) {
            pausedRemainingMs = (pausedRemainingMs + deltaMs).coerceAtLeast(1000L)
            val newRemain = ceil(pausedRemainingMs / 1000.0).toInt()
            val newTotal = maxOf(current.totalSeconds, newRemain)
            _state.value = current.copy(totalSeconds = newTotal, remainingSeconds = newRemain)
            notificationBridge.onTimerPaused(current.exerciseName, newRemain)
        } else {
            val now = elapsedRealtimeMs()
            targetEndElapsedMs = maxOf(now + 1000L, targetEndElapsedMs + deltaMs)
            val remainMs = (targetEndElapsedMs - now).coerceAtLeast(0L)
            val newRemain = ceil(remainMs / 1000.0).toInt()
            val newTotal = maxOf(current.totalSeconds, newRemain)
            val endWallMs = wallClockMs() + remainMs
            _state.value = current.copy(
                totalSeconds = newTotal,
                remainingSeconds = newRemain,
                targetEndWallTimeMs = endWallMs
            )
            notificationBridge.onTimerStarted(current.exerciseName, newRemain, endWallMs)
        }
    }

    fun togglePause() {
        val current = _state.value
        if (!current.isActive) return
        if (!current.isPaused) {
            tickerJob?.cancel()
            pausedRemainingMs = (targetEndElapsedMs - elapsedRealtimeMs()).coerceAtLeast(0L)
            val remainSec = ceil(pausedRemainingMs / 1000.0).toInt()
            _state.value = current.copy(isPaused = true, remainingSeconds = remainSec)
            notificationBridge.onTimerPaused(current.exerciseName, remainSec)
        } else {
            targetEndElapsedMs = elapsedRealtimeMs() + pausedRemainingMs
            val endWallMs = wallClockMs() + pausedRemainingMs
            val remainSec = ceil(pausedRemainingMs / 1000.0).toInt()
            _state.value = current.copy(
                isPaused = false,
                remainingSeconds = remainSec,
                targetEndWallTimeMs = endWallMs
            )
            notificationBridge.onTimerStarted(current.exerciseName, remainSec, endWallMs)
            launchTicker()
        }
    }

    fun cancel() {
        tickerJob?.cancel()
        tickerJob = null
        targetEndElapsedMs = 0L
        pausedRemainingMs = 0L
        _state.value = _state.value.copy(
            isActive = false,
            isPaused = false,
            remainingSeconds = 0,
            totalSeconds = 0,
            targetEndWallTimeMs = 0L
        )
        notificationBridge.onTimerCancelled()
    }

    /** Exposed for deterministic JVM tests and lifecycle resync. */
    fun refreshNow() {
        val current = _state.value
        if (!current.isActive || current.isPaused) return
        val remainMs = targetEndElapsedMs - elapsedRealtimeMs()
        if (remainMs <= 0L) {
            tickerJob?.cancel()
            tickerJob = null
            val finishedEx = current.exerciseName
            _state.value = current.copy(
                isActive = false,
                isPaused = false,
                remainingSeconds = 0,
                targetEndWallTimeMs = 0L,
                finishedCounter = current.finishedCounter + 1
            )
            notificationBridge.onTimerFinished(finishedEx)
        } else {
            val remainSec = ceil(remainMs / 1000.0).toInt()
            if (remainSec != current.remainingSeconds) {
                _state.value = current.copy(remainingSeconds = remainSec)
            }
        }
    }

    private fun launchTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive && _state.value.isActive && !_state.value.isPaused) {
                refreshNow()
                if (!_state.value.isActive) break
                delay(tickIntervalMs)
            }
        }
    }
}
