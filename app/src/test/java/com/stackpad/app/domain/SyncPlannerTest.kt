package com.stackpad.app.domain

import com.stackpad.app.domain.sync.ClockSkew
import com.stackpad.app.domain.sync.SyncAction
import com.stackpad.app.domain.sync.SyncContext
import com.stackpad.app.domain.sync.SyncEntry
import com.stackpad.app.domain.sync.SyncPlanner
import com.stackpad.app.domain.sync.TombstoneKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The same cases as the desktop app's plan tests, so both sides decide alike. */
class SyncPlannerTest {
    private fun live(id: String, at: Long, kind: TombstoneKind = TombstoneKind.NOTE) = SyncEntry(kind, id, at, false)
    private fun gone(id: String, at: Long) = SyncEntry(TombstoneKind.NOTE, id, at, true)
    private fun ctx(last: Long?, offset: Long = 0, local: String = "b", peer: String = "a") = SyncContext(last, offset, local, peer)

    private fun one(local: List<SyncEntry>, peer: List<SyncEntry>, c: SyncContext): Pair<SyncAction, Boolean>? {
        val steps = SyncPlanner.plan(local, peer, c)
        assertTrue(steps.size <= 1)
        return steps.firstOrNull()?.let { it.action to it.keepLocalVersion }
    }

    @Test
    fun onlyOneSideHasIt() {
        val c = ctx(null)
        assertEquals(SyncAction.PUSH to false, one(listOf(live("x", 5)), emptyList(), c))
        assertEquals(SyncAction.PULL to false, one(emptyList(), listOf(live("x", 5)), c))
    }

    @Test
    fun unknownDeletionsAreNotCopied() {
        val c = ctx(null)
        assertEquals(null, one(listOf(gone("x", 5)), emptyList(), c))
        assertEquals(null, one(emptyList(), listOf(gone("x", 5)), c))
        assertEquals(null, one(listOf(gone("x", 5)), listOf(gone("x", 9)), c))
    }

    @Test
    fun identicalEntriesNeedNothing() {
        assertEquals(null, one(listOf(live("x", 5)), listOf(live("x", 5)), ctx(1)))
    }

    @Test
    fun onlyTheChangedSideWinsEvenIfOlderOnTheClock() {
        val c = ctx(40, offset = 1000)
        assertEquals(SyncAction.PULL to false, one(listOf(live("x", 30)), listOf(live("x", 1050)), c))
        assertEquals(SyncAction.PUSH to false, one(listOf(live("x", 60)), listOf(live("x", 1030)), c))
    }

    @Test
    fun bothChangedNewestWinsAndLoserIsKept() {
        val c = ctx(10)
        assertEquals(SyncAction.PULL to true, one(listOf(live("x", 20)), listOf(live("x", 30)), c))
        assertEquals(SyncAction.PUSH to true, one(listOf(live("x", 30)), listOf(live("x", 20)), c))
        assertEquals(SyncAction.PULL to true, one(listOf(live("x", 20)), listOf(live("x", 30)), ctx(null)))
    }

    @Test
    fun deletionAgainstEditLaterWins() {
        val c = ctx(10)
        assertEquals(SyncAction.DELETE_LOCAL to false, one(listOf(live("x", 20)), listOf(gone("x", 30)), c))
        assertEquals(SyncAction.PUSH to true, one(listOf(live("x", 40)), listOf(gone("x", 30)), c))
        assertEquals(SyncAction.DELETE_PEER to false, one(listOf(gone("x", 30)), listOf(live("x", 20)), c))
        assertEquals(SyncAction.PULL to true, one(listOf(gone("x", 20)), listOf(live("x", 30)), c))
        assertEquals(SyncAction.DELETE_LOCAL to false, one(listOf(live("x", 10)), listOf(gone("x", 60)), ctx(50)))
    }

    @Test
    fun tiesPreferLive() {
        val c = ctx(10)
        assertEquals(SyncAction.PUSH to true, one(listOf(live("x", 20)), listOf(gone("x", 20)), c))
        assertEquals(SyncAction.PULL to true, one(listOf(gone("x", 20)), listOf(live("x", 20)), c))
    }

    @Test
    fun foldersAndNotesWithTheSameIdAreSeparate() {
        val steps = SyncPlanner.plan(listOf(live("x", 5)), listOf(live("x", 5, TombstoneKind.FOLDER)), ctx(null))
        assertEquals(2, steps.size)
        assertEquals(TombstoneKind.NOTE to SyncAction.PUSH, steps[0].kind to steps[0].action)
        assertEquals(TombstoneKind.FOLDER to SyncAction.PULL, steps[1].kind to steps[1].action)
    }

    @Test
    fun clockOffsetAndLimit() {
        assertEquals(0L, ClockSkew.offset(1000, 1050, 1100))
        assertEquals(60_000L, ClockSkew.offset(1000, 61_050, 1100))
        assertEquals(-60_000L, ClockSkew.offset(1000, -58_950, 1100))
        assertTrue(ClockSkew.isAcceptable(ClockSkew.MAX_SKEW_MS))
        assertTrue(!ClockSkew.isAcceptable(ClockSkew.MAX_SKEW_MS + 1))
    }
}
