package com.stackpad.app.domain.sync

/** One note or folder as a device knows it. A deleted one has [deleted] set and [updatedAt] is the deletion time. */
data class SyncEntry(val kind: TombstoneKind, val id: String, val updatedAt: Long, val deleted: Boolean)

enum class SyncAction { PUSH, PULL, DELETE_LOCAL, DELETE_PEER }

/**
 * [keepLocalVersion] is true for PUSH and PULL when both sides changed the item since the last
 * sync: whoever is replaced keeps their copy in the history first.
 */
data class SyncStep(val kind: TombstoneKind, val id: String, val action: SyncAction, val keepLocalVersion: Boolean)

data class SyncContext(
    /** When these two devices last finished a sync, on our clock; null for a first sync. */
    val lastSyncAt: Long?,
    /** How far the peer's clock is ahead of ours. */
    val peerClockOffsetMs: Long,
    val localDevice: String,
    val peerDevice: String,
)

/** Same rules as the desktop app's `stackpad-sync` plan, so both sides agree. */
object SyncPlanner {
    fun plan(local: List<SyncEntry>, peer: List<SyncEntry>, context: SyncContext): List<SyncStep> {
        val ours = local.associateBy { it.kind to it.id }
        val theirs = peer.associateBy { it.kind to it.id }
        val keys = (ours.keys + theirs.keys).sortedWith(compareBy({ it.first.ordinal }, { it.second }))
        return keys.mapNotNull { key ->
            decide(ours[key], theirs[key], context)?.let { (action, keep) -> SyncStep(key.first, key.second, action, keep) }
        }
    }

    private fun decide(ours: SyncEntry?, theirs: SyncEntry?, context: SyncContext): Pair<SyncAction, Boolean>? {
        if (ours == null && theirs == null) return null
        if (theirs == null) return if (ours!!.deleted) null else SyncAction.PUSH to false
        if (ours == null) return if (theirs.deleted) null else SyncAction.PULL to false
        if (ours.deleted && theirs.deleted) return null
        if (ours.deleted == theirs.deleted && ours.updatedAt == theirs.updatedAt) return null

        val theirTime = theirs.updatedAt - context.peerClockOffsetMs
        val last = context.lastSyncAt
        val ourChange = last == null || ours.updatedAt > last
        val theirChange = last == null || theirTime > last
        val weWin = when {
            ourChange && !theirChange -> true
            !ourChange && theirChange -> false
            ours.updatedAt != theirTime -> ours.updatedAt > theirTime
            ours.deleted != theirs.deleted -> !ours.deleted
            else -> context.localDevice > context.peerDevice
        }
        val both = ourChange && theirChange
        return when {
            weWin && !ours.deleted -> SyncAction.PUSH to both
            weWin -> SyncAction.DELETE_PEER to false
            !theirs.deleted -> SyncAction.PULL to both
            else -> SyncAction.DELETE_LOCAL to false
        }
    }
}

/** Handling two devices whose clocks disagree. */
object ClockSkew {
    const val MAX_SKEW_MS = 5 * 60 * 1000L

    /** How far the peer's clock is ahead of ours; the answer is assumed to have been made halfway. */
    fun offset(sentAt: Long, peerTime: Long, receivedAt: Long): Long = peerTime - (sentAt + (receivedAt - sentAt) / 2)

    fun isAcceptable(offsetMs: Long): Boolean = kotlin.math.abs(offsetMs) <= MAX_SKEW_MS
}
