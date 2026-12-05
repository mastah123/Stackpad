package com.stackpad.app.domain

import com.stackpad.app.domain.export.ImageSlices
import org.junit.Assert.assertEquals
import org.junit.Test

class ImageSlicesTest {
    @Test
    fun shortNoteIsOneSlice() {
        assertEquals(listOf(0, 500), ImageSlices.cuts(500, listOf(10, 200), 1000))
    }

    @Test
    fun cutsBetweenBlocksWhenPossible() {
        assertEquals(listOf(0, 900, 1800), ImageSlices.cuts(1800, listOf(0, 300, 900, 1500), 1000))
    }

    @Test
    fun cutsAtTheLimitInsideAVeryTallBlock() {
        assertEquals(listOf(0, 1000, 2000, 2500), ImageSlices.cuts(2500, listOf(0), 1000))
    }

    @Test
    fun everySliceIsWithinTheLimit() {
        val cuts = ImageSlices.cuts(9999, (0..9999 step 700).toList(), 1000)
        cuts.zipWithNext().forEach { (a, b) -> assertEquals(true, b - a in 1..1000) }
        assertEquals(9999, cuts.last())
    }
}
