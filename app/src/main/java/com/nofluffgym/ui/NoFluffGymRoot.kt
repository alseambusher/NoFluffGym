package com.nofluffgym.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nofluffgym.ui.activity.ActivityScreen
import com.nofluffgym.ui.components.ActiveWorkoutBar
import com.nofluffgym.ui.components.NearbySyncSheet
import com.nofluffgym.ui.components.RestTimerCard
import com.nofluffgym.ui.components.RestTimerCompactPill
import com.nofluffgym.ui.components.SettingsDialog
import com.nofluffgym.ui.components.StopWorkoutDialog
import com.nofluffgym.ui.exercises.ExercisesScreen
import com.nofluffgym.ui.progress.ProgressScreen

private fun AppTab.icon(): ImageVector = when (this) {
    AppTab.ACTIVITY -> Icons.Rounded.History
    AppTab.EXERCISES -> Icons.Rounded.FitnessCenter
    AppTab.PROGRESS -> Icons.AutoMirrored.Rounded.ShowChart
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoFluffGymRoot(
    viewModel: MainViewModel,
    widthSizeClass: WindowWidthSizeClass
) {
    val isExpanded = widthSizeClass != WindowWidthSizeClass.Compact

    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val groupedSessions by viewModel.groupedSessions.collectAsStateWithLifecycle()
    val activeSession by viewModel.activeSession.collectAsStateWithLifecycle()
    val elapsedSec by viewModel.activeWorkoutElapsedSec.collectAsStateWithLifecycle()
    val allExercises by viewModel.exerciseListItems.collectAsStateWithLifecycle()
    val filteredExercises by viewModel.filteredExercises.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val muscleFilter by viewModel.muscleFilter.collectAsStateWithLifecycle()
    val selectedSessionId by viewModel.selectedSessionId.collectAsStateWithLifecycle()
    val selectedExerciseId by viewModel.selectedExerciseId.collectAsStateWithLifecycle()
    val autoOpenLogSheet by viewModel.autoOpenLogSheet.collectAsStateWithLifecycle()
    val progressSummary by viewModel.progressSummary.collectAsStateWithLifecycle()
    val progressMetric by viewModel.progressMetric.collectAsStateWithLifecycle()
    val progressRange by viewModel.progressRange.collectAsStateWithLifecycle()
    val timerState by viewModel.timerState.collectAsStateWithLifecycle()
    val syncUiState by viewModel.syncUiState.collectAsStateWithLifecycle()
    val watchSyncStatus by viewModel.watchSyncStatus.collectAsStateWithLifecycle()
    val syncPeers by viewModel.syncPeers.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var showStopDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showSyncSheet by remember { mutableStateOf(false) }
    var createExerciseSignal by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    if (showStopDialog && activeSession != null) {
        StopWorkoutDialog(
            setCount = activeSession!!.totalSets,
            onConfirmSave = {
                showStopDialog = false
                viewModel.stopWorkout(discardIfEmpty = false)
            },
            onConfirmDiscard = {
                showStopDialog = false
                viewModel.stopWorkout(discardIfEmpty = true)
            },
            onDismiss = { showStopDialog = false }
        )
    }

    if (showSettingsDialog) {
        SettingsDialog(
            preferences = preferences,
            onWeightUnitChange = viewModel::updateWeightUnit,
            onDefaultRestChange = viewModel::updateDefaultRestSeconds,
            onDeviceNameChange = viewModel::updateDeviceName,
            onDismiss = { showSettingsDialog = false }
        )
    }

    if (showSyncSheet) {
        NearbySyncSheet(
            syncState = syncUiState,
            watchSyncStatus = watchSyncStatus,
            peers = syncPeers,
            onStartScan = viewModel::startNearbySync,
            onStopScan = viewModel::stopNearbySync,
            onConnectPeer = viewModel::connectToPeer,
            onAcceptAuth = viewModel::acceptSyncConnection,
            onRejectAuth = viewModel::rejectSyncConnection,
            onSyncWatch = viewModel::syncWithConnectedWatch,
            onDismiss = { showSyncSheet = false }
        )
    }

    val screenContent: @Composable (Modifier) -> Unit = { contentModifier ->
        when (selectedTab) {
            AppTab.ACTIVITY -> ActivityScreen(
                groupedSessions = groupedSessions,
                activeSession = activeSession,
                selectedSessionId = selectedSessionId,
                weightUnit = preferences.weightUnit,
                isExpanded = isExpanded,
                onStartWorkout = { viewModel.startWorkout(navigateToExercises = true) },
                onAddExerciseClick = viewModel::openLogExerciseFromSession,
                onSelectSession = viewModel::selectSession,
                onDeleteSet = viewModel::deleteSet,
                onDeleteSession = viewModel::deleteSession,
                modifier = contentModifier
            )
            AppTab.EXERCISES -> ExercisesScreen(
                allExercises = allExercises,
                filteredExercises = filteredExercises,
                activeSession = activeSession,
                searchQuery = searchQuery,
                muscleFilter = muscleFilter,
                selectedExerciseId = selectedExerciseId,
                preferences = preferences,
                isExpanded = isExpanded,
                openCreateSignal = createExerciseSignal,
                autoOpenLogSheet = autoOpenLogSheet,
                onConsumeAutoOpenLogSheet = viewModel::consumeAutoOpenLogSheet,
                onSearchChange = viewModel::setSearchQuery,
                onMuscleFilterChange = viewModel::setMuscleFilter,
                onSelectExercise = viewModel::selectExercise,
                onLogSet = viewModel::logSet,
                onAddExercise = viewModel::addCustomExercise,
                modifier = contentModifier
            )
            AppTab.PROGRESS -> ProgressScreen(
                exercises = allExercises,
                summary = progressSummary,
                selectedMetric = progressMetric,
                selectedRange = progressRange,
                weightUnit = preferences.weightUnit,
                isExpanded = isExpanded,
                onSelectExercise = viewModel::selectProgressExercise,
                onSelectMetric = viewModel::selectProgressMetric,
                onSelectRange = viewModel::selectProgressRange,
                modifier = contentModifier
            )
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (!isExpanded) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    AppTab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = selectedTab == tab,
                            onClick = { viewModel.selectTab(tab) },
                            icon = { Icon(tab.icon(), contentDescription = tab.label) },
                            label = { Text(tab.label) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        if (isExpanded) {
            // Tablet Landscape / Foldable Adaptive Layout: NavigationRail + Top Status Strip + Two-Pane Body
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface,
                    header = {
                        FloatingActionButton(
                            onClick = {
                                if (activeSession != null) {
                                    showStopDialog = true
                                } else {
                                    viewModel.startWorkout(navigateToExercises = true)
                                }
                            },
                            containerColor = if (activeSession != null) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ) {
                            Icon(
                                imageVector = if (activeSession != null) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                contentDescription = if (activeSession != null) "Stop workout" else "Start workout"
                            )
                        }
                    }
                ) {
                    AppTab.entries.forEach { tab ->
                        NavigationRailItem(
                            selected = selectedTab == tab,
                            onClick = { viewModel.selectTab(tab) },
                            icon = { Icon(tab.icon(), contentDescription = tab.label) },
                            label = { Text(tab.label) }
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = { showSyncSheet = true }) {
                        Icon(Icons.Rounded.Sync, contentDescription = "Nearby Wi-Fi Sync")
                    }
                    IconButton(onClick = { showSettingsDialog = true }) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Settings")
                    }
                }

                VerticalDivider(color = MaterialTheme.colorScheme.outline)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    Surface(color = MaterialTheme.colorScheme.surface) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(selectedTab.label, style = MaterialTheme.typography.titleLarge)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (timerState.isActive) {
                                    RestTimerCompactPill(
                                        timerState = timerState,
                                        onAdd15Sec = { viewModel.restTimerManager.addSeconds(15) },
                                        onTogglePause = { viewModel.restTimerManager.togglePause() },
                                        onCancel = { viewModel.restTimerManager.cancel() }
                                    )
                                }
                                if (activeSession != null) {
                                    ActiveWorkoutBar(
                                        elapsedSec = elapsedSec,
                                        setCount = activeSession!!.totalSets,
                                        onStopClick = { showStopDialog = true },
                                        modifier = Modifier.width(275.dp)
                                    )
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    Box(modifier = Modifier.weight(1f)) {
                        screenContent(Modifier.fillMaxSize())
                    }
                }
            }
        } else {
            // Compact Phone Layout
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                TopAppBar(
                    title = { Text(selectedTab.label, style = MaterialTheme.typography.titleLarge) },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    ),
                    actions = {
                        IconButton(onClick = { showSyncSheet = true }) {
                            Icon(Icons.Rounded.Sync, contentDescription = "Nearby Wi-Fi Sync")
                        }
                        IconButton(onClick = { showSettingsDialog = true }) {
                            Icon(Icons.Rounded.Settings, contentDescription = "Settings")
                        }
                    }
                )

                if (activeSession != null) {
                    ActiveWorkoutBar(
                        elapsedSec = elapsedSec,
                        setCount = activeSession!!.totalSets,
                        onStopClick = { showStopDialog = true },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }

                if (timerState.isActive) {
                    RestTimerCard(
                        timerState = timerState,
                        onAdd15Sec = { viewModel.restTimerManager.addSeconds(15) },
                        onTogglePause = { viewModel.restTimerManager.togglePause() },
                        onCancel = { viewModel.restTimerManager.cancel() },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }

                Box(modifier = Modifier.weight(1f)) {
                    screenContent(Modifier.fillMaxSize())
                }
            }
        }
    }
}
