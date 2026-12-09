package com.stackpad.app.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface PairedDeviceDao {
    @Query("SELECT * FROM paired_devices ORDER BY pairedAt DESC")
    fun observeAll(): Flow<List<PairedDeviceEntity>>

    @Query("SELECT * FROM paired_devices WHERE deviceId = :deviceId")
    suspend fun get(deviceId: String): PairedDeviceEntity?

    @Upsert
    suspend fun upsert(device: PairedDeviceEntity)

    @Query("UPDATE paired_devices SET lastSyncAt = :at WHERE deviceId = :deviceId")
    suspend fun setLastSync(deviceId: String, at: Long)

    @Query("UPDATE paired_devices SET addresses = :addresses, port = :port WHERE deviceId = :deviceId")
    suspend fun setAddress(deviceId: String, addresses: String, port: Int)

    @Query("DELETE FROM paired_devices WHERE deviceId = :deviceId")
    suspend fun delete(deviceId: String)
}
