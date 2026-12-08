package com.stackpad.app.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert

@Dao
interface TombstoneDao {
    @Upsert
    suspend fun upsert(tombstone: TombstoneEntity)

    @Upsert
    suspend fun upsertAll(tombstones: List<TombstoneEntity>)

    /** Called when a note or folder with this id exists again. */
    @Query("DELETE FROM tombstones WHERE kind = :kind AND id = :id")
    suspend fun clear(kind: String, id: String)

    @Query("SELECT * FROM tombstones")
    suspend fun getAll(): List<TombstoneEntity>

    @Query("DELETE FROM tombstones WHERE deletedAt <= :cutoff")
    suspend fun deleteOlderThan(cutoff: Long): Int
}
