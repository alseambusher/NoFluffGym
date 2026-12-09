package com.nofluffgym.ui.activity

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nofluffgym.data.preferences.WeightUnit
import com.nofluffgym.data.repository.GroupedWorkoutSession
import com.nofluffgym.ui.components.Formatters

@Composable
fun ActivityScreen(
    groupedSessions: List<GroupedWorkoutSession>,
    activeSession: GroupedWorkoutSession?,
    selectedSessionId: String?,
    weightUnit: WeightUnit,
    isExpanded: Boolean,
    onStartWorkout: () -> Unit,
    onAddExerciseClick: () -> Unit,
    onSelectSession: (String) -> Unit,
    onDeleteSet: (String) -> Unit,
    onDeleteSession: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var pendingDeleteSessionId by remember { mutableStateOf<String?>(null) }

    pendingDeleteSessionId?.let { idToDelete ->
        AlertDialog(
            onDismissRequest = { pendingDeleteSessionId = null },
            title = { Text("Delete Session?") },
            text = { Text("This removes the workout group and all sets logged during it.") },
            confirmButton = {
                Button(onClick = {
                    onDeleteSession(idToDelete)
                    pendingDeleteSessionId = null
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteSessionId = null }) { Text("Cancel") }
            }
        )
    }

    if (isExpanded) {
        val selected = groupedSessions.find { it.session.id == selectedSessionId }
            ?: activeSession
            ?: groupedSessions.firstOrNull()

        Row(modifier = modifier.fillMaxSize()) {
            // Left Pane: Start CTA + Session List
            LazyColumn(
                modifier = Modifier
                    .width(340.dp)
                    .fillMaxHeight(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (activeSession == null) {
                    item {
                        StartWorkoutButton(onClick = onStartWorkout)
                    }
                }
                item {
                    Text(
                        text = "WORKOUT HISTORY (${groupedSessions.size})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                if (groupedSessions.isEmpty()) {
                    item { EmptyHistoryHint() }
                } else {
                    items(groupedSessions, key = { it.session.id }) { item ->
                        val isSelected = selected?.session?.id == item.session.id
                        SessionSummaryRowCard(
                            grouped = item,
                            weightUnit = weightUnit,
                            isSelected = isSelected,
                            onClick = { onSelectSession(item.session.id) }
                        )
                    }
                }
            }

            VerticalDivider(color = MaterialTheme.colorScheme.outline)

            // Right Pane: Detailed Session View
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                if (selected != null) {
                    SessionDetailPane(
                        grouped = selected,
                        weightUnit = weightUnit,
                        onAddExerciseClick = onAddExerciseClick,
                        onDeleteSet = onDeleteSet,
                        onRequestDeleteSession = { pendingDeleteSessionId = selected.session.id }
                    )
                } else {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "Start your first workout to see grouped session details here.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    } else {
        // Compact Phone Layout: Expandable cards
        var expandedIds by remember { mutableStateOf(setOf<String>()) }
        val firstCompletedId = groupedSessions.firstOrNull { !it.isLive }?.session?.id

        LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (activeSession == null) {
                item {
                    StartWorkoutButton(onClick = onStartWorkout)
                }
            } else {
                item(key = "live-${activeSession.session.id}") {
                    ExpandableSessionCard(
                        grouped = activeSession,
                        weightUnit = weightUnit,
                        expanded = true,
                        onToggleExpand = {},
                        onAddExerciseClick = onAddExerciseClick,
                        onDeleteSet = onDeleteSet,
                        onRequestDeleteSession = { pendingDeleteSessionId = activeSession.session.id }
                    )
                }
            }

            val completed = groupedSessions.filterNot { it.isLive }
            item {
                Text(
                    text = "WORKOUT HISTORY (${completed.size} SESSION${if (completed.size == 1) "" else "S"})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            if (completed.isEmpty() && activeSession == null) {
                item { EmptyHistoryHint() }
            } else {
                items(completed, key = { it.session.id }) { session ->
                    val isExpandedCard = session.session.id in expandedIds ||
                        (expandedIds.isEmpty() && session.session.id == firstCompletedId)
                    ExpandableSessionCard(
                        grouped = session,
                        weightUnit = weightUnit,
                        expanded = isExpandedCard,
                        onToggleExpand = {
                            expandedIds = if (isExpandedCard) {
                                expandedIds - session.session.id
                            } else {
                                expandedIds + session.session.id
                            }
                        },
                        onAddExerciseClick = onAddExerciseClick,
                        onDeleteSet = onDeleteSet,
                        onRequestDeleteSession = { pendingDeleteSessionId = session.session.id }
                    )
                }
            }
        }
    }
}

@Composable
private fun StartWorkoutButton(onClick: () -> Unit) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
    ) {
        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text("Start Workout", style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun EmptyHistoryHint() {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("No workouts logged yet", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                "Tap Start Workout, pick an exercise, and add your sets. Every Start → Stop cycle will be grouped here.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SessionSummaryRowCard(
    grouped: GroupedWorkoutSession,
    weightUnit: WeightUnit,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainer
        ),
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (grouped.isLive) "Current Live Session" else Formatters.sessionDateRange(grouped.session.startedAt, grouped.session.endedAt),
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "${grouped.exerciseGroups.size} exercises · ${grouped.totalSets} sets · ${Formatters.volume(grouped.totalVolume)} ${weightUnit.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(8.dp))
            SessionDurationBadge(grouped)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExpandableSessionCard(
    grouped: GroupedWorkoutSession,
    weightUnit: WeightUnit,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onAddExerciseClick: () -> Unit,
    onDeleteSet: (String) -> Unit,
    onRequestDeleteSession: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(
            1.dp,
            if (grouped.isLive) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outline
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !grouped.isLive, onClick = onToggleExpand),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (grouped.isLive) "Current Session" else Formatters.sessionDateRange(grouped.session.startedAt, grouped.session.endedAt),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${grouped.exerciseGroups.size} exercises · ${grouped.totalSets} sets · ${Formatters.volume(grouped.totalVolume)} ${weightUnit.label} vol",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SessionDurationBadge(grouped)
                    if (!grouped.isLive) {
                        Icon(
                            imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (expanded) "Collapse" else "Expand",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 4.dp)
                        )
                    }
                }
            }

            if (expanded) {
                if (grouped.exerciseGroups.isEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "No sets logged in this session yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    grouped.exerciseGroups.forEach { group ->
                        Spacer(Modifier.height(10.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(group.exerciseName, style = MaterialTheme.typography.labelLarge)
                            Text(
                                "${group.sets.size} set${if (group.sets.size == 1) "" else "s"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            group.sets.forEach { set ->
                                SetChip(
                                    text = "${set.reps} × ${Formatters.weight(set.weight)} ${weightUnit.label}",
                                    isLive = grouped.isLive,
                                    onDelete = { onDeleteSet(set.id) }
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (grouped.isLive) {
                        OutlinedButton(onClick = onAddExerciseClick, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Log Exercise")
                        }
                    } else {
                        Spacer(Modifier.width(1.dp))
                        TextButton(onClick = onRequestDeleteSession) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Delete Session", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SessionDetailPane(
    grouped: GroupedWorkoutSession,
    weightUnit: WeightUnit,
    onAddExerciseClick: () -> Unit,
    onDeleteSet: (String) -> Unit,
    onRequestDeleteSession: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (grouped.isLive) "ACTIVE WORKOUT" else "COMPLETED SESSION",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (grouped.isLive) "Current Session" else Formatters.sessionDateRange(grouped.session.startedAt, grouped.session.endedAt),
                        style = MaterialTheme.typography.headlineMedium
                    )
                }
                if (grouped.isLive) {
                    Button(onClick = onAddExerciseClick) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Log Exercise")
                    }
                } else {
                    IconButton(onClick = onRequestDeleteSession) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete session",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatTile("Duration", if (grouped.isLive) "Live" else Formatters.durationShort(grouped.durationMillis), Modifier.weight(1f))
                StatTile("Exercises", grouped.exerciseGroups.size.toString(), Modifier.weight(1f))
                StatTile("Total Sets", grouped.totalSets.toString(), Modifier.weight(1f))
                StatTile("Volume", "${Formatters.volume(grouped.totalVolume)} ${weightUnit.label}", Modifier.weight(1f))
            }
        }

        if (grouped.exerciseGroups.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No sets logged yet. Switch to Exercises to log your first set.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(20.dp)
                    )
                }
            }
        } else {
            items(grouped.exerciseGroups, key = { it.exerciseId }) { group ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(group.exerciseName, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${group.sets.size} set${if (group.sets.size == 1) "" else "s"} · ${Formatters.volume(group.totalVolume)} ${weightUnit.label}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            group.sets.forEachIndexed { index, set ->
                                SetChip(
                                    text = "Set ${index + 1}: ${set.reps} × ${Formatters.weight(set.weight)} ${weightUnit.label}",
                                    isLive = grouped.isLive,
                                    onDelete = { onDeleteSet(set.id) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
        }
    }
}

@Composable
private fun SessionDurationBadge(grouped: GroupedWorkoutSession) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (grouped.isLive) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Text(
            text = if (grouped.isLive) "Live" else Formatters.durationShort(grouped.durationMillis),
            style = MaterialTheme.typography.labelSmall,
            color = if (grouped.isLive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun SetChip(text: String, isLive: Boolean, onDelete: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (isLive) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = if (isLive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
            )
            IconButton(onClick = onDelete, modifier = Modifier.size(22.dp)) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = "Remove set",
                    modifier = Modifier.size(13.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
