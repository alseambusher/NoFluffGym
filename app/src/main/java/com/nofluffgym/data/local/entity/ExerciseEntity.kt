package com.nofluffgym.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "exercises")
data class ExerciseEntity(
    @PrimaryKey val id: String,
    val name: String,
    val muscleGroup: String,
    val defaultRestSeconds: Int? = null,
    val updatedAt: Long,
    val deletedAt: Long? = null
)
