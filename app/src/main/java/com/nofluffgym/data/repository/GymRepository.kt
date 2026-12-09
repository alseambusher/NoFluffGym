package com.nofluffgym.data.repository

import androidx.room.withTransaction
import com.nofluffgym.data.local.NoFluffGymDatabase
import com.nofluffgym.data.local.entity.ExerciseEntity
import com.nofluffgym.data.local.entity.SetLogEntity
import com.nofluffgym.data.local.entity.SyncPeerEntity
import com.nofluffgym.data.local.entity.WorkoutSessionEntity
import com.nofluffgym.data.preferences.UserPreferencesStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.util.UUID

sealed class AddExerciseResult {
    data class Created(val exercise: ExerciseEntity) : AddExerciseResult()
    data class Duplicate(val existing: ExerciseEntity) : AddExerciseResult()
    data class Invalid(val message: String) : AddExerciseResult()
}

class GymRepository(
    private val database: NoFluffGymDatabase,
    private val preferencesStore: UserPreferencesStore,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    private val exerciseDao = database.exerciseDao()
    private val sessionDao = database.workoutSessionDao()
    private val setLogDao = database.setLogDao()
    private val syncPeerDao = database.syncPeerDao()

    val activeSessionFlow: Flow<WorkoutSessionEntity?> = sessionDao.observeActiveSession()
    val exercisesFlow: Flow<List<ExerciseEntity>> = exerciseDao.observeActiveExercises()
    val syncPeersFlow: Flow<List<SyncPeerEntity>> = syncPeerDao.observePeers()

    val groupedSessionsFlow: Flow<List<GroupedWorkoutSession>> = combine(
        sessionDao.observeSessions(),
        setLogDao.observeAllActiveLogs(),
        exerciseDao.observeActiveExercises()
    ) { sessions, logs, exercises ->
        GymAnalytics.buildGroupedSessions(
            sessions = sessions,
            logs = logs,
            exercisesById = exercises.associateBy { it.id }
        )
    }

    val exerciseListItemsFlow: Flow<List<ExerciseListItem>> = combine(
        exerciseDao.observeActiveExercises(),
        setLogDao.observeAllActiveLogs()
    ) { exercises, logs ->
        val logsByExercise = logs.groupBy { it.exerciseId }
        exercises.map { ex ->
            val exLogs = logsByExercise[ex.id].orEmpty()
            ExerciseListItem(
                exercise = ex,
                lastSet = exLogs.maxByOrNull { it.loggedAt },
                sessionCount = exLogs.map { it.sessionId }.distinct().size,
                prWeight = exLogs.maxOfOrNull { it.weight }
            )
        }
    }

    fun observeExerciseProgress(
        exerciseId: String,
        range: ProgressRange
    ): Flow<ExerciseProgressSummary?> = combine(
        exerciseDao.observeActiveExercises(),
        sessionDao.observeSessions(),
        setLogDao.observeAllActiveLogs()
    ) { exercises, sessions, logs ->
        val exercise = exercises.find { it.id == exerciseId } ?: return@combine null
        GymAnalytics.buildExerciseProgress(
            exercise = exercise,
            sessions = sessions,
            logs = logs,
            range = range,
            nowMillis = clock()
        )
    }

    suspend fun ensureStarterExercises() {
        val existing = exerciseDao.getAllIncludingDeleted()
        if (existing.isEmpty()) {
            exerciseDao.upsertAll(NoFluffGymDatabase.STARTER_EXERCISES)
        }
    }

    suspend fun startWorkout(): WorkoutSessionEntity {
        val current = sessionDao.getActiveSession()
        if (current != null) return current
        val now = clock()
        val deviceId = preferencesStore.getOrCreateDeviceId()
        val session = WorkoutSessionEntity(
            id = UUID.randomUUID().toString(),
            startedAt = now,
            endedAt = null,
            originDeviceId = deviceId,
            updatedAt = now
        )
        sessionDao.upsert(session)
        return session
    }

    suspend fun stopWorkout(discardIfEmpty: Boolean = false): WorkoutSessionEntity? {
        val active = sessionDao.getActiveSession() ?: return null
        val now = clock()
        val logs = setLogDao.getLogsForSession(active.id)
        val updated = if (discardIfEmpty && logs.isEmpty()) {
            active.copy(endedAt = now, updatedAt = now, deletedAt = now)
        } else {
            active.copy(endedAt = now, updatedAt = now)
        }
        sessionDao.upsert(updated)
        return updated
    }

    suspend fun addCustomExercise(
        name: String,
        muscleGroup: String,
        defaultRestSeconds: Int?
    ): AddExerciseResult {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) {
            return AddExerciseResult.Invalid("Exercise name cannot be blank")
        }
        val duplicate = exerciseDao.findByName(cleanName)
        if (duplicate != null) {
            return AddExerciseResult.Duplicate(duplicate)
        }
        val now = clock()
        val entity = ExerciseEntity(
            id = UUID.randomUUID().toString(),
            name = cleanName,
            muscleGroup = muscleGroup.trim().ifEmpty { "Other" },
            defaultRestSeconds = defaultRestSeconds?.takeIf { it > 0 },
            updatedAt = now
        )
        exerciseDao.upsert(entity)
        return AddExerciseResult.Created(entity)
    }

    suspend fun logSet(
        exerciseId: String,
        reps: Int,
        weight: Double,
        restTimerSeconds: Int?
    ): SetLogEntity {
        val activeSession = sessionDao.getActiveSession() ?: startWorkout()
        val now = clock()
        val log = SetLogEntity(
            id = UUID.randomUUID().toString(),
            sessionId = activeSession.id,
            exerciseId = exerciseId,
            reps = reps.coerceAtLeast(1),
            weight = weight.coerceAtLeast(0.0),
            restTimerSeconds = restTimerSeconds?.takeIf { it > 0 },
            loggedAt = now,
            updatedAt = now
        )
        setLogDao.upsert(log)
        return log
    }

    suspend fun deleteSet(setId: String) {
        val existing = setLogDao.getById(setId) ?: return
        val now = clock()
        setLogDao.upsert(existing.copy(deletedAt = now, updatedAt = now))
    }

    suspend fun deleteSession(sessionId: String) {
        val now = clock()
        database.withTransaction {
            val session = sessionDao.getById(sessionId) ?: return@withTransaction
            sessionDao.upsert(session.copy(deletedAt = now, updatedAt = now))
            val logs = setLogDao.getLogsForSession(sessionId)
            if (logs.isNotEmpty()) {
                setLogDao.upsertAll(logs.map { it.copy(deletedAt = now, updatedAt = now) })
            }
        }
    }

    suspend fun getSyncPeer(deviceId: String): SyncPeerEntity? = syncPeerDao.getPeer(deviceId)

    suspend fun recordSyncPeer(deviceId: String, deviceName: String, syncedAt: Long) {
        syncPeerDao.upsert(
            SyncPeerEntity(
                deviceId = deviceId,
                deviceName = deviceName,
                lastSyncedAt = syncedAt
            )
        )
    }
}
