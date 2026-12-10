package com.nofluffgym.wear.timer

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.ceil

data class WearTimerState(
    val isActive: Boolean = false,
    val isPaused: Boolean = false,
    val exerciseId: String = "",
    val exerciseName: String = "",
    val totalSeconds: Int = 0,
    val remainingSeconds: Int = 0,
    val finishedCounter: Int = 0
) {
    val progress: Float
        get() = if (totalSeconds <= 0) 0f else (remainingSeconds.toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f)
}

class WearRestTimerManager(
    private val scope: CoroutineScope,
    private val onFinishedHaptic: () -> Unit = {},
    private val elapsedRealtimeMs: () -> Long = { SystemClock.elapsedRealtime() },
    private val tickIntervalMs: Long = 250L
) {
    private val _state = MutableStateFlow(WearTimerState())
    val state: StateFlow<WearTimerState> = _state.asStateFlow()

    private var tickerJob: Job? = null
    private var targetEndElapsedMs: Long = 0L
    private var pausedRemainingMs: Long = 0L

    fun start(seconds: Int, exerciseId: String, exerciseName: String) {
        if (seconds <= 0) return
        tickerJob?.cancel()
        targetEndElapsedMs = elapsedRealtimeMs() + seconds * 1000L
        pausedRemainingMs = 0L
        _state.value = _state.value.copy(
            isActive = true,
            isPaused = false,
            exerciseId = exerciseId,
            exerciseName = exerciseName,
            totalSeconds = seconds,
            remainingSeconds = seconds
        )
        launchTicker()
    }

    fun addSeconds(deltaSeconds: Int) {
        val current = _state.value
        if (!current.isActive || deltaSeconds == 0) return
        val deltaMs = deltaSeconds * 1000L
        if (current.isPaused) {
            pausedRemainingMs = (pausedRemainingMs + deltaMs).coerceAtLeast(1000L)
            val newRemain = ceil(pausedRemainingMs / 1000.0).toInt()
            _state.value = current.copy(
                totalSeconds = maxOf(current.totalSeconds, newRemain),
                remainingSeconds = newRemain
            )
        } else {
            val now = elapsedRealtimeMs()
            targetEndElapsedMs = maxOf(now + 1000L, targetEndElapsedMs + deltaMs)
            val newRemain = ceil((targetEndElapsedMs - now) / 1000.0).toInt()
            _state.value = current.copy(
                totalSeconds = maxOf(current.totalSeconds, newRemain),
                remainingSeconds = newRemain
            )
        }
    }

    fun togglePause() {
        val current = _state.value
        if (!current.isActive) return
        if (!current.isPaused) {
            tickerJob?.cancel()
            pausedRemainingMs = (targetEndElapsedMs - elapsedRealtimeMs()).coerceAtLeast(0L)
            _state.value = current.copy(
                isPaused = true,
                remainingSeconds = ceil(pausedRemainingMs / 1000.0).toInt()
            )
        } else {
            targetEndElapsedMs = elapsedRealtimeMs() + pausedRemainingMs
            _state.value = current.copy(isPaused = false)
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
            totalSeconds = 0
        )
    }

    fun refreshNow() {
        val current = _state.value
        if (!current.isActive || current.isPaused) return
        val remainMs = targetEndElapsedMs - elapsedRealtimeMs()
        if (remainMs <= 0L) {
            tickerJob?.cancel()
            tickerJob = null
            _state.value = current.copy(
                isActive = false,
                isPaused = false,
                remainingSeconds = 0,
                finishedCounter = current.finishedCounter + 1
            )
            onFinishedHaptic()
        } else {
            val sec = ceil(remainMs / 1000.0).toInt()
            if (sec != current.remainingSeconds) {
                _state.value = current.copy(remainingSeconds = sec)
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

    companion object {
        fun wristVibrate(context: Context): () -> Unit = {
            try {
                val pattern = longArrayOf(0, 220, 110, 260, 110, 260)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val vm = context.getSystemService(VibratorManager::class.java)
                    vm?.defaultVibrator?.vibrate(VibrationEffect.createWaveform(pattern, -1))
                } else {
                    @Suppress("DEPRECATION")
                    val v = context.getSystemService(Vibrator::class.java)
                    v?.vibrate(VibrationEffect.createWaveform(pattern, -1))
                }
            } catch (_: Exception) {
                // Ignore vibration failures on emulators without vibrator
            }
        }
    }
}
