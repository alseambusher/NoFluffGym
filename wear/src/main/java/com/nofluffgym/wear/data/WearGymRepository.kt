package com.nofluffgym.wear.data

import android.content.Context
import android.os.Build
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import java.util.UUID

private val Context.wearDataStore: DataStore<Preferences> by preferencesDataStore(name = "nofluffgym_wear_prefs")

data class WearExerciseItem(
    val exercise: WearExerciseEntity,
    val lastSet: WearSetLogEntity?
)

data class WearSessionSummary(
    val session: WearWorkoutSessionEntity,
    val sets: List<WearSetLogEntity>,
    val exerciseNamesById: Map<String, String>
) {
    val isLive: Boolean get() = session.endedAt == null
    val totalSets: Int get() = sets.size
    val lastExerciseId: String? get() = sets.maxByOrNull { it.loggedAt }?.exerciseId
    val lastExerciseName: String? get() = lastExerciseId?.let { exerciseNamesById[it] }
    val durationMillis: Long
        get() = ((session.endedAt ?: System.currentTimeMillis()) - session.startedAt).coerceAtLeast(0L)
}

class WearGymRepository(
    private val context: Context,
    private val database: WearGymDatabase,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    private val deviceIdKey = stringPreferencesKey("wear_device_id")

    val exercisesFlow: Flow<List<WearExerciseItem>> = combine(
        database.exerciseDao().observeActiveExercises(),
        database.setLogDao().observeAllActiveLogs()
    ) { exercises, logs ->
        val logsByEx = logs.groupBy { it.exerciseId }
        exercises.map { ex ->
            WearExerciseItem(
                exercise = ex,
                lastSet = logsByEx[ex.id]?.maxByOrNull { it.loggedAt }
            )
        }
    }

    val sessionsFlow: Flow<List<WearSessionSummary>> = combine(
        database.sessionDao().observeSessions(),
        database.setLogDao().observeAllActiveLogs(),
        database.exerciseDao().observeActiveExercises()
    ) { sessions, logs, exercises ->
        val names = exercises.associate { it.id to it.name }
        val logsBySession = logs.groupBy { it.sessionId }
        sessions.map { s ->
            WearSessionSummary(
                session = s,
                sets = logsBySession[s.id].orEmpty().sortedBy { it.loggedAt },
                exerciseNamesById = names
            )
        }
    }

    val activeSessionFlow: Flow<WearSessionSummary?> = combine(
        sessionsFlow,
        database.sessionDao().observeActiveSession()
    ) { summaries, active ->
        active?.let { act -> summaries.find { it.session.id == act.id } }
    }

    suspend fun ensureStarterExercises() {
        if (database.exerciseDao().getAllIncludingDeleted().isEmpty()) {
            database.exerciseDao().upsertAll(WearGymDatabase.STARTER_EXERCISES)
        }
    }

    suspend fun getOrCreateDeviceId(): String {
        val existing = context.wearDataStore.data.first()[deviceIdKey]
        if (!existing.isNullOrBlank()) return existing
        val generated = UUID.randomUUID().toString()
        context.wearDataStore.edit { it[deviceIdKey] = generated }
        return generated
    }

    fun deviceName(): String {
        val model = Build.MODEL?.takeIf { it.isNotBlank() } ?: "Wear OS Watch"
        return "$model (Watch)"
    }

    suspend fun startWorkout(): WearWorkoutSessionEntity {
        val current = database.sessionDao().getActiveSession()
        if (current != null) return current
        val now = clock()
        val session = WearWorkoutSessionEntity(
            id = UUID.randomUUID().toString(),
            startedAt = now,
            endedAt = null,
            originDeviceId = getOrCreateDeviceId(),
            updatedAt = now
        )
        database.sessionDao().upsert(session)
        return session
    }

    suspend fun stopWorkout(): WearWorkoutSessionEntity? {
        val active = database.sessionDao().getActiveSession() ?: return null
        val now = clock()
        val logs = database.setLogDao().getLogsForSession(active.id)
        val updated = if (logs.isEmpty()) {
            active.copy(endedAt = now, updatedAt = now, deletedAt = now)
        } else {
            active.copy(endedAt = now, updatedAt = now)
        }
        database.sessionDao().upsert(updated)
        return updated
    }

    suspend fun logSet(
        exerciseId: String,
        reps: Int,
        weight: Double,
        restTimerSeconds: Int?
    ): WearSetLogEntity {
        val active = database.sessionDao().getActiveSession() ?: startWorkout()
        val now = clock()
        val setLog = WearSetLogEntity(
            id = UUID.randomUUID().toString(),
            sessionId = active.id,
            exerciseId = exerciseId,
            reps = reps.coerceAtLeast(1),
            weight = weight.coerceAtLeast(0.0),
            restTimerSeconds = restTimerSeconds?.takeIf { it > 0 },
            loggedAt = now,
            updatedAt = now
        )
        database.setLogDao().upsert(setLog)
        return setLog
    }
}
