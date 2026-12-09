package com.nofluffgym.ui.exercises

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.nofluffgym.data.local.entity.ExerciseEntity
import com.nofluffgym.data.local.entity.SetLogEntity
import com.nofluffgym.data.preferences.UserPreferences
import com.nofluffgym.data.repository.ExerciseListItem
import com.nofluffgym.data.repository.GroupedWorkoutSession
import com.nofluffgym.data.repository.GymAnalytics
import com.nofluffgym.ui.MainViewModel
import com.nofluffgym.ui.components.Formatters
import com.nofluffgym.ui.components.ValueStepperBox

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExercisesScreen(
    allExercises: List<ExerciseListItem>,
    filteredExercises: List<ExerciseListItem>,
    activeSession: GroupedWorkoutSession?,
    searchQuery: String,
    muscleFilter: String,
    selectedExerciseId: String?,
    preferences: UserPreferences,
    isExpanded: Boolean,
    openCreateSignal: Int,
    autoOpenLogSheet: Boolean,
    onConsumeAutoOpenLogSheet: () -> Unit,
    onSearchChange: (String) -> Unit,
    onMuscleFilterChange: (String) -> Unit,
    onSelectExercise: (String?) -> Unit,
    onLogSet: (exercise: ExerciseEntity, reps: Int, weight: Double, startTimer: Boolean, timerSeconds: Int) -> Unit,
    onAddExercise: (name: String, muscleGroup: String, defaultRestSeconds: Int?, onCreated: (ExerciseEntity) -> Unit) -> Unit,
    modifier: Modifier = Modifier
) {
    var showCreateForm by remember(openCreateSignal) { mutableStateOf(openCreateSignal > 0) }
    var createPrefillName by remember { mutableStateOf("") }
    var showPhoneLogSheet by remember { mutableStateOf(false) }

    val selectedItem = allExercises.find { it.exercise.id == selectedExerciseId }
        ?: filteredExercises.firstOrNull()
        ?: allExercises.firstOrNull()

    LaunchedEffect(autoOpenLogSheet, selectedExerciseId) {
        if (autoOpenLogSheet && selectedExerciseId != null) {
            showCreateForm = false
            if (!isExpanded) {
                showPhoneLogSheet = true
            }
            onConsumeAutoOpenLogSheet()
        }
    }

    val exactMatchExists = searchQuery.trim().let { q ->
        q.isNotEmpty() && allExercises.any { it.exercise.name.equals(q, ignoreCase = true) }
    }

    if (isExpanded) {
        // Tablet Landscape Two-Pane: Left = Exercise Catalog, Right = Inline Log Panel or New Exercise Form
        Row(modifier = modifier.fillMaxSize()) {
            ExerciseCatalogList(
                filteredExercises = filteredExercises,
                searchQuery = searchQuery,
                muscleFilter = muscleFilter,
                selectedExerciseId = if (showCreateForm) null else selectedItem?.exercise?.id,
                exactMatchExists = exactMatchExists,
                weightUnitLabel = preferences.weightUnit.label,
                showInlineCreateButton = true,
                onSearchChange = onSearchChange,
                onMuscleFilterChange = onMuscleFilterChange,
                onExerciseClick = { ex ->
                    showCreateForm = false
                    onSelectExercise(ex.id)
                },
                onOpenCreate = { prefill ->
                    createPrefillName = prefill
                    showCreateForm = true
                },
                modifier = Modifier
                    .width(345.dp)
                    .fillMaxHeight()
            )

            VerticalDivider(color = MaterialTheme.colorScheme.outline)

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp)
            ) {
                if (showCreateForm) {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        NewExerciseFormContent(
                            initialName = createPrefillName,
                            initialMuscle = muscleFilter.takeIf { it != "All" } ?: "Chest",
                            defaultRestSeconds = preferences.defaultRestSeconds,
                            onCancel = { showCreateForm = false },
                            onSave = { name, muscle, restSec, openLogAfter ->
                                onAddExercise(name, muscle, restSec) { created ->
                                    showCreateForm = false
                                    if (openLogAfter) onSelectExercise(created.id)
                                }
                            },
                            modifier = Modifier.padding(18.dp)
                        )
                    }
                } else if (selectedItem != null) {
                    val todaySets = activeSession
                        ?.exerciseGroups
                        ?.find { it.exerciseId == selectedItem.exercise.id }
                        ?.sets
                        .orEmpty()
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        LogSetFormContent(
                            item = selectedItem,
                            todaySets = todaySets,
                            hasActiveSession = activeSession != null,
                            preferences = preferences,
                            showCloseButton = false,
                            onClose = {},
                            onSubmit = { reps, weight, useTimer, timerSec ->
                                onLogSet(selectedItem.exercise, reps, weight, useTimer, timerSec)
                            },
                            modifier = Modifier.padding(18.dp)
                        )
                    }
                } else {
                    Text(
                        text = "Select an exercise on the left or create a new one.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    } else {
        // Compact Phone Layout: Full list + ModalBottomSheet for Log Set or New Exercise
        ExerciseCatalogList(
            filteredExercises = filteredExercises,
            searchQuery = searchQuery,
            muscleFilter = muscleFilter,
            selectedExerciseId = null,
            exactMatchExists = exactMatchExists,
            weightUnitLabel = preferences.weightUnit.label,
            showInlineCreateButton = true,
            onSearchChange = onSearchChange,
            onMuscleFilterChange = onMuscleFilterChange,
            onExerciseClick = { ex ->
                onSelectExercise(ex.id)
                showPhoneLogSheet = true
            },
            onOpenCreate = { prefill ->
                createPrefillName = prefill
                showCreateForm = true
            },
            modifier = modifier.fillMaxSize()
        )

        if (showPhoneLogSheet && selectedItem != null) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            val todaySets = activeSession
                ?.exerciseGroups
                ?.find { it.exerciseId == selectedItem.exercise.id }
                ?.sets
                .orEmpty()

            ModalBottomSheet(
                onDismissRequest = { showPhoneLogSheet = false },
                sheetState = sheetState,
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                LogSetFormContent(
                    item = selectedItem,
                    todaySets = todaySets,
                    hasActiveSession = activeSession != null,
                    preferences = preferences,
                    showCloseButton = true,
                    onClose = { showPhoneLogSheet = false },
                    onSubmit = { reps, weight, useTimer, timerSec ->
                        onLogSet(selectedItem.exercise, reps, weight, useTimer, timerSec)
                        showPhoneLogSheet = false
                    },
                    modifier = Modifier
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 28.dp)
                )
            }
        }

        if (showCreateForm) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { showCreateForm = false },
                sheetState = sheetState,
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                NewExerciseFormContent(
                    initialName = createPrefillName,
                    initialMuscle = muscleFilter.takeIf { it != "All" } ?: "Chest",
                    defaultRestSeconds = preferences.defaultRestSeconds,
                    onCancel = { showCreateForm = false },
                    onSave = { name, muscle, restSec, openLogAfter ->
                        onAddExercise(name, muscle, restSec) { created ->
                            showCreateForm = false
                            if (openLogAfter) {
                                onSelectExercise(created.id)
                                showPhoneLogSheet = true
                            }
                        }
                    },
                    modifier = Modifier
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 28.dp)
                )
            }
        }
    }
}

