package com.stackpad.app.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * 6 -> 7 (app 2.23.0): a paired desktop remembers where it was last reached (addresses and port),
 * so "Sync now" works without scanning again.
 */
val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE paired_devices ADD COLUMN addresses TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE paired_devices ADD COLUMN port INTEGER NOT NULL DEFAULT 0")
    }
}
