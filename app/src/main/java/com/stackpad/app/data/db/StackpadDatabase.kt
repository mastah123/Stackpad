package com.stackpad.app.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(entities = [
        NoteEntity::class,
        FolderEntity::class,
        NoteVersionEntity::class,
        TombstoneEntity::class,
        PairedDeviceEntity::class,
    ],
    version = 7, exportSchema = true)
abstract class StackpadDatabase : RoomDatabase() {
    abstract fun noteDao(): NoteDao
    abstract fun folderDao(): FolderDao
    abstract fun versionDao(): NoteVersionDao
    abstract fun tombstoneDao(): TombstoneDao
    abstract fun pairedDeviceDao(): PairedDeviceDao
}
