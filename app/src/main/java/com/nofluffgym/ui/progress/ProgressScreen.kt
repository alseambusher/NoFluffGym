package com.nofluffgym.ui.progress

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.nofluffgym.data.repository.ExerciseListItem
import com.nofluffgym.data.repository.ExerciseProgressSummary
import com.nofluffgym.data.repository.ProgressMetric
import com.nofluffgym.data.repository.ProgressRange
import com.nofluffgym.ui.components.Formatters

@Composable
fun ProgressScreen(
    exercises: List<ExerciseListItem>,
    summary: ExerciseProgressSummary?,
    selectedMetric: ProgressMetric,
    selectedRange: ProgressRange,
    weightUnit: WeightUnit,
    isExpanded: Boolean,
    onSelectExercise: (String) -> Unit,
    onSelectMetric: (ProgressMetric) -> Unit,
    onSelectRange: (ProgressRange) -> Unit,
    modifier: Modifier = Modifier
) {
    if (isExpanded) {
        // Tablet Landscape Two-Pane: Left = Exercise Selector List with PRs, Right = Wide Graph & Records
        Row(modifier = modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier
                    .width(330.dp)
                    .fillMaxHeight(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    Text(
                        text = "SELECT EXERCISE",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                items(exercises, key = { it.exercise.id }) { item ->
                    val isSelected = summary?.exercise?.id == item.exercise.id
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(
                            if (isSelected) 1.5.dp else 1.dp,
                            if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectExercise(item.exercise.id) }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.exercise.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${item.exercise.muscleGroup} · ${item.sessionCount} session${if (item.sessionCount == 1) "" else "s"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Text(
                                    text = item.prWeight?.let { "${Formatters.weight(it)} ${weightUnit.label}" } ?: "—",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            VerticalDivider(color = MaterialTheme.colorScheme.outline)

            ProgressDetailColumn(
                summary = summary,
                selectedMetric = selectedMetric,
                selectedRange = selectedRange,
                weightUnit = weightUnit,
                onSelectMetric = onSelectMetric,
                onSelectRange = onSelectRange,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                contentPadding = PaddingValues(20.dp)
            )
        }
    } else {
        // Compact Phone Layout: Exercise dropdown + chart + PRs
        var dropdownExpanded by remember { mutableStateOf(false) }

        LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { dropdownExpanded = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    "SELECTED EXERCISE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = summary?.exercise?.name ?: "Pick an exercise",
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                            Icon(Icons.Rounded.ArrowDropDown, contentDescription = "Choose exercise")
                        }
                    }

                    DropdownMenu(
                        expanded = dropdownExpanded,
                        onDismissRequest = { dropdownExpanded = false }
                    ) {
                        exercises.forEach { item ->
                            DropdownMenuItem(
                                text = {
                                    Text("${item.exercise.name} (${item.sessionCount} sessions)")
                                },
                                onClick = {
                                    onSelectExercise(item.exercise.id)
                                    dropdownExpanded = false
                                }
                            )
                        }
                    }
                }
            }

            item {
                MetricAndRangeControls(
                    selectedMetric = selectedMetric,
                    selectedRange = selectedRange,
                    onSelectMetric = onSelectMetric,
                    onSelectRange = onSelectRange
                )
            }

            item {
                if (summary != null) {
                    ProgressChartAndRecords(
                        summary = summary,
                        selectedMetric = selectedMetric,
                        weightUnit = weightUnit
                    )
                }
            }
        }
    }
}

@Composable
private fun ProgressDetailColumn(
    summary: ExerciseProgressSummary?,
    selectedMetric: ProgressMetric,
    selectedRange: ProgressRange,
    weightUnit: WeightUnit,
    onSelectMetric: (ProgressMetric) -> Unit,
    onSelectRange: (ProgressRange) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (summary == null) {
            item {
                Text(
                    "Select an exercise to inspect progress.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column {
                        Text(
                            text = "${summary.exercise.muscleGroup.uppercase()} PROGRESS",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(summary.exercise.name, style = MaterialTheme.typography.headlineMedium)
                    }
                    MetricAndRangeControls(
                        selectedMetric = selectedMetric,
                        selectedRange = selectedRange,
                        onSelectMetric = onSelectMetric,
                        onSelectRange = onSelectRange
                    )
                }
            }
            item {
                ProgressChartAndRecords(
                    summary = summary,
                    selectedMetric = selectedMetric,
                    weightUnit = weightUnit
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MetricAndRangeControls(
    selectedMetric: ProgressMetric,
    selectedRange: ProgressRange,
    onSelectMetric: (ProgressMetric) -> Unit,
    onSelectRange: (ProgressRange) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ProgressMetric.entries.forEach { metric ->
                FilterChip(
                    selected = selectedMetric == metric,
                    onClick = { onSelectMetric(metric) },
                    label = { Text(metric.label) }
                )
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ProgressRange.entries.forEach { range ->
                FilterChip(
                    selected = selectedRange == range,
                    onClick = { onSelectRange(range) },
                    label = { Text(range.label) }
                )
            }
        }
    }
}

@Composable
private fun ProgressChartAndRecords(
    summary: ExerciseProgressSummary,
    selectedMetric: ProgressMetric,
    weightUnit: WeightUnit
) {
    val unitSuffix = if (selectedMetric == ProgressMetric.MAX_REPS) "reps" else weightUnit.label
    val latest = summary.points.lastOrNull()?.valueFor(selectedMetric) ?: 0.0
    val first = summary.points.firstOrNull()?.valueFor(selectedMetric) ?: 0.0
    val delta = latest - first

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            "Latest ${selectedMetric.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "${Formatters.weight(latest)} $unitSuffix",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    if (summary.points.size >= 2) {
                        val sign = if (delta >= 0) "▲ +" else "▼ "
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "$sign${Formatters.weight(delta)} $unitSuffix",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                ProgressLineChart(
                    points = summary.points,
                    metric = selectedMetric,
                    weightUnit = weightUnit
                )
            }
        }

        // PR Cards
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PrBox("PR Weight", "${Formatters.weight(summary.prWeight)} ${weightUnit.label}", Modifier.weight(1f))
            PrBox("Est. 1RM", "${Formatters.weight(summary.bestEstimated1Rm)} ${weightUnit.label}", Modifier.weight(1f))
            PrBox("Best Vol", "${Formatters.volume(summary.bestSessionVolume)} ${weightUnit.label}", Modifier.weight(1f))
        }

        // Recent Sessions Table
        if (summary.points.isNotEmpty()) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("Recent Sessions", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    summary.points.reversed().take(6).forEachIndexed { idx, pt ->
                        if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(Formatters.shortDate(pt.timestamp), style = MaterialTheme.typography.labelLarge)
                            Text(
                                pt.sets.joinToString(", ") { "${it.reps}×${Formatters.weight(it.weight)}" },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 10.dp)
                            )
                            Text(
                                "${Formatters.weight(pt.maxWeight)} ${weightUnit.label}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PrBox(label: String, value: String, modifier: Modifier = Modifier) {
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
