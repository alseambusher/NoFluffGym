package com.nofluffgym.wear.sync

import com.nofluffgym.wear.data.WearExerciseEntity
import com.nofluffgym.wear.data.WearSetLogEntity
import com.nofluffgym.wear.data.WearWorkoutSessionEntity
import kotlinx.serialization.Serializable

/**
 * Wire-compatible with :app's com.nofluffgym.sync.SyncEnvelope so
 * phone, tablet, and Wear OS watch exchange identical JSON snapshots.
 */
@Serializable
data class WearSyncEnvelope(
    val schemaVersion: Int = 1,
    val deviceId: String,
    val deviceName: String,
    val sentAt: Long,
    val exercises: List<WearExerciseEntity>,
    val sessions: List<WearWorkoutSessionEntity>,
    val setLogs: List<WearSetLogEntity>
)

data class WearLocalSnapshot(
    val exercises: List<WearExerciseEntity>,
    val sessions: List<WearWorkoutSessionEntity>,
    val setLogs: List<WearSetLogEntity>
)

data class WearMergePlan(
    val exercisesToUpsert: List<WearExerciseEntity>,
    val sessionsToUpsert: List<WearWorkoutSessionEntity>,
    val setLogsToUpsert: List<WearSetLogEntity>
)

object WearSyncMergeEngine {

    fun computeMerge(
        local: WearLocalSnapshot,
        remote: WearSyncEnvelope,
        mergeTimestamp: Long = System.currentTimeMillis()
    ): WearMergePlan {
        val localExById = local.exercises.associateBy { it.id }.toMutableMap()
        val activeLocalByName = local.exercises
            .filter { it.deletedAt == null }
            .associateBy { it.name.trim().lowercase() }
            .toMutableMap()

        val exercisesToUpsert = mutableMapOf<String, WearExerciseEntity>()
        val exerciseRemaps = mutableMapOf<String, String>()

        for (remoteEx in remote.exercises) {
            val existing = localExById[remoteEx.id]
            if (existing != null) {
                if (remoteWins(remoteEx.updatedAt, remoteEx.id, existing.updatedAt, existing.id)) {
                    exercisesToUpsert[remoteEx.id] = remoteEx
                    localExById[remoteEx.id] = remoteEx
                }
                continue
            }

            val norm = remoteEx.name.trim().lowercase()
            val byName = if (remoteEx.deletedAt == null) activeLocalByName[norm] else null
            if (byName != null && byName.id != remoteEx.id) {
                val canonical = if (byName.id < remoteEx.id) byName else remoteEx
                val loser = if (canonical.id == byName.id) remoteEx else byName
                exerciseRemaps[loser.id] = canonical.id
                val merged = canonical.copy(
                    defaultRestSeconds = canonical.defaultRestSeconds ?: loser.defaultRestSeconds,
                    updatedAt = maxOf(canonical.updatedAt, loser.updatedAt, mergeTimestamp),
                    deletedAt = null
                )
                val tomb = loser.copy(deletedAt = mergeTimestamp, updatedAt = maxOf(loser.updatedAt, mergeTimestamp))
                exercisesToUpsert[merged.id] = merged
                exercisesToUpsert[tomb.id] = tomb
                localExById[merged.id] = merged
                localExById[tomb.id] = tomb
                activeLocalByName[norm] = merged
            } else {
                exercisesToUpsert[remoteEx.id] = remoteEx
                localExById[remoteEx.id] = remoteEx
                if (remoteEx.deletedAt == null) activeLocalByName[norm] = remoteEx
            }
        }

        val localSessionsById = local.sessions.associateBy { it.id }
        val sessionsToUpsert = remote.sessions.filter { remoteS ->
            val existing = localSessionsById[remoteS.id]
            existing == null || remoteWins(remoteS.updatedAt, remoteS.id, existing.updatedAt, existing.id)
        }

        val localLogsById = local.setLogs.associateBy { it.id }
        val logsToUpsert = linkedMapOf<String, WearSetLogEntity>()
        if (exerciseRemaps.isNotEmpty()) {
            for (localLog in local.setLogs) {
                val remapped = exerciseRemaps[localLog.exerciseId]
                if (remapped != null) {
                    logsToUpsert[localLog.id] = localLog.copy(
                        exerciseId = remapped,
                        updatedAt = maxOf(localLog.updatedAt, mergeTimestamp)
                    )
                }
            }
        }
        for (raw in remote.setLogs) {
            val mappedExId = exerciseRemaps[raw.exerciseId] ?: raw.exerciseId
            val remoteLog = if (mappedExId != raw.exerciseId) raw.copy(exerciseId = mappedExId) else raw
            val existing = logsToUpsert[remoteLog.id] ?: localLogsById[remoteLog.id]
            if (existing == null || remoteWins(remoteLog.updatedAt, remoteLog.id, existing.updatedAt, existing.id)) {
                logsToUpsert[remoteLog.id] = remoteLog
            }
        }

        return WearMergePlan(
            exercisesToUpsert = exercisesToUpsert.values.toList(),
            sessionsToUpsert = sessionsToUpsert,
            setLogsToUpsert = logsToUpsert.values.toList()
        )
    }

    private fun remoteWins(rTime: Long, rId: String, lTime: Long, lId: String): Boolean = when {
        rTime > lTime -> true
        rTime < lTime -> false
        else -> rId < lId
    }
}