@Composable
private fun ExerciseCatalogList(
    filteredExercises: List<ExerciseListItem>,
    searchQuery: String,
    muscleFilter: String,
    selectedExerciseId: String?,
    exactMatchExists: Boolean,
    weightUnitLabel: String,
    showInlineCreateButton: Boolean,
    onSearchChange: (String) -> Unit,
    onMuscleFilterChange: (String) -> Unit,
    onExerciseClick: (ExerciseEntity) -> Unit,
    onOpenCreate: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("Search or add exercise…") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f)
            )
            if (showInlineCreateButton) {
                FilledTonalButton(
                    onClick = { onOpenCreate(searchQuery.trim()) },
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(2.dp))
                    Text("New")
                }
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(MainViewModel.MUSCLE_FILTER_OPTIONS) { muscle ->
                FilterChip(
                    selected = muscleFilter == muscle,
                    onClick = { onMuscleFilterChange(muscle) },
                    label = { Text(muscle) }
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filteredExercises, key = { it.exercise.id }) { item ->
                val isSelected = selectedExerciseId == item.exercise.id
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        if (isSelected) 1.5.dp else 1.dp,
                        if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onExerciseClick(item.exercise) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.exercise.name, style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(2.dp))
                            val subtitle = item.lastSet?.let { last ->
                                "${item.exercise.muscleGroup} · Last: ${last.reps} × ${Formatters.weight(last.weight)} $weightUnitLabel"
                            } ?: "${item.exercise.muscleGroup} · Tap to log first set"
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            item {
                val query = searchQuery.trim()
                if (query.isNotEmpty() && !exactMatchExists) {
                    Button(
                        onClick = { onOpenCreate(query) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Create \"$query\"")
                    }
                } else {
                    OutlinedButton(
                        onClick = { onOpenCreate("") },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add New Exercise")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LogSetFormContent(
    item: ExerciseListItem,
    todaySets: List<SetLogEntity>,
    hasActiveSession: Boolean,
    preferences: UserPreferences,
    showCloseButton: Boolean,
    onClose: () -> Unit,
    onSubmit: (reps: Int, weight: Double, startTimer: Boolean, timerSeconds: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val unit = preferences.weightUnit
    val defaultWeight = todaySets.lastOrNull()?.weight ?: item.lastSet?.weight ?: 0.0
    val defaultReps = todaySets.lastOrNull()?.reps ?: item.lastSet?.reps ?: 8
    val exerciseDefaultRest = item.exercise.defaultRestSeconds ?: preferences.defaultRestSeconds

    var weight by remember(item.exercise.id, todaySets.size) { mutableDoubleStateOf(defaultWeight) }
    var reps by remember(item.exercise.id, todaySets.size) { mutableIntStateOf(defaultReps) }
    var timerEnabled by remember(item.exercise.id) { mutableStateOf(exerciseDefaultRest > 0) }
    var timerSeconds by remember(item.exercise.id) { mutableIntStateOf(if (exerciseDefaultRest > 0) exerciseDefaultRest else 90) }
    var customTimerText by remember(item.exercise.id) { mutableStateOf("") }
    var showCustomTimer by remember(item.exercise.id) { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        onSubmit(reps, weight, timerEnabled, timerSeconds)
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.exercise.muscleGroup.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(item.exercise.name, style = MaterialTheme.typography.titleLarge)
                Text(
                    text = if (hasActiveSession) {
                        "Active workout · Set #${todaySets.size + 1}"
                    } else {
                        "No active workout — will auto-start when you add this set"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (showCloseButton) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            } else {
                item.lastSet?.let { last ->
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Text(
                            text = "Last: ${last.reps} × ${Formatters.weight(last.weight)} ${unit.label}",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        if (todaySets.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                todaySets.forEachIndexed { idx, set ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "${idx + 1}: ${set.reps} × ${Formatters.weight(set.weight)} ${unit.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ValueStepperBox(
                label = "Weight (${unit.label})",
                valueText = Formatters.weight(weight),
                subtitle = "Step ±${Formatters.weight(unit.stepLarge)} ${unit.label}",
                onDecrement = { weight = (weight - unit.stepLarge).coerceAtLeast(0.0) },
                onIncrement = { weight += unit.stepLarge },
                modifier = Modifier.weight(1f)
            )
            ValueStepperBox(
                label = "Count (Reps)",
                valueText = reps.toString(),
                subtitle = "Step ±1 rep",
                onDecrement = { reps = (reps - 1).coerceAtLeast(1) },
                onIncrement = { reps += 1 },
                modifier = Modifier.weight(1f)
            )
        }

        // Fine weight micro-adjust pills
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(-unit.stepSmall, unit.stepSmall, 10.0, 25.0).forEach { delta ->
                val prefix = if (delta > 0) "+" else ""
                FilterChip(
                    selected = false,
                    onClick = { weight = (weight + delta).coerceAtLeast(0.0) },
                    label = { Text("$prefix${Formatters.weight(delta)} ${unit.label}") }
                )
            }
        }

        // Rest Timer Option
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Timer, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Start Rest Timer", style = MaterialTheme.typography.labelLarge)
                    }
                    Switch(checked = timerEnabled, onCheckedChange = { timerEnabled = it })
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(30, 60, 90, 120).forEach { sec ->
                        FilterChip(
                            selected = timerEnabled && !showCustomTimer && timerSeconds == sec,
                            onClick = {
                                timerEnabled = true
                                showCustomTimer = false
                                timerSeconds = sec
                            },
                            label = { Text("${sec}s") }
                        )
                    }
                    FilterChip(
                        selected = timerEnabled && showCustomTimer,
                        onClick = {
                            timerEnabled = true
                            showCustomTimer = true
                            customTimerText = timerSeconds.toString()
                        },
                        label = { Text("Custom") }
                    )
                }

                if (timerEnabled && showCustomTimer) {
                    OutlinedTextField(
                        value = customTimerText,
                        onValueChange = { raw ->
                            val digits = raw.filter { it.isDigit() }.take(4)
                            customTimerText = digits
                            digits.toIntOrNull()?.takeIf { it > 0 }?.let { timerSeconds = it }
                        },
                        label = { Text("Rest seconds") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        Button(
            onClick = {
                if (timerEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    onSubmit(reps, weight, timerEnabled, timerSeconds)
                }
            },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
        ) {
            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = if (timerEnabled && timerSeconds > 0) {
                    "Add Log & Start ${Formatters.mmSs(timerSeconds.toLong())} Timer"
                } else {
                    "Add Log"
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NewExerciseFormContent(
    initialName: String,
    initialMuscle: String,
    defaultRestSeconds: Int,
    onCancel: () -> Unit,
    onSave: (name: String, muscleGroup: String, restSeconds: Int?, openLogAfter: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    var selectedMuscle by remember(initialMuscle) { mutableStateOf(initialMuscle) }
    var restSeconds by remember(defaultRestSeconds) { mutableIntStateOf(defaultRestSeconds) }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("New Exercise", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Saved to your catalog, progress tracker & Nearby sync",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onCancel) {
                Icon(Icons.Rounded.Close, contentDescription = "Close")
            }
        }

        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Exercise Name") },
            placeholder = { Text("e.g. Bulgarian Split Squat") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )

        Column {
            Text(
                "MUSCLE GROUP",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                GymAnalytics.MUSCLE_GROUPS.forEach { muscle ->
                    FilterChip(
                        selected = selectedMuscle == muscle,
                        onClick = { selectedMuscle = muscle },
                        label = { Text(muscle) }
                    )
                }
            }
        }

        Column {
            Text(
                "DEFAULT REST TIMER (OPTIONAL)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0, 30, 60, 90, 120).forEach { sec ->
                    FilterChip(
                        selected = restSeconds == sec,
                        onClick = { restSeconds = sec },
                        label = { Text(if (sec == 0) "Off" else "${sec}s") }
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = { onSave(name, selectedMuscle, restSeconds.takeIf { it > 0 }, false) },
                enabled = name.isNotBlank(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
            ) {
                Text("Save")
            }
            Button(
                onClick = { onSave(name, selectedMuscle, restSeconds.takeIf { it > 0 }, true) },
                enabled = name.isNotBlank(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1.35f)
                    .height(48.dp)
            ) {
                Text("Save & Log →")
            }
        }
    }
}
