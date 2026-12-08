package com.stackpad.app.data.db

import androidx.room.Entity

/** A remembered deletion of a note or folder, so sync can tell a peer to delete it too. */
@Entity(tableName = "tombstones", primaryKeys = ["kind", "id"])
data class TombstoneEntity(
    /** See [com.stackpad.app.domain.sync.TombstoneKind.wire]. */
    val kind: String,
    val id: String,
    val deletedAt: Long,
)
