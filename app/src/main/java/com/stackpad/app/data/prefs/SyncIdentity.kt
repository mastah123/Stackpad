package com.stackpad.app.data.prefs

import android.content.Context
import android.os.Build
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first
import java.util.UUID

/** Who this phone is when it syncs: a random id made once, and a name the desktop shows. */
class SyncIdentity(private val context: Context) {
    private val idKey = stringPreferencesKey("sync_device_id")

    suspend fun deviceId(): String {
        context.settingsDataStore.data.first()[idKey]?.let { return it }
        val fresh = UUID.randomUUID().toString()
        context.settingsDataStore.edit { prefs ->
            // Another caller may have written one in the meantime; keep the first.
            if (prefs[idKey] == null) prefs[idKey] = fresh
        }
        return context.settingsDataStore.data.first()[idKey] ?: fresh
    }

    fun deviceName(): String = Build.MODEL.orEmpty().ifBlank { "Android phone" }
}
