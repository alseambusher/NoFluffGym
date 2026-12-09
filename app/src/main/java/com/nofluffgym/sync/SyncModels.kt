package com.nofluffgym.sync

import com.nofluffgym.data.local.entity.ExerciseEntity
import com.nofluffgym.data.local.entity.SetLogEntity
import com.nofluffgym.data.local.entity.WorkoutSessionEntity
import kotlinx.serialization.Serializable

@Serializable
data class SyncEnvelope(
    val schemaVersion: Int = 1,
    val deviceId: String,
    val deviceName: String,
    val sentAt: Long,
    val exercises: List<ExerciseEntity>,
    val sessions: List<WorkoutSessionEntity>,
    val setLogs: List<SetLogEntity>
)

data class DiscoveredPeer(
    val endpointId: String,
    val endpointName: String
)

data class PendingConnectionAuth(
    val endpointId: String,
    val endpointName: String,
    val authDigits: String
)

enum class SyncPhase {
    IDLE,
    SEARCHING,
    AWAITING_CONFIRMATION,
    SYNCING,
    COMPLETED,
    ERROR
}

data class SyncUiState(
    val phase: SyncPhase = SyncPhase.IDLE,
    val discoveredPeers: List<DiscoveredPeer> = emptyList(),
    val pendingAuth: PendingConnectionAuth? = null,
    val connectedPeerName: String? = null,
    val statusMessage: String = "Open Sync on both devices to transfer workouts over Wi-Fi or Wi-Fi Direct.",
    val lastResultSummary: String? = null
)
