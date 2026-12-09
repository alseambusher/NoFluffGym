package com.nofluffgym.data.repository

import com.nofluffgym.data.local.entity.ExerciseEntity
import com.nofluffgym.data.local.entity.SetLogEntity
import com.nofluffgym.data.local.entity.WorkoutSessionEntity
import kotlin.math.roundToInt

enum class ProgressMetric(val label: String) {
    MAX_WEIGHT("Max Weight"),
    ESTIMATED_1RM("Est. 1RM"),
    VOLUME("Volume"),
    MAX_REPS("Max Reps")
}

enum class ProgressRange(val label: String, val days: Long?) {
    ONE_MONTH("1M", 30L),
    THREE_MONTHS("3M", 90L),
    SIX_MONTHS("6M", 180L),
    ALL("All", null)
}

data class ExerciseSetsGroup(
    val exerciseId: String,
    val exerciseName: String,
    val muscleGroup: String,
    val sets: List<SetLogEntity>
) {
    val totalVolume: Double get() = sets.sumOf { it.reps * it.weight }
}

data class GroupedWorkoutSession(
    val session: WorkoutSessionEntity,
    val exerciseGroups: List<ExerciseSetsGroup>
) {
    val isLive: Boolean get() = session.endedAt == null
    val totalSets: Int get() = exerciseGroups.sumOf { it.sets.size }
    val totalVolume: Double get() = exerciseGroups.sumOf { it.totalVolume }
    val lastLoggedExerciseId: String?
        get() = exerciseGroups
            .asSequence()
            .flatMap { it.sets.asSequence() }
            .maxByOrNull { it.loggedAt }
            ?.exerciseId
    val durationMillis: Long
        get() = ((session.endedAt ?: System.currentTimeMillis()) - session.startedAt).coerceAtLeast(0L)
}

data class ExerciseListItem(
    val exercise: ExerciseEntity,
    val lastSet: SetLogEntity?,
    val sessionCount: Int,
    val prWeight: Double?
)

data class ExerciseProgressPoint(
    val sessionId: String,
    val timestamp: Long,
    val maxWeight: Double,
    val estimated1Rm: Double,
    val totalVolume: Double,
    val maxReps: Int,
    val sets: List<SetLogEntity>
) {
    fun valueFor(metric: ProgressMetric): Double = when (metric) {
        ProgressMetric.MAX_WEIGHT -> maxWeight
        ProgressMetric.ESTIMATED_1RM -> estimated1Rm
        ProgressMetric.VOLUME -> totalVolume
        ProgressMetric.MAX_REPS -> maxReps.toDouble()
    }
}

data class ExerciseProgressSummary(
    val exercise: ExerciseEntity,
    val points: List<ExerciseProgressPoint>,
    val prWeight: Double,
    val bestEstimated1Rm: Double,
    val bestSessionVolume: Double,
    val maxReps: Int
)

object GymAnalytics {
    val MUSCLE_GROUPS: List<String> = listOf("Chest", "Back", "Legs", "Shoulders", "Arms", "Core")

    /** Epley formula for estimated one-rep max. */
    fun estimateOneRepMax(weight: Double, reps: Int): Double {
        if (weight <= 0.0 || reps <= 0) return 0.0
        if (reps == 1) return weight
        return (weight * (1.0 + reps / 30.0) * 10.0).roundToInt() / 10.0
    }

    fun buildGroupedSessions(
        sessions: List<WorkoutSessionEntity>,
        logs: List<SetLogEntity>,
        exercisesById: Map<String, ExerciseEntity>
    ): List<GroupedWorkoutSession> {
        val logsBySession = logs.groupBy { it.sessionId }
        return sessions.map { session ->
            val sessionLogs = logsBySession[session.id].orEmpty().sortedBy { it.loggedAt }
            val orderedGroups = LinkedHashMap<String, MutableList<SetLogEntity>>()
            for (log in sessionLogs) {
                orderedGroups.getOrPut(log.exerciseId) { mutableListOf() }.add(log)
            }
            val groups = orderedGroups.map { (exId, exLogs) ->
                val ex = exercisesById[exId]
                ExerciseSetsGroup(
                    exerciseId = exId,
                    exerciseName = ex?.name ?: "Unknown Exercise",
                    muscleGroup = ex?.muscleGroup ?: "Other",
                    sets = exLogs
                )
            }
            GroupedWorkoutSession(session = session, exerciseGroups = groups)
        }
    }

    fun buildExerciseProgress(
        exercise: ExerciseEntity,
        sessions: List<WorkoutSessionEntity>,
        logs: List<SetLogEntity>,
        range: ProgressRange,
        nowMillis: Long = System.currentTimeMillis()
    ): ExerciseProgressSummary {
        val cutoff = range.days?.let { nowMillis - it * 24L * 60L * 60L * 1000L }
        val sessionById = sessions.associateBy { it.id }
        val exerciseLogs = logs.filter { it.exerciseId == exercise.id }

        val allPoints = exerciseLogs
            .groupBy { it.sessionId }
            .mapNotNull { (sessionId, sessionLogs) ->
                val session = sessionById[sessionId] ?: return@mapNotNull null
                val maxW = sessionLogs.maxOf { it.weight }
                val best1Rm = sessionLogs.maxOf { estimateOneRepMax(it.weight, it.reps) }
                val vol = sessionLogs.sumOf { it.weight * it.reps }
                val maxR = sessionLogs.maxOf { it.reps }
                ExerciseProgressPoint(
                    sessionId = sessionId,
                    timestamp = session.startedAt,
                    maxWeight = maxW,
                    estimated1Rm = best1Rm,
                    totalVolume = vol,
                    maxReps = maxR,
                    sets = sessionLogs.sortedBy { it.loggedAt }
                )
            }
            .sortedBy { it.timestamp }

        val filteredPoints = if (cutoff != null) {
            allPoints.filter { it.timestamp >= cutoff }
        } else {
            allPoints
        }

        return ExerciseProgressSummary(
            exercise = exercise,
            points = filteredPoints,
            prWeight = allPoints.maxOfOrNull { it.maxWeight } ?: 0.0,
            bestEstimated1Rm = allPoints.maxOfOrNull { it.estimated1Rm } ?: 0.0,
            bestSessionVolume = allPoints.maxOfOrNull { it.totalVolume } ?: 0.0,
            maxReps = allPoints.maxOfOrNull { it.maxReps } ?: 0
        )
    }
}
