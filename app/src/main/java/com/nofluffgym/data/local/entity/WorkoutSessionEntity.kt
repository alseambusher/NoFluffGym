package com.nofluffgym.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "workout_sessions")
data class WorkoutSessionEntity(
    @PrimaryKey val id: String,
    val startedAt: Long,
    val endedAt: Long? = null,
    val notes: String? = null,
    val originDeviceId: String = "",
    val updatedAt: Long,
    val deletedAt: Long? = null
)
