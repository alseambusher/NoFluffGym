package com.nofluffgym.sync

import android.content.Context
import androidx.room.withTransaction
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionsStatusCodes
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import com.nofluffgym.data.local.NoFluffGymDatabase
import com.nofluffgym.data.preferences.UserPreferencesStore
import com.nofluffgym.data.repository.GymRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Option B: Google Nearby Connections P2P sync manager.
 * Automatically uses Wi-Fi LAN when both devices share a network and falls back
 * seamlessly to Wi-Fi Direct / Bluetooth when on isolated gym Wi-Fi or offline.
 */
class NearbySyncManager(
    context: Context,
    private val database: NoFluffGymDatabase,
    private val repository: GymRepository,
    private val preferencesStore: UserPreferencesStore,
    private val scope: CoroutineScope
) {
    private val connectionsClient = Nearby.getConnectionsClient(context.applicationContext)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val _uiState = MutableStateFlow(SyncUiState())
    val uiState: StateFlow<SyncUiState> = _uiState.asStateFlow()

    private var activeEndpointId: String? = null
    private var activeEndpointName: String? = null
    private var localPayloadSent = false
    private var remotePayloadMerged = false

    private val payloadCallback = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            val bytes = payload.asBytes() ?: return
            scope.launch(Dispatchers.IO) {
                handleIncomingEnvelope(bytes)
            }
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) {
            if (update.status == PayloadTransferUpdate.Status.FAILURE) {
                _uiState.update {
                    it.copy(
                        phase = SyncPhase.ERROR,
                        statusMessage = "Transfer interrupted. Tap Retry to sync again."
                    )
                }
            }
        }
    }

    private val connectionLifecycleCallback = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            activeEndpointId = endpointId
            activeEndpointName = info.endpointName
            _uiState.update {
                it.copy(
                    phase = SyncPhase.AWAITING_CONFIRMATION,
                    pendingAuth = PendingConnectionAuth(
                        endpointId = endpointId,
                        endpointName = info.endpointName,
                        authDigits = info.authenticationDigits
                    ),
                    statusMessage = "Verify code ${info.authenticationDigits} matches ${info.endpointName}"
                )
            }
        }

        override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
            when (result.status.statusCode) {
                ConnectionsStatusCodes.STATUS_OK -> {
                    activeEndpointId = endpointId
                    localPayloadSent = false
                    remotePayloadMerged = false
                    _uiState.update {
                        it.copy(
                            phase = SyncPhase.SYNCING,
                            pendingAuth = null,
                            connectedPeerName = activeEndpointName ?: "Peer Device",
                            statusMessage = "Connected to ${activeEndpointName ?: "device"}. Exchanging workouts…"
                        )
                    }
                    sendLocalSnapshot(endpointId)
                }
                ConnectionsStatusCodes.STATUS_CONNECTION_REJECTED -> {
                    _uiState.update {
                        it.copy(
                            phase = SyncPhase.SEARCHING,
                            pendingAuth = null,
                            statusMessage = "Pairing declined. Select a device to try again."
                        )
                    }
                }
                else -> {
                    _uiState.update {
                        it.copy(
                            phase = SyncPhase.ERROR,
                            pendingAuth = null,
                            statusMessage = "Connection failed (code ${result.status.statusCode}). Make sure Wi-Fi & Bluetooth are on."
                        )
                    }
                }
            }
        }

        override fun onDisconnected(endpointId: String) {
            if (activeEndpointId == endpointId) {
                activeEndpointId = null
            }
            if (_uiState.value.phase == SyncPhase.SYNCING) {
                _uiState.update {
                    it.copy(
                        phase = SyncPhase.SEARCHING,
                        connectedPeerName = null,
                        statusMessage = "Device disconnected before sync finished."
                    )
                }
            }
        }
    }

    private val discoveryCallback = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            _uiState.update { state ->
                val updated = (state.discoveredPeers.filterNot { it.endpointId == endpointId } +
                    DiscoveredPeer(endpointId, info.endpointName))
                state.copy(
                    discoveredPeers = updated,
                    statusMessage = "Found ${updated.size} nearby device${if (updated.size == 1) "" else "s"}. Tap one to sync."
                )
            }
        }

        override fun onEndpointLost(endpointId: String) {
            _uiState.update { state ->
                val remaining = state.discoveredPeers.filterNot { it.endpointId == endpointId }
                state.copy(discoveredPeers = remaining)
            }
        }
    }

    fun startNearbySession() {
        stopNearbySession(resetMessage = false)
        _uiState.update {
            it.copy(
                phase = SyncPhase.SEARCHING,
                discoveredPeers = emptyList(),
                pendingAuth = null,
                statusMessage = "Searching for nearby NoFluffGym devices over Wi-Fi / Wi-Fi Direct…"
            )
        }
        scope.launch {
            val localName = preferencesStore.preferencesFlow.first().deviceName
            val advOptions = AdvertisingOptions.Builder()
                .setStrategy(Strategy.P2P_POINT_TO_POINT)
                .build()
            val discOptions = DiscoveryOptions.Builder()
                .setStrategy(Strategy.P2P_POINT_TO_POINT)
                .build()

            connectionsClient.startAdvertising(
                localName,
                SERVICE_ID,
                connectionLifecycleCallback,
                advOptions
            ).addOnFailureListener { e ->
                _uiState.update {
                    it.copy(
                        phase = SyncPhase.ERROR,
                        statusMessage = "Could not advertise device: ${e.localizedMessage ?: "check Nearby permissions"}"
                    )
                }
            }

            connectionsClient.startDiscovery(
                SERVICE_ID,
                discoveryCallback,
                discOptions
            ).addOnFailureListener { e ->
                _uiState.update {
                    it.copy(
                        phase = SyncPhase.ERROR,
                        statusMessage = "Could not scan nearby devices: ${e.localizedMessage ?: "check Nearby permissions"}"
                    )
                }
            }
        }
    }

    fun connectToPeer(peer: DiscoveredPeer) {
        scope.launch {
            val localName = preferencesStore.preferencesFlow.first().deviceName
            _uiState.update {
                it.copy(statusMessage = "Requesting connection to ${peer.endpointName}…")
            }
            connectionsClient.requestConnection(localName, peer.endpointId, connectionLifecycleCallback)
                .addOnFailureListener { e ->
                    _uiState.update {
                        it.copy(
                            phase = SyncPhase.ERROR,
                            statusMessage = "Connection request failed: ${e.localizedMessage ?: "unknown error"}"
                        )
                    }
                }
        }
    }

    fun acceptPendingConnection() {
        val pending = _uiState.value.pendingAuth ?: return
        connectionsClient.acceptConnection(pending.endpointId, payloadCallback)
        _uiState.update {
            it.copy(statusMessage = "Waiting for ${pending.endpointName} to confirm code ${pending.authDigits}…")
        }
    }

    fun rejectPendingConnection() {
        val pending = _uiState.value.pendingAuth ?: return
        connectionsClient.rejectConnection(pending.endpointId)
        _uiState.update {
            it.copy(
                phase = SyncPhase.SEARCHING,
                pendingAuth = null,
                statusMessage = "Connection rejected."
            )
        }
    }

    fun stopNearbySession(resetMessage: Boolean = true) {
        runCatching {
            connectionsClient.stopAdvertising()
            connectionsClient.stopDiscovery()
            connectionsClient.stopAllEndpoints()
        }
        activeEndpointId = null
        activeEndpointName = null
        localPayloadSent = false
        remotePayloadMerged = false
        if (resetMessage) {
            _uiState.update {
                it.copy(
                    phase = SyncPhase.IDLE,
                    discoveredPeers = emptyList(),
                    pendingAuth = null,
                    connectedPeerName = null,
                    statusMessage = "Open Sync on both devices to transfer workouts over Wi-Fi or Wi-Fi Direct."
                )
            }
        }
    }

    private fun sendLocalSnapshot(endpointId: String) {
        scope.launch(Dispatchers.IO) {
            try {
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
                val bytes = json.encodeToString(envelope).encodeToByteArray()
                connectionsClient.sendPayload(endpointId, Payload.fromBytes(bytes))
                    .addOnSuccessListener {
                        localPayloadSent = true
                        maybeFinishSync()
                    }
                    .addOnFailureListener { e ->
                        _uiState.update {
                            it.copy(
                                phase = SyncPhase.ERROR,
                                statusMessage = "Failed to send workouts: ${e.localizedMessage ?: "transfer error"}"
                            )
                        }
                    }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        phase = SyncPhase.ERROR,
                        statusMessage = "Sync preparation error: ${e.localizedMessage ?: "unknown"}"
                    )
                }
            }
        }
    }

    private suspend fun handleIncomingEnvelope(bytes: ByteArray) {
        try {
            val remote = json.decodeFromString<SyncEnvelope>(bytes.decodeToString())
            val localSnapshot = LocalDatabaseSnapshot(
                exercises = database.exerciseDao().getAllIncludingDeleted(),
                sessions = database.workoutSessionDao().getAllIncludingDeleted(),
                setLogs = database.setLogDao().getAllIncludingDeleted()
            )
            val now = System.currentTimeMillis()
            val plan = SyncMergeEngine.computeMerge(localSnapshot, remote, mergeTimestamp = now)

            database.withTransaction {
                if (plan.exercisesToUpsert.isNotEmpty()) {
                    database.exerciseDao().upsertAll(plan.exercisesToUpsert)
                }
                if (plan.sessionsToUpsert.isNotEmpty()) {
                    database.workoutSessionDao().upsertAll(plan.sessionsToUpsert)
                }
                if (plan.setLogsToUpsert.isNotEmpty()) {
                    database.setLogDao().upsertAll(plan.setLogsToUpsert)
                }
            }
            repository.recordSyncPeer(remote.deviceId, remote.deviceName, now)

            val summary = "Synced with ${remote.deviceName}: " +
                "${plan.mergedSessionsCount} sessions, ${plan.mergedSetLogsCount} sets, ${plan.mergedExercisesCount} exercises updated."
            remotePayloadMerged = true
            _uiState.update {
                it.copy(
                    lastResultSummary = summary,
                    statusMessage = summary
                )
            }
            maybeFinishSync()
        } catch (e: Exception) {
            _uiState.update {
                it.copy(
                    phase = SyncPhase.ERROR,
                    statusMessage = "Could not merge incoming data: ${e.localizedMessage ?: "invalid payload"}"
                )
            }
        }
    }

    private fun maybeFinishSync() {
        if (localPayloadSent && remotePayloadMerged) {
            _uiState.update {
                it.copy(phase = SyncPhase.COMPLETED)
            }
            activeEndpointId?.let { id ->
                runCatching { connectionsClient.disconnectFromEndpoint(id) }
            }
            runCatching {
                connectionsClient.stopAdvertising()
                connectionsClient.stopDiscovery()
            }
        }
    }

    companion object {
        const val SERVICE_ID = "com.nofluffgym.nearby.sync.v1"
    }
}
