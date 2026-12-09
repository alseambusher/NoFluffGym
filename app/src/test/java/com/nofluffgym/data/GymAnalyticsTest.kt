package com.nofluffgym.data

import com.nofluffgym.data.local.entity.ExerciseEntity
import com.nofluffgym.data.local.entity.SetLogEntity
import com.nofluffgym.data.local.entity.WorkoutSessionEntity
import com.nofluffgym.data.repository.GymAnalytics
import com.nofluffgym.data.repository.ProgressMetric
import com.nofluffgym.data.repository.ProgressRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GymAnalyticsTest {

    private val bench = ExerciseEntity("ex-bench", "Bench Press", "Chest", 90, 1L)
    private val squat = ExerciseEntity("ex-squat", "Back Squat", "Legs", 120, 1L)

    @Test
    fun estimateOneRepMax_usesEpleyFormula() {
        assertEquals(0.0, GymAnalytics.estimateOneRepMax(0.0, 10), 0.01)
        assertEquals(200.0, GymAnalytics.estimateOneRepMax(200.0, 1), 0.01)
        // 150 * (1 + 10/30) = 200.0
        assertEquals(200.0, GymAnalytics.estimateOneRepMax(150.0, 10), 0.01)
    }

    @Test
    fun buildGroupedSessions_groupsByStartStopAndExerciseOrder() {
        val s1 = WorkoutSessionEntity("s1", startedAt = 1000L, endedAt = 3600_000L, updatedAt = 3600_000L)
        val s2 = WorkoutSessionEntity("s2", startedAt = 5000_000L, endedAt = null, updatedAt = 5000_000L)

        val logs = listOf(
            SetLogEntity("l1", "s1", bench.id, reps = 10, weight = 135.0, loggedAt = 1100L, updatedAt = 1100L),
            SetLogEntity("l2", "s1", squat.id, reps = 5, weight = 225.0, loggedAt = 1200L, updatedAt = 1200L),
            SetLogEntity("l3", "s1", bench.id, reps = 8, weight = 155.0, loggedAt = 1300L, updatedAt = 1300L),
            SetLogEntity("l4", "s2", bench.id, reps = 8, weight = 160.0, loggedAt = 5001_000L, updatedAt = 5001_000L)
        )

        val grouped = GymAnalytics.buildGroupedSessions(
            sessions = listOf(s2, s1),
            logs = logs,
            exercisesById = mapOf(bench.id to bench, squat.id to squat)
        )

        assertEquals(2, grouped.size)
        assertTrue(grouped[0].isLive)
        assertEquals(1, grouped[0].totalSets)

        val completed = grouped[1]
        assertFalse(completed.isLive)
        assertEquals(3, completed.totalSets)
        assertEquals(2, completed.exerciseGroups.size)
        assertEquals("Bench Press", completed.exerciseGroups[0].exerciseName)
        assertEquals(2, completed.exerciseGroups[0].sets.size)
        assertEquals("Back Squat", completed.exerciseGroups[1].exerciseName)
        // Most recently logged set in s1 was l3 (bench at t=1300), even though squat was logged in between
        assertEquals(bench.id, completed.lastLoggedExerciseId)
        // Volume: 10*135 + 8*155 + 5*225 = 1350 + 1240 + 1125 = 3715
        assertEquals(3715.0, completed.totalVolume, 0.01)

        val emptySession = GymAnalytics.buildGroupedSessions(
            sessions = listOf(WorkoutSessionEntity("s-empty", startedAt = 10L, endedAt = null, updatedAt = 10L)),
            logs = emptyList(),
            exercisesById = mapOf(bench.id to bench)
        ).first()
        assertEquals(null, emptySession.lastLoggedExerciseId)
    }

    @Test
    fun buildExerciseProgress_computesMetricsAndRespectsDateRange() {
        val dayMs = 24L * 60L * 60L * 1000L
        val now = 200L * dayMs
        val oldSession = WorkoutSessionEntity("s-old", startedAt = now - 60L * dayMs, endedAt = now - 60L * dayMs + 3000L, updatedAt = now)
        val recentSession = WorkoutSessionEntity("s-new", startedAt = now - 5L * dayMs, endedAt = now - 5L * dayMs + 3000L, updatedAt = now)

        val logs = listOf(
            SetLogEntity("l1", "s-old", bench.id, reps = 10, weight = 135.0, loggedAt = oldSession.startedAt + 100, updatedAt = now),
            SetLogEntity("l2", "s-new", bench.id, reps = 8, weight = 155.0, loggedAt = recentSession.startedAt + 100, updatedAt = now),
            SetLogEntity("l3", "s-new", bench.id, reps = 6, weight = 165.0, loggedAt = recentSession.startedAt + 200, updatedAt = now)
        )

        val allRange = GymAnalytics.buildExerciseProgress(bench, listOf(oldSession, recentSession), logs, ProgressRange.ALL, now)
        assertEquals(2, allRange.points.size)
        assertEquals(165.0, allRange.prWeight, 0.01)
        assertEquals(135.0, allRange.points[0].valueFor(ProgressMetric.MAX_WEIGHT), 0.01)
        assertEquals(165.0, allRange.points[1].valueFor(ProgressMetric.MAX_WEIGHT), 0.01)
        // Volume of s-new: 8*155 + 6*165 = 1240 + 990 = 2230
        assertEquals(2230.0, allRange.points[1].valueFor(ProgressMetric.VOLUME), 0.01)

        val oneMonth = GymAnalytics.buildExerciseProgress(bench, listOf(oldSession, recentSession), logs, ProgressRange.ONE_MONTH, now)
        assertEquals(1, oneMonth.points.size)
        assertEquals("s-new", oneMonth.points[0].sessionId)
        // All-time PR remains 165 even when filtered
        assertEquals(165.0, oneMonth.prWeight, 0.01)
    }
}
