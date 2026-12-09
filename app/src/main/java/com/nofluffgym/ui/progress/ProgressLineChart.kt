package com.nofluffgym.ui.progress

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.nofluffgym.data.preferences.WeightUnit
import com.nofluffgym.data.repository.ExerciseProgressPoint
import com.nofluffgym.data.repository.ProgressMetric
import com.nofluffgym.ui.components.Formatters
import kotlin.math.abs

@Composable
fun ProgressLineChart(
    points: List<ExerciseProgressPoint>,
    metric: ProgressMetric,
    weightUnit: WeightUnit,
    modifier: Modifier = Modifier
) {
    if (points.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(180.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Log sets for this exercise to chart your progress over time.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    var selectedIndex by remember(points, metric) { mutableIntStateOf(points.lastIndex) }
    val safeIndex = selectedIndex.coerceIn(0, points.lastIndex)
    val selectedPoint = points[safeIndex]

    val values = points.map { it.valueFor(metric) }
    val rawMin = values.min()
    val rawMax = values.max()
    val pad = ((rawMax - rawMin) * 0.25).coerceAtLeast(if (metric == ProgressMetric.MAX_REPS) 2.0 else 5.0)
    val minVal = (rawMin - pad).coerceAtLeast(0.0)
    val maxVal = rawMax + pad
    val span = (maxVal - minVal).coerceAtLeast(1.0)

    val lineColor = MaterialTheme.colorScheme.primary
    val surfaceColor = MaterialTheme.colorScheme.surface
    val gridColor = MaterialTheme.colorScheme.outline

    val unitSuffix = when (metric) {
        ProgressMetric.MAX_REPS -> "reps"
        else -> weightUnit.label
    }

    Column(modifier = modifier.fillMaxWidth()) {
        // Selected point tooltip bar
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.align(Alignment.End)
        ) {
            Text(
                text = "${Formatters.shortDate(selectedPoint.timestamp)} · ${Formatters.weight(selectedPoint.valueFor(metric))} $unitSuffix",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
            )
        }

        Spacer(Modifier.height(8.dp))

        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            // Y-axis labels
            Column(
                modifier = Modifier.height(165.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(Formatters.weight(maxVal), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(Formatters.weight((maxVal + minVal) / 2.0), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(Formatters.weight(minVal), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            // Canvas Plot
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(165.dp)
                    .padding(start = 10.dp, end = 6.dp)
                    .pointerInput(points) {
                        detectTapGestures { offset ->
                            if (points.size == 1) {
                                selectedIndex = 0
                            } else {
                                val stepX = size.width.toFloat() / (points.size - 1)
                                var nearest = 0
                                var minDist = Float.MAX_VALUE
                                for (i in points.indices) {
                                    val d = abs(offset.x - i * stepX)
                                    if (d < minDist) {
                                        minDist = d
                                        nearest = i
                                    }
                                }
                                selectedIndex = nearest
                            }
                        }
                    }
            ) {
                val topPad = 12.dp.toPx()
                val bottomPad = 12.dp.toPx()
                val plotHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)

                // Horizontal dashed gridlines
                listOf(0f, 0.5f, 1f).forEach { frac ->
                    val y = topPad + plotHeight * frac
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = dashEffect
                    )
                }

                val coords = points.mapIndexed { idx, pt ->
                    val x = if (points.size == 1) {
                        size.width / 2f
                    } else {
                        size.width * (idx.toFloat() / (points.size - 1).toFloat())
                    }
                    val normY = ((pt.valueFor(metric) - minVal) / span).toFloat().coerceIn(0f, 1f)
                    val y = topPad + plotHeight * (1f - normY)
                    Offset(x, y)
                }

                if (coords.size > 1) {
                    val areaPath = Path().apply {
                        moveTo(coords.first().x, topPad + plotHeight)
                        coords.forEach { lineTo(it.x, it.y) }
                        lineTo(coords.last().x, topPad + plotHeight)
                        close()
                    }
                    drawPath(
                        path = areaPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(lineColor.copy(alpha = 0.28f), lineColor.copy(alpha = 0.0f)),
                            startY = topPad,
                            endY = topPad + plotHeight
                        )
                    )

                    val linePath = Path().apply {
                        moveTo(coords.first().x, coords.first().y)
                        coords.drop(1).forEach { lineTo(it.x, it.y) }
                    }
                    drawPath(
                        path = linePath,
                        color = lineColor,
                        style = Stroke(
                            width = 3.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }

                coords.forEachIndexed { idx, offset ->
                    val isSelected = idx == safeIndex
                    drawCircle(
                        color = surfaceColor,
                        radius = if (isSelected) 7.5.dp.toPx() else 5.dp.toPx(),
                        center = offset
                    )
                    drawCircle(
                        color = lineColor,
                        radius = if (isSelected) 5.5.dp.toPx() else 3.5.dp.toPx(),
                        center = offset
                    )
                }
            }
        }

        // X-axis date labels (first, middle, last to prevent crowding)
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 36.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                Formatters.shortDate(points.first().timestamp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (points.size >= 3) {
                Text(
                    Formatters.shortDate(points[points.size / 2].timestamp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (points.size >= 2) {
                Text(
                    Formatters.shortDate(points.last().timestamp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
