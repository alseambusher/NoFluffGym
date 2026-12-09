package com.nofluffgym.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.nofluffgym.data.local.entity.SyncPeerEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SyncPeerDao {
    @Query("SELECT * FROM sync_peers ORDER BY lastSyncedAt DESC")
    fun observePeers(): Flow<List<SyncPeerEntity>>

    @Query("SELECT * FROM sync_peers WHERE deviceId = :deviceId LIMIT 1")
    suspend fun getPeer(deviceId: String): SyncPeerEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(peer: SyncPeerEntity)
}
