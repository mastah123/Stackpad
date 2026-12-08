package com.stackpad.app.domain.sync

import java.util.concurrent.TimeUnit

/** How long a deletion is remembered so it can still reach a device that was offline. */
object TombstonePolicy {
    const val RETENTION_DAYS = 90

    /** Deletions made at or before this moment are forgotten. */
    fun cutoff(now: Long): Long = now - TimeUnit.DAYS.toMillis(RETENTION_DAYS.toLong())
}

/** What a deleted thing was. The spelling is shared with the desktop app. */
enum class TombstoneKind(val wire: String) {
    NOTE("note"),
    FOLDER("folder"),
}
