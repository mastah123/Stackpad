package com.stackpad.app.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "folders")
data class FolderEntity(
    @PrimaryKey val id: String,
    val name: String,
    val createdAt: Long,
    /** When the folder was last renamed (used by sync). */
    @ColumnInfo(defaultValue = "0") val updatedAt: Long = 0L,
)
