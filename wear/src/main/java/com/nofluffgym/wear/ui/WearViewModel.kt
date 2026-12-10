package com.nofluffgym.wear.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nofluffgym.wear.WearAppContainer
import com.nofluffgym.wear.data.WearExerciseEntity
import com.nofluffgym.wear.data.WearExerciseItem
import com.nofluffgym.wear.data.WearSessionSummary
import com.nofluffgym.wear.sync.WearSyncStatus
import com.nofluffgym.wear.timer.WearTimerState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class WearViewModel(private val container: WearAppContainer) : ViewModel() {

    private val repository = container.repository
    val timerManager = container.timerManager
    private val syncManager = container.syncManager

    val exercises: StateFlow<List<WearExerciseItem>> = repository.exercisesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    val sessions: StateFlow<List<WearSessionSummary>> = repository.sessionsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    val activeSession: StateFlow<WearSessionSummary?> = repository.activeSessionFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = null
    )

    val elapsedSeconds: StateFlow<Long> = activeSession.flatMapLatest { active ->
        if (active == null) {
            flowOf(0L)
        } else {
            flow {
                while (true) {
                    emit(((System.currentTimeMillis() - active.session.startedAt) / 1000L).coerceAtLeast(0L))
                    delay(1_000L)
                }
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = 0L
    )

    val timerState: StateFlow<WearTimerState> = timerManager.state
    val syncStatus: StateFlow<WearSyncStatus> = syncManager.status

    private val _reopenExerciseEvents = MutableSharedFlow<String>(extraBufferCapacity = 2)
    val reopenExerciseEvents: SharedFlow<String> = _reopenExerciseEvents.asSharedFlow()

    private var lastHandledFinish = timerManager.state.value.finishedCounter

    init {
        viewModelScope.launch {
            timerManager.state.collect { st ->
                if (st.finishedCounter > lastHandledFinish) {
                    lastHandledFinish = st.finishedCounter
                    if (st.exerciseId.isNotBlank()) {
                        _reopenExerciseEvents.tryEmit(st.exerciseId)
                    }
                }
            }
        }
    }

    fun startWorkout(onStarted: () -> Unit = {}) {
        viewModelScope.launch {
            repository.startWorkout()
            onStarted()
        }
    }

    fun stopWorkout() {
        viewModelScope.launch {
            repository.stopWorkout()
            timerManager.cancel()
            syncManager.syncWithPhone()
        }
    }

    fun logSet(
        exercise: WearExerciseEntity,
        reps: Int,
        weight: Double,
        timerSeconds: Int,
        onTimerStarted: () -> Unit,
        onLoggedWithoutTimer: () -> Unit
    ) {
        viewModelScope.launch {
            val restSec = timerSeconds.takeIf { it > 0 }
            repository.logSet(
                exerciseId = exercise.id,
                reps = reps,
                weight = weight,
                restTimerSeconds = restSec
            )
            syncManager.syncWithPhone()
            if (restSec != null) {
                timerManager.start(restSec, exercise.id, exercise.name)
                onTimerStarted()
            } else {
                onLoggedWithoutTimer()
            }
        }
    }

    fun syncWithPhone() = syncManager.syncWithPhone()

    companion object {
        fun factory(container: WearAppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return WearViewModel(container) as T
                }
            }
    }
}
