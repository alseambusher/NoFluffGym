package com.nofluffgym.wear.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.CompactChip
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.PositionIndicator
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material.Text
import androidx.wear.compose.material.TimeText
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import com.nofluffgym.wear.data.WearExerciseItem
import com.nofluffgym.wear.data.WearSessionSummary
import com.nofluffgym.wear.sync.WearSyncStatus
import com.nofluffgym.wear.timer.WearTimerState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private object WearRoutes {
    const val HOME = "home"
    const val EXERCISES = "exercises"
    const val LOG_SET = "log/{exerciseId}"
    const val TIMER = "timer"
    const val HISTORY = "history"

    fun logSet(exerciseId: String) = "log/$exerciseId"
}

private fun formatMmSs(totalSec: Long): String {
    val safe = totalSec.coerceAtLeast(0L)
    val h = safe / 3600
    val m = (safe % 3600) / 60
    val s = safe % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

private fun formatWeight(w: Double): String =
    if (w % 1.0 == 0.0) w.toInt().toString() else "%.1f".format(Locale.getDefault(), w)

@Composable
fun NoFluffWearRoot(viewModel: WearViewModel) {
    val navController = rememberSwipeDismissableNavController()

    val exercises by viewModel.exercises.collectAsStateWithLifecycle()
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val activeSession by viewModel.activeSession.collectAsStateWithLifecycle()
    val elapsedSec by viewModel.elapsedSeconds.collectAsStateWithLifecycle()
    val timerState by viewModel.timerState.collectAsStateWithLifecycle()
    val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()

    // Automatically reopen previous exercise when the rest timer finishes!
    LaunchedEffect(Unit) {
        viewModel.reopenExerciseEvents.collect { exerciseId ->
            navController.navigate(WearRoutes.logSet(exerciseId)) {
                popUpTo(WearRoutes.HOME) { inclusive = false }
                launchSingleTop = true
            }
        }
    }

    Scaffold(
        timeText = { TimeText() }
    ) {
        SwipeDismissableNavHost(
            navController = navController,
            startDestination = WearRoutes.HOME
        ) {
            composable(WearRoutes.HOME) {
                WearHomeScreen(
                    activeSession = activeSession,
                    elapsedSec = elapsedSec,
                    timerState = timerState,
                    syncStatus = syncStatus,
                    onStartWorkout = {
                        viewModel.startWorkout {
                            navController.navigate(WearRoutes.EXERCISES)
                        }
                    },
                    onOpenLogNext = {
                        val lastId = activeSession?.lastExerciseId
                        if (lastId != null) {
                            navController.navigate(WearRoutes.logSet(lastId))
                        } else {
                            navController.navigate(WearRoutes.EXERCISES)
                        }
                    },
                    onOpenExercises = { navController.navigate(WearRoutes.EXERCISES) },
                    onOpenTimer = { navController.navigate(WearRoutes.TIMER) },
                    onStopWorkout = { viewModel.stopWorkout() },
                    onOpenHistory = { navController.navigate(WearRoutes.HISTORY) },
                    onSyncPhone = { viewModel.syncWithPhone() }
                )
            }

            composable(WearRoutes.EXERCISES) {
                WearExercisesScreen(
                    exercises = exercises,
                    lastSessionExerciseId = activeSession?.lastExerciseId,
                    onSelectExercise = { exId ->
                        navController.navigate(WearRoutes.logSet(exId))
                    }
                )
            }

            composable(WearRoutes.LOG_SET) { backStackEntry ->
                val exId = backStackEntry.arguments?.getString("exerciseId").orEmpty()
                val item = exercises.find { it.exercise.id == exId }
                if (item != null) {
                    val todaySets = activeSession?.sets?.filter { it.exerciseId == exId }.orEmpty()
                    WearLogSetScreen(
                        item = item,
                        todaySetCount = todaySets.size,
                        lastLoggedWeight = todaySets.lastOrNull()?.weight ?: item.lastSet?.weight ?: 45.0,
                        lastLoggedReps = todaySets.lastOrNull()?.reps ?: item.lastSet?.reps ?: 8,
                        onSubmit = { reps, weight, timerSec ->
                            viewModel.logSet(
                                exercise = item.exercise,
                                reps = reps,
                                weight = weight,
                                timerSeconds = timerSec,
                                onTimerStarted = {
                                    navController.navigate(WearRoutes.TIMER) {
                                        launchSingleTop = true
                                    }
                                },
                                onLoggedWithoutTimer = {
                                    navController.popBackStack(WearRoutes.HOME, inclusive = false)
                                }
                            )
                        }
                    )
                }
            }

            composable(WearRoutes.TIMER) {
                WearRestTimerScreen(
                    timerState = timerState,
                    onAdd15Sec = { viewModel.timerManager.addSeconds(15) },
                    onTogglePause = { viewModel.timerManager.togglePause() },
                    onSkip = {
                        viewModel.timerManager.cancel()
                        navController.popBackStack()
                    }
                )
            }

            composable(WearRoutes.HISTORY) {
                WearHistoryScreen(sessions = sessions)
            }
        }
    }
}

@Composable
private fun WearHomeScreen(
    activeSession: WearSessionSummary?,
    elapsedSec: Long,
    timerState: WearTimerState,
    syncStatus: WearSyncStatus,
    onStartWorkout: () -> Unit,
    onOpenLogNext: () -> Unit,
    onOpenExercises: () -> Unit,
    onOpenTimer: () -> Unit,
    onStopWorkout: () -> Unit,
    onOpenHistory: () -> Unit,
    onSyncPhone: () -> Unit
) {
    val listState = rememberScalingLazyListState()

    Scaffold(
        positionIndicator = { PositionIndicator(scalingLazyListState = listState) }
    ) {
        ScalingLazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            state = listState,
            contentPadding = PaddingValues(top = 26.dp, bottom = 32.dp, start = 12.dp, end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (activeSession != null) formatMmSs(elapsedSec) else "NoFluffGym",
                        color = WearMint,
                        fontSize = if (activeSession != null) 24.sp else 16.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = if (activeSession != null) {
                            "Active · ${activeSession.totalSets} set${if (activeSession.totalSets == 1) "" else "s"}"
                        } else {
                            syncStatus.label
                        },
                        color = WearMuted,
                        fontSize = 11.sp
                    )
                }
            }

            if (timerState.isActive) {
                item {
                    Chip(
                        onClick = onOpenTimer,
                        label = {
                            Text(
                                text = "Rest ${formatMmSs(timerState.remainingSeconds.toLong())}",
                                maxLines = 1
                            )
                        },
                        secondaryLabel = { Text(timerState.exerciseName, maxLines = 1) },
                        icon = { Icon(Icons.Rounded.Timer, contentDescription = null) },
                        colors = ChipDefaults.secondaryChipColors(
                            backgroundColor = Color(0xFF1E3A5F),
                            contentColor = WearSky
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (activeSession == null) {
                item {
                    Chip(
                        onClick = onStartWorkout,
                        label = { Text("Start Workout", fontWeight = FontWeight.Bold) },
                        icon = { Icon(Icons.Rounded.PlayArrow, contentDescription = null) },
                        colors = ChipDefaults.primaryChipColors(
                            backgroundColor = WearMint,
                            contentColor = WearOnMint
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            } else {
                item {
                    val nextLabel = activeSession.lastExerciseName?.let { "Log $it" } ?: "Log Exercise"
                    Chip(
                        onClick = onOpenLogNext,
                        label = { Text(nextLabel, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold) },
                        icon = { Icon(Icons.Rounded.PlayArrow, contentDescription = null) },
                        colors = ChipDefaults.primaryChipColors(
                            backgroundColor = WearMint,
                            contentColor = WearOnMint
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    Chip(
                        onClick = onOpenExercises,
                        label = { Text("All Exercises") },
                        icon = { Icon(Icons.Rounded.FitnessCenter, contentDescription = null) },
                        colors = ChipDefaults.secondaryChipColors(backgroundColor = WearSurface),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    Chip(
                        onClick = onStopWorkout,
                        label = { Text("Stop Workout", fontWeight = FontWeight.Bold) },
                        icon = { Icon(Icons.Rounded.Stop, contentDescription = null) },
                        colors = ChipDefaults.secondaryChipColors(
                            backgroundColor = WearDangerContainer,
                            contentColor = WearDangerText
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            item {
                Chip(
                    onClick = onOpenHistory,
                    label = { Text("Activity History") },
                    icon = { Icon(Icons.Rounded.History, contentDescription = null) },
                    colors = ChipDefaults.secondaryChipColors(backgroundColor = WearSurface),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                CompactChip(
                    onClick = onSyncPhone,
                    label = { Text(syncStatus.label, fontSize = 11.sp) },
                    icon = { Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(15.dp)) },
                    colors = ChipDefaults.secondaryChipColors(
                        backgroundColor = WearMintContainer,
                        contentColor = WearOnMintContainer
                    )
                )
            }
        }
    }
}

@Composable
private fun WearExercisesScreen(
    exercises: List<WearExerciseItem>,
    lastSessionExerciseId: String?,
    onSelectExercise: (String) -> Unit
) {
    val listState = rememberScalingLazyListState()
    val ordered = remember(exercises, lastSessionExerciseId) {
        if (lastSessionExerciseId == null) {
            exercises
        } else {
            val pinned = exercises.filter { it.exercise.id == lastSessionExerciseId }
            val rest = exercises.filterNot { it.exercise.id == lastSessionExerciseId }
            pinned + rest
        }
    }

    Scaffold(
        positionIndicator = { PositionIndicator(scalingLazyListState = listState) }
    ) {
        ScalingLazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            state = listState,
            contentPadding = PaddingValues(top = 26.dp, bottom = 32.dp, start = 12.dp, end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            item {
                Text(
                    text = "Exercises",
                    color = WearMint,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(bottom = 2.dp)
                )
            }
            items(ordered, key = { it.exercise.id }) { item ->
                val isPinned = item.exercise.id == lastSessionExerciseId
                Chip(
                    onClick = { onSelectExercise(item.exercise.id) },
                    label = {
                        Text(
                            text = if (isPinned) "★ ${item.exercise.name}" else item.exercise.name,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    secondaryLabel = {
                        val sub = item.lastSet?.let { "${it.reps} × ${formatWeight(it.weight)} lb" }
                            ?: item.exercise.muscleGroup
                        Text(sub, maxLines = 1, color = if (isPinned) WearOnMintContainer else WearMuted)
                    },
                    colors = ChipDefaults.secondaryChipColors(
                        backgroundColor = if (isPinned) WearMintContainer else WearSurface,
                        contentColor = if (isPinned) WearOnMintContainer else Color.White
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun WearLogSetScreen(
    item: WearExerciseItem,
    todaySetCount: Int,
    lastLoggedWeight: Double,
    lastLoggedReps: Int,
    onSubmit: (reps: Int, weight: Double, timerSeconds: Int) -> Unit
) {
    val timerPresets = listOf(0, 30, 60, 90, 120)
    val initialTimer = item.exercise.defaultRestSeconds?.takeIf { it in timerPresets } ?: 90

    var weight by remember(item.exercise.id, todaySetCount) { mutableDoubleStateOf(lastLoggedWeight) }
    var reps by remember(item.exercise.id, todaySetCount) { mutableIntStateOf(lastLoggedReps) }
    var timerSec by remember(item.exercise.id) { mutableIntStateOf(initialTimer) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(top = 24.dp, bottom = 14.dp, start = 14.dp, end = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = item.exercise.name,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = Color.White
            )
            Text(
                text = "Set #${todaySetCount + 1}",
                fontSize = 10.sp,
                color = WearMuted
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            WearStepperRow(
                valueLabel = "${formatWeight(weight)} lb",
                onDecrement = { weight = (weight - 5.0).coerceAtLeast(0.0) },
                onIncrement = { weight += 5.0 }
            )
            WearStepperRow(
                valueLabel = "$reps reps",
                onDecrement = { reps = (reps - 1).coerceAtLeast(1) },
                onIncrement = { reps += 1 }
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(0.84f),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Tap to cycle rest timer preset: Off -> 30s -> 60s -> 90s -> 120s
            Box(
                modifier = Modifier
                    .weight(0.85f)
                    .clip(RoundedCornerShape(999.dp))
                    .background(WearSurfaceHigh)
                    .clickable {
                        val nextIdx = (timerPresets.indexOf(timerSec) + 1) % timerPresets.size
                        timerSec = timerPresets[nextIdx]
                    }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (timerSec == 0) "Off" else "${timerSec}s",
                    color = WearSky,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Box(
                modifier = Modifier
                    .weight(1.35f)
                    .clip(RoundedCornerShape(999.dp))
                    .background(WearMint)
                    .clickable { onSubmit(reps, weight, timerSec) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Check, contentDescription = null, tint = WearOnMint, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("Log Set", color = WearOnMint, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

@Composable
private fun WearStepperRow(
    valueLabel: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(999.dp))
            .background(WearSurface)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(WearSurfaceHigh)
                .clickable(onClick = onDecrement),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Remove, contentDescription = "Decrease", tint = Color.White, modifier = Modifier.size(16.dp))
        }
        Text(
            text = valueLabel,
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color.White
        )
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(WearSurfaceHigh)
                .clickable(onClick = onIncrement),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Increase", tint = Color.White, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun WearRestTimerScreen(
    timerState: WearTimerState,
    onAdd15Sec: () -> Unit,
    onTogglePause: () -> Unit,
    onSkip: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        // Full-circle progress arc along the round watch rim
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(6.dp)
        ) {
            val stroke = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round)
            drawArc(
                color = WearSky.copy(alpha = 0.2f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                style = stroke
            )
            drawArc(
                color = WearMint,
                startAngle = -90f,
                sweepAngle = 360f * timerState.progress,
                useCenter = false,
                style = stroke
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Spacer(Modifier.height(2.dp))

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "REST · ${timerState.exerciseName.uppercase()}",
                    color = WearSky,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = formatMmSs(timerState.remainingSeconds.toLong()),
                    color = Color.White,
                    fontSize = 36.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = if (timerState.isPaused) "Paused" else "Auto-opens next set",
                    color = WearMuted,
                    fontSize = 10.sp
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(WearSurfaceHigh)
                        .clickable(onClick = onAdd15Sec)
                        .padding(horizontal = 10.dp, vertical = 7.dp)
                ) {
                    Text("+15s", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(WearSurfaceHigh)
                        .clickable(onClick = onTogglePause),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (timerState.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                        contentDescription = "Pause or resume",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(WearDangerContainer)
                        .clickable(onClick = onSkip)
                        .padding(horizontal = 10.dp, vertical = 7.dp)
                ) {
                    Text("Skip", color = WearDangerText, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun WearHistoryScreen(sessions: List<WearSessionSummary>) {
    val listState = rememberScalingLazyListState()
    val dateFmt = remember { SimpleDateFormat("MMM d · h:mm a", Locale.getDefault()) }

    Scaffold(
        positionIndicator = { PositionIndicator(scalingLazyListState = listState) }
    ) {
        ScalingLazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            state = listState,
            contentPadding = PaddingValues(top = 26.dp, bottom = 32.dp, start = 12.dp, end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            item {
                Text(
                    text = "Activity (${sessions.size})",
                    color = WearMint,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
            }
            if (sessions.isEmpty()) {
                item {
                    Text(
                        text = "No sessions yet.\nStart a workout on Home!",
                        color = WearMuted,
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            } else {
                items(sessions, key = { it.session.id }) { summary ->
                    val mins = (summary.durationMillis / 60_000L).coerceAtLeast(1L)
                    Chip(
                        onClick = {},
                        label = {
                            Text(
                                text = if (summary.isLive) "Live Session" else dateFmt.format(Date(summary.session.startedAt)),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        secondaryLabel = {
                            Text(
                                text = "${summary.totalSets} sets · ${if (summary.isLive) "In progress" else "${mins}m"}",
                                color = WearMuted
                            )
                        },
                        colors = ChipDefaults.secondaryChipColors(
                            backgroundColor = if (summary.isLive) WearMintContainer else WearSurface
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}
