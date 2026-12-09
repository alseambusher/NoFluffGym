package com.nofluffgym.sync

import com.nofluffgym.data.local.entity.ExerciseEntity
import com.nofluffgym.data.local.entity.SetLogEntity
import com.nofluffgym.data.local.entity.WorkoutSessionEntity

data class LocalDatabaseSnapshot(
    val exercises: List<ExerciseEntity>,
    val sessions: List<WorkoutSessionEntity>,
    val setLogs: List<SetLogEntity>
)

data class SyncMergePlan(
    val exercisesToUpsert: List<ExerciseEntity>,
    val sessionsToUpsert: List<WorkoutSessionEntity>,
    val setLogsToUpsert: List<SetLogEntity>,
    val exerciseRemaps: Map<String, String>,
    val mergedExercisesCount: Int,
    val mergedSessionsCount: Int,
    val mergedSetLogsCount: Int
)

/**
 * Conflict-free Last-Write-Wins (LWW) merge engine for two-device Nearby sync.
 * Also deduplicates custom exercises created with the same name on two offline devices
 * before their first sync, remapping any SetLog references to the canonical exercise ID.
 */
object SyncMergeEngine {

    fun computeMerge(
        local: LocalDatabaseSnapshot,
        remote: SyncEnvelope,
        mergeTimestamp: Long = System.currentTimeMillis()
    ): SyncMergePlan {
        val localExercisesById = local.exercises.associateBy { it.id }.toMutableMap()
        val activeLocalByNormalizedName = local.exercises
            .filter { it.deletedAt == null }
            .associateBy { normalizeName(it.name) }
            .toMutableMap()

        val exercisesToUpsert = mutableMapOf<String, ExerciseEntity>()
        val exerciseRemaps = mutableMapOf<String, String>()
        var mergedExercises = 0

        for (remoteEx in remote.exercises) {
            val existingById = localExercisesById[remoteEx.id]
            if (existingById != null) {
                if (remoteWins(remoteEx.updatedAt, remoteEx.id, existingById.updatedAt, existingById.id)) {
                    exercisesToUpsert[remoteEx.id] = remoteEx
                    localExercisesById[remoteEx.id] = remoteEx
                    mergedExercises++
                }
                continue
            }

            // Different UUID: check if an active local exercise already has the same name.
            val normName = normalizeName(remoteEx.name)
            val existingByName = if (remoteEx.deletedAt == null) activeLocalByNormalizedName[normName] else null
            if (existingByName != null && existingByName.id != remoteEx.id) {
                // Pick deterministic canonical ID so both devices converge identically.
                val canonical = if (existingByName.id < remoteEx.id) existingByName else remoteEx
                val loser = if (canonical.id == existingByName.id) remoteEx else existingByName
                exerciseRemaps[loser.id] = canonical.id

                val mergedCanonical = canonical.copy(
                    defaultRestSeconds = canonical.defaultRestSeconds ?: loser.defaultRestSeconds,
                    updatedAt = maxOf(canonical.updatedAt, loser.updatedAt, mergeTimestamp),
                    deletedAt = null
                )
                val tombstoneLoser = loser.copy(
                    deletedAt = mergeTimestamp,
                    updatedAt = maxOf(loser.updatedAt, mergeTimestamp)
                )
                exercisesToUpsert[mergedCanonical.id] = mergedCanonical
                exercisesToUpsert[tombstoneLoser.id] = tombstoneLoser
                localExercisesById[mergedCanonical.id] = mergedCanonical
                localExercisesById[tombstoneLoser.id] = tombstoneLoser
                activeLocalByNormalizedName[normName] = mergedCanonical
                mergedExercises++
            } else {
                exercisesToUpsert[remoteEx.id] = remoteEx
                localExercisesById[remoteEx.id] = remoteEx
                if (remoteEx.deletedAt == null) {
                    activeLocalByNormalizedName[normName] = remoteEx
                }
                mergedExercises++
            }
        }

        // Merge workout sessions (LWW by updatedAt)
        val localSessionsById = local.sessions.associateBy { it.id }
        val sessionsToUpsert = mutableListOf<WorkoutSessionEntity>()
        for (remoteSession in remote.sessions) {
            val existing = localSessionsById[remoteSession.id]
            if (existing == null || remoteWins(remoteSession.updatedAt, remoteSession.id, existing.updatedAt, existing.id)) {
                sessionsToUpsert.add(remoteSession)
            }
        }

        // Merge set logs (applying any exercise ID remaps + LWW by updatedAt)
        val localLogsById = local.setLogs.associateBy { it.id }
        val setLogsToUpsertMap = linkedMapOf<String, SetLogEntity>()

        // Remap existing local set logs if their exercise ID lost deduplication
        if (exerciseRemaps.isNotEmpty()) {
            for (localLog in local.setLogs) {
                val remappedId = exerciseRemaps[localLog.exerciseId]
                if (remappedId != null) {
                    setLogsToUpsertMap[localLog.id] = localLog.copy(
                        exerciseId = remappedId,
                        updatedAt = maxOf(localLog.updatedAt, mergeTimestamp)
                    )
                }
            }
        }

        var mergedLogs = 0
        for (rawRemoteLog in remote.setLogs) {
            val mappedExId = exerciseRemaps[rawRemoteLog.exerciseId] ?: rawRemoteLog.exerciseId
            val remoteLog = if (mappedExId != rawRemoteLog.exerciseId) {
                rawRemoteLog.copy(exerciseId = mappedExId)
            } else {
                rawRemoteLog
            }
            val existing = setLogsToUpsertMap[remoteLog.id] ?: localLogsById[remoteLog.id]
            if (existing == null || remoteWins(remoteLog.updatedAt, remoteLog.id, existing.updatedAt, existing.id)) {
                setLogsToUpsertMap[remoteLog.id] = remoteLog
                mergedLogs++
            }
        }

        return SyncMergePlan(
            exercisesToUpsert = exercisesToUpsert.values.toList(),
            sessionsToUpsert = sessionsToUpsert,
            setLogsToUpsert = setLogsToUpsertMap.values.toList(),
            exerciseRemaps = exerciseRemaps,
            mergedExercisesCount = mergedExercises,
            mergedSessionsCount = sessionsToUpsert.size,
            mergedSetLogsCount = mergedLogs
        )
    }

    private fun normalizeName(name: String): String = name.trim().lowercase()

    private fun remoteWins(remoteUpdatedAt: Long, remoteId: String, localUpdatedAt: Long, localId: String): Boolean {
        return when {
            remoteUpdatedAt > localUpdatedAt -> true
            remoteUpdatedAt < localUpdatedAt -> false
            else -> remoteId < localId
        }
    }
}
