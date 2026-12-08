package com.stackpad.app.domain

import com.stackpad.app.domain.sync.TombstoneKind
import com.stackpad.app.domain.sync.TombstonePolicy
import org.junit.Assert.assertEquals
import java.util.concurrent.TimeUnit
import org.junit.Test

class TombstonePolicyTest {
    @Test
    fun deletionsAreKeptNinetyDays() {
        val day = TimeUnit.DAYS.toMillis(1)
        assertEquals(5L, TombstonePolicy.cutoff(90 * day + 5))
    }

    @Test
    fun kindsUseTheDesktopSpelling() {
        assertEquals("note", TombstoneKind.NOTE.wire)
        assertEquals("folder", TombstoneKind.FOLDER.wire)
    }
}
