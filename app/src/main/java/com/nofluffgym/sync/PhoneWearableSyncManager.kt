package com.nofluffgym.sync

import android.content.Context
import androidx.room.withTransaction
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import com.nofluffgym.NoFluffGymApp
import com.nofluffgym.data.local.NoFluffGymDatabase
import com.nofluffgym.data.preferences.UserPreferencesStore
import com.nofluffgym.data.repository.GymRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object PhoneWearSyncPaths {
    const val SYNC_PUSH = "/nofluffgym/sync_push"
    const val SYNC_REPLY = "/nofluffgym/sync_reply"
}

class PhoneWearableSyncManager(
    context: Context,
    private val database: NoFluffGymDatabase,
    private val repository: GymRepository,
    private val preferencesStore: UserPreferencesStore,
    private val scope: CoroutineScope
) {
    private val nodeClient = Wearable.getNodeClient(context.applicationContext)
    private val messageClient = Wearable.getMessageClient(context.applicationContext)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val _watchStatus = MutableStateFlow("Tap to sync with paired Wear OS watch")
    val watchStatus: StateFlow<String> = _watchStatus.asStateFlow()

    fun syncWithConnectedWatch() {
        scope.launch(Dispatchers.IO) {
            _watchStatus.value = "Looking for paired Wear OS watch…"
            try {
                val nodes = nodeClient.connectedNodes.await()
                if (nodes.isEmpty()) {
                    _watchStatus.value = "No Wear OS watch currently connected."
                    return@launch
                }
                val bytes = buildEnvelopeBytes()
                for (node in nodes) {
                    messageClient.sendMessage(node.id, PhoneWearSyncPaths.SYNC_PUSH, bytes).await()
                }
                val names = nodes.joinToString(", ") { it.displayName }
                _watchStatus.value = "Sync sent to $names"
            } catch (e: Exception) {
                _watchStatus.value = "Watch sync unavailable: ${e.localizedMessage ?: "check Wear OS connection"}"
            }
        }
    }

    suspend fun handleIncomingFromWatch(sourceNodeId: String, path: String, data: ByteArray) {
        try {
            val remote = json.decodeFromString<SyncEnvelope>(data.decodeToString())
            val localSnapshot = LocalDatabaseSnapshot(
                exercises = database.exerciseDao().getAllIncludingDeleted(),
                sessions = database.workoutSessionDao().getAllIncludingDeleted(),
                setLogs = database.setLogDao().getAllIncludingDeleted()
            )
            val now = System.currentTimeMillis()
            val plan = SyncMergeEngine.computeMerge(localSnapshot, remote, mergeTimestamp = now)

            database.withTransaction {
                if (plan.exercisesToUpsert.isNotEmpty()) database.exerciseDao().upsertAll(plan.exercisesToUpsert)
                if (plan.sessionsToUpsert.isNotEmpty()) database.workoutSessionDao().upsertAll(plan.sessionsToUpsert)
                if (plan.setLogsToUpsert.isNotEmpty()) database.setLogDao().upsertAll(plan.setLogsToUpsert)
            }
            repository.recordSyncPeer(remote.deviceId, remote.deviceName, now)
            _watchStatus.value = "Synced with ${remote.deviceName}: ${plan.mergedSessionsCount} sessions, ${plan.mergedSetLogsCount} sets"

            if (path == PhoneWearSyncPaths.SYNC_PUSH) {
                val replyBytes = buildEnvelopeBytes()
                runCatching {
                    messageClient.sendMessage(sourceNodeId, PhoneWearSyncPaths.SYNC_REPLY, replyBytes).await()
                }
            }
        } catch (e: Exception) {
            _watchStatus.value = "Watch sync merge failed: ${e.localizedMessage ?: "invalid payload"}"
        }
    }

    private suspend fun buildEnvelopeBytes(): ByteArray {
        val deviceId = preferencesStore.getOrCreateDeviceId()
        val deviceName = preferencesStore.preferencesFlow.first().deviceName
        val envelope = SyncEnvelope(
            deviceId = deviceId,
            deviceName = deviceName,
            sentAt = System.currentTimeMillis(),
            exercises = database.exerciseDao().getAllIncludingDeleted(),
            sessions = database.workoutSessionDao().getAllIncludingDeleted(),
            setLogs = database.setLogDao().getAllIncludingDeleted()
        )
        return json.encodeToString(envelope).encodeToByteArray()
    }
}

class PhoneWearableSyncListenerService : WearableListenerService() {
    override fun onMessageReceived(messageEvent: MessageEvent) {
        if (messageEvent.path != PhoneWearSyncPaths.SYNC_PUSH &&
            messageEvent.path != PhoneWearSyncPaths.SYNC_REPLY
        ) {
            return
        }
        val app = application as? NoFluffGymApp ?: return
        app.container.applicationScope.launch(Dispatchers.IO) {
            app.container.phoneWearableSyncManager.handleIncomingFromWatch(
                sourceNodeId = messageEvent.sourceNodeId,
                path = messageEvent.path,
                data = messageEvent.data
            )
        }
    }
}
