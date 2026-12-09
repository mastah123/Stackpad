package com.stackpad.app.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/** A desktop this phone has paired with. Pairing is remembered until the user removes it. */
@Entity(tableName = "paired_devices")
data class PairedDeviceEntity(
    @PrimaryKey val deviceId: String,
    val name: String,
    /** SHA-256 of the device's certificate; later connections must present the same one. */
    val fingerprint: String,
    val pairedAt: Long,
    /** When the last sync with it finished, or null if none has. */
    val lastSyncAt: Long? = null,
    /** Where the desktop was last reached: addresses separated by newlines, and the port. */
    @ColumnInfo(defaultValue = "''") val addresses: String = "",
    @ColumnInfo(defaultValue = "0") val port: Int = 0,
)
