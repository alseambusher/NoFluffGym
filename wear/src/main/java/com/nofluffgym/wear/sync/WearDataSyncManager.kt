package com.nofluffgym.wear.sync

import android.content.Context
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import com.nofluffgym.wear.NoFluffWearApp
import com.nofluffgym.wear.data.WearGymDatabase
import com.nofluffgym.wear.data.WearGymRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object WearSyncPaths {
    const val SYNC_PUSH = "/nofluffgym/sync_push"
    const val SYNC_REPLY = "/nofluffgym/sync_reply"
}

data class WearSyncStatus(
    val isSyncing: Boolean = false,
    val label: String = "Tap Sync"
)

class WearDataSyncManager(
    context: Context,
    private val database: WearGymDatabase,
    private val repository: WearGymRepository,
    private val scope: CoroutineScope
) {
    private val nodeClient = Wearable.getNodeClient(context.applicationContext)
    private val messageClient = Wearable.getMessageClient(context.applicationContext)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val _status = MutableStateFlow(WearSyncStatus())
    val status: StateFlow<WearSyncStatus> = _status.asStateFlow()

    fun syncWithPhone() {
        scope.launch(Dispatchers.IO) {
            _status.value = WearSyncStatus(isSyncing = true, label = "Syncing…")
            try {
                val nodes = nodeClient.connectedNodes.await()
                if (nodes.isEmpty()) {
                    _status.value = WearSyncStatus(isSyncing = false, label = "Offline (local)")
                    return@launch
                }
                val bytes = buildEnvelopeBytes()
                for (node in nodes) {
                    messageClient.sendMessage(node.id, WearSyncPaths.SYNC_PUSH, bytes).await()
                }
                _status.value = WearSyncStatus(isSyncing = false, label = "Phone Synced")
            } catch (_: Exception) {
                _status.value = WearSyncStatus(isSyncing = false, label = "Sync Retry")
            }
        }
    }

    suspend fun handleIncomingSync(sourceNodeId: String, path: String, data: ByteArray) {
        try {
            val remote = json.decodeFromString<WearSyncEnvelope>(data.decodeToString())
            val localSnapshot = WearLocalSnapshot(
                exercises = database.exerciseDao().getAllIncludingDeleted(),
                sessions = database.sessionDao().getAllIncludingDeleted(),
                setLogs = database.setLogDao().getAllIncludingDeleted()
            )
            val plan = WearSyncMergeEngine.computeMerge(localSnapshot, remote)
            database.applySyncMerge(plan.exercisesToUpsert, plan.sessionsToUpsert, plan.setLogsToUpsert)
            _status.value = WearSyncStatus(isSyncing = false, label = "Phone Synced")

            if (path == WearSyncPaths.SYNC_PUSH) {
                val replyBytes = buildEnvelopeBytes()
                runCatching {
                    messageClient.sendMessage(sourceNodeId, WearSyncPaths.SYNC_REPLY, replyBytes).await()
                }
            }
        } catch (_: Exception) {
            _status.value = WearSyncStatus(isSyncing = false, label = "Sync Error")
        }
    }

    private suspend fun buildEnvelopeBytes(): ByteArray {
        val envelope = WearSyncEnvelope(
            deviceId = repository.getOrCreateDeviceId(),
            deviceName = repository.deviceName(),
            sentAt = System.currentTimeMillis(),
            exercises = database.exerciseDao().getAllIncludingDeleted(),
            sessions = database.sessionDao().getAllIncludingDeleted(),
            setLogs = database.setLogDao().getAllIncludingDeleted()
        )
        return json.encodeToString(envelope).encodeToByteArray()
    }
}

class WearDataSyncListenerService : WearableListenerService() {
    override fun onMessageReceived(messageEvent: MessageEvent) {
        if (messageEvent.path != WearSyncPaths.SYNC_PUSH && messageEvent.path != WearSyncPaths.SYNC_REPLY) {
            return
        }
        val app = application as? NoFluffWearApp ?: return
        app.container.applicationScope.launch(Dispatchers.IO) {
            app.container.syncManager.handleIncomingSync(
                sourceNodeId = messageEvent.sourceNodeId,
                path = messageEvent.path,
                data = messageEvent.data
            )
        }
    }
}
