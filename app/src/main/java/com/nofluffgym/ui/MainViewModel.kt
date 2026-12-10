package com.nofluffgym.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nofluffgym.AppContainer
import com.nofluffgym.data.local.entity.ExerciseEntity
import com.nofluffgym.data.local.entity.SyncPeerEntity
import com.nofluffgym.data.preferences.UserPreferences
import com.nofluffgym.data.preferences.WeightUnit
import com.nofluffgym.data.repository.AddExerciseResult
import com.nofluffgym.data.repository.ExerciseListItem
import com.nofluffgym.data.repository.ExerciseProgressSummary
import com.nofluffgym.data.repository.GroupedWorkoutSession
import com.nofluffgym.data.repository.GymAnalytics
import com.nofluffgym.data.repository.ProgressMetric
import com.nofluffgym.data.repository.ProgressRange
import com.nofluffgym.sync.DiscoveredPeer
import com.nofluffgym.sync.SyncUiState
import com.nofluffgym.timer.RestTimerState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class AppTab(val label: String) {
    ACTIVITY("Activity"),
    EXERCISES("Exercises"),
    PROGRESS("Progress")
}

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(private val container: AppContainer) : ViewModel() {

    private val repository = container.repository
    private val preferencesStore = container.preferencesStore
    val restTimerManager = container.restTimerManager
    val nearbySyncManager = container.nearbySyncManager
    val phoneWearableSyncManager = container.phoneWearableSyncManager

    private val _selectedTab = MutableStateFlow(AppTab.ACTIVITY)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _muscleFilter = MutableStateFlow("All")
    val muscleFilter: StateFlow<String> = _muscleFilter.asStateFlow()

    private val _selectedSessionId = MutableStateFlow<String?>(null)
    val selectedSessionId: StateFlow<String?> = _selectedSessionId.asStateFlow()

    private val _selectedExerciseId = MutableStateFlow<String?>(null)
    val selectedExerciseId: StateFlow<String?> = _selectedExerciseId.asStateFlow()

    private val _autoOpenLogSheet = MutableStateFlow(false)
    val autoOpenLogSheet: StateFlow<Boolean> = _autoOpenLogSheet.asStateFlow()

    private val _progressExerciseId = MutableStateFlow<String?>(null)
    val progressExerciseId: StateFlow<String?> = _progressExerciseId.asStateFlow()

    private val _progressMetric = MutableStateFlow(ProgressMetric.MAX_WEIGHT)
    val progressMetric: StateFlow<ProgressMetric> = _progressMetric.asStateFlow()

    private val _progressRange = MutableStateFlow(ProgressRange.THREE_MONTHS)
    val progressRange: StateFlow<ProgressRange> = _progressRange.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    val preferences: StateFlow<UserPreferences> = preferencesStore.preferencesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = UserPreferences()
    )

    val groupedSessions: StateFlow<List<GroupedWorkoutSession>> = repository.groupedSessionsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    val activeSession: StateFlow<GroupedWorkoutSession?> = groupedSessions
        .combine(repository.activeSessionFlow) { grouped, active ->
            active?.let { act -> grouped.find { it.session.id == act.id } }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null
        )

    /** 1-second ticker that only runs while a workout is active. */
    val activeWorkoutElapsedSec: StateFlow<Long> = repository.activeSessionFlow
        .flatMapLatest { active ->
            if (active == null) {
                flowOf(0L)
            } else {
                flow {
                    while (true) {
                        val elapsed = ((System.currentTimeMillis() - active.startedAt) / 1000L).coerceAtLeast(0L)
                        emit(elapsed)
                        delay(1_000L)
                    }
                }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = 0L
        )

    val exerciseListItems: StateFlow<List<ExerciseListItem>> = repository.exerciseListItemsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    val filteredExercises: StateFlow<List<ExerciseListItem>> = combine(
        exerciseListItems,
        searchQuery,
        muscleFilter
    ) { items, query, muscle ->
        val q = query.trim()
        items.filter { item ->
            (muscle == "All" || item.exercise.muscleGroup.equals(muscle, ignoreCase = true)) &&
                (q.isEmpty() || item.exercise.name.contains(q, ignoreCase = true))
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    val progressSummary: StateFlow<ExerciseProgressSummary?> = combine(
        progressExerciseId,
        exerciseListItems,
        progressRange
    ) { chosenId, items, range ->
        val effectiveId = chosenId
            ?: items.firstOrNull { it.sessionCount > 0 }?.exercise?.id
            ?: items.firstOrNull()?.exercise?.id
        effectiveId to range
    }.flatMapLatest { (exId, range) ->
        if (exId == null) flowOf(null) else repository.observeExerciseProgress(exId, range)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = null
    )

    val timerState: StateFlow<RestTimerState> = restTimerManager.state
    val syncUiState: StateFlow<SyncUiState> = nearbySyncManager.uiState
    val watchSyncStatus: StateFlow<String> = phoneWearableSyncManager.watchStatus
    val syncPeers: StateFlow<List<SyncPeerEntity>> = repository.syncPeersFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    private var lastHandledTimerFinish = restTimerManager.state.value.finishedCounter

    init {
        viewModelScope.launch {
            restTimerManager.state.collect { state ->
                if (state.finishedCounter > lastHandledTimerFinish) {
                    lastHandledTimerFinish = state.finishedCounter
                    if (state.exerciseId.isNotBlank()) {
                        _selectedExerciseId.value = state.exerciseId
                        _selectedTab.value = AppTab.EXERCISES
                        _autoOpenLogSheet.value = true
                    }
                    val suffix = state.exerciseName.takeIf { it.isNotBlank() }?.let { " — $it ready!" } ?: ""
                    _messages.tryEmit("Rest timer complete$suffix")
                }
            }
        }
    }

    fun consumeAutoOpenLogSheet() {
        _autoOpenLogSheet.value = false
    }

    fun openLogExerciseFromSession() {
        val lastExerciseId = activeSession.value?.lastLoggedExerciseId
        if (lastExerciseId != null) {
            _selectedExerciseId.value = lastExerciseId
            _autoOpenLogSheet.value = true
        } else {
            _autoOpenLogSheet.value = false
        }
        _selectedTab.value = AppTab.EXERCISES
    }

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setMuscleFilter(muscle: String) {
        _muscleFilter.value = muscle
    }

    fun selectSession(sessionId: String) {
        _selectedSessionId.value = sessionId
    }

    fun selectExercise(exerciseId: String?) {
        _selectedExerciseId.value = exerciseId
    }

    fun selectProgressExercise(exerciseId: String) {
        _progressExerciseId.value = exerciseId
    }

    fun selectProgressMetric(metric: ProgressMetric) {
        _progressMetric.value = metric
    }

    fun selectProgressRange(range: ProgressRange) {
        _progressRange.value = range
    }

    fun startWorkout(navigateToExercises: Boolean = true) {
        viewModelScope.launch {
            val session = repository.startWorkout()
            _selectedSessionId.value = session.id
            if (navigateToExercises) {
                _selectedTab.value = AppTab.EXERCISES
            }
            _messages.tryEmit("Workout started — pick an exercise to log.")
        }
    }

    fun stopWorkout(discardIfEmpty: Boolean) {
        viewModelScope.launch {
            val stopped = repository.stopWorkout(discardIfEmpty = discardIfEmpty)
            restTimerManager.cancel()
            if (stopped != null) {
                if (stopped.deletedAt != null) {
                    _messages.tryEmit("Empty workout discarded.")
                } else {
                    _selectedSessionId.value = stopped.id
                    _messages.tryEmit("Workout saved to Activity history.")
                }
            }
            _selectedTab.value = AppTab.ACTIVITY
        }
    }

    fun logSet(
        exercise: ExerciseEntity,
        reps: Int,
        weight: Double,
        startTimer: Boolean,
        timerSeconds: Int
    ) {
        viewModelScope.launch {
            val effectiveTimer = if (startTimer && timerSeconds > 0) timerSeconds else null
            repository.logSet(
                exerciseId = exercise.id,
                reps = reps,
                weight = weight,
                restTimerSeconds = effectiveTimer
            )
            if (effectiveTimer != null) {
                restTimerManager.start(
                    seconds = effectiveTimer,
                    exerciseName = exercise.name,
                    exerciseId = exercise.id
                )
            }
            val unit = preferences.value.weightUnit.label
            val wText = if (weight % 1.0 == 0.0) weight.toInt().toString() else weight.toString()
            _messages.tryEmit("Logged ${exercise.name}: $reps × $wText $unit")
        }
    }

    fun addCustomExercise(
        name: String,
        muscleGroup: String,
        defaultRestSeconds: Int?,
        onCreated: (ExerciseEntity) -> Unit = {}
    ) {
        viewModelScope.launch {
            when (val res = repository.addCustomExercise(name, muscleGroup, defaultRestSeconds)) {
                is AddExerciseResult.Created -> {
                    _searchQuery.value = ""
                    _muscleFilter.value = "All"
                    _selectedExerciseId.value = res.exercise.id
                    _messages.tryEmit("Added \"${res.exercise.name}\"")
                    onCreated(res.exercise)
                }
                is AddExerciseResult.Duplicate -> {
                    _messages.tryEmit("\"${res.existing.name}\" already exists")
                }
                is AddExerciseResult.Invalid -> {
                    _messages.tryEmit(res.message)
                }
            }
        }
    }

    fun deleteSet(setId: String) {
        viewModelScope.launch {
            repository.deleteSet(setId)
            _messages.tryEmit("Set removed")
        }
    }

    fun deleteSession(sessionId: String) {
        viewModelScope.launch {
            repository.deleteSession(sessionId)
            if (_selectedSessionId.value == sessionId) {
                _selectedSessionId.value = null
            }
            _messages.tryEmit("Workout session deleted")
        }
    }

    fun updateWeightUnit(unit: WeightUnit) {
        viewModelScope.launch { preferencesStore.setWeightUnit(unit) }
    }

    fun updateDefaultRestSeconds(seconds: Int) {
        viewModelScope.launch { preferencesStore.setDefaultRestSeconds(seconds) }
    }

    fun updateDeviceName(name: String) {
        viewModelScope.launch { preferencesStore.setDeviceName(name) }
    }

    fun startNearbySync() = nearbySyncManager.startNearbySession()
    fun stopNearbySync() = nearbySyncManager.stopNearbySession()
    fun connectToPeer(peer: DiscoveredPeer) = nearbySyncManager.connectToPeer(peer)
    fun acceptSyncConnection() = nearbySyncManager.acceptPendingConnection()
    fun rejectSyncConnection() = nearbySyncManager.rejectPendingConnection()
    fun syncWithConnectedWatch() = phoneWearableSyncManager.syncWithConnectedWatch()

    companion object {
        val MUSCLE_FILTER_OPTIONS: List<String> = listOf("All") + GymAnalytics.MUSCLE_GROUPS

        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return MainViewModel(container) as T
                }
            }
    }
}
