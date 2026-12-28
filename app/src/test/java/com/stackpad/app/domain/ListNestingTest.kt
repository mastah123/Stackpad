package com.stackpad.app.domain

import com.stackpad.app.data.model.ListItem
import com.stackpad.app.data.model.ListKind
import com.stackpad.app.domain.text.ListNesting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ListNestingTest {
    private fun items(vararg indents: Int) = indents.mapIndexed { i, d -> ListItem("i$i", "t$i", indent = d) }

    @Test fun numbersRestartUnderEachParent() {
        val labels = ListNesting.labels(ListKind.NUMBERED, items(0, 1, 1, 0, 1))
        assertEquals(listOf("1.", "1.", "2.", "2.", "1."), labels)
    }

    @Test fun firstItemCannotBeIndented() = assertFalse(ListNesting.canIndent(items(0, 0), 0))

    @Test fun itemCanGoOneLevelBelowThePreviousOnly() {
        val list = items(0, 0, 0)
        assertTrue(ListNesting.canIndent(list, 1))
        val nested = ListNesting.indent(list, 1)
        assertEquals(listOf(0, 1, 0), nested.map { it.indent })
        assertFalse(ListNesting.canIndent(nested, 1))
        assertTrue(ListNesting.canIndent(nested, 2))
    }

    @Test fun movingAParentMovesItsChildren() {
        val list = items(0, 0, 1, 1, 0)
        assertEquals(listOf(0, 1, 2, 2, 0), ListNesting.indent(list, 1).map { it.indent })
        assertEquals(listOf(0, 0, 1, 0), ListNesting.outdent(items(0, 1, 2, 0), 1).map { it.indent })
    }

    @Test fun depthIsLimited() {
        val deep = items(0, 1, 2, 3, 4, 4)
        assertFalse(ListNesting.canIndent(deep, 5))
        assertEquals(deep, ListNesting.indent(deep, 5))
    }

    @Test fun outdentAtTopDoesNothing() = assertEquals(items(0, 0), ListNesting.outdent(items(0, 0), 1))

    @Test fun checkboxLabelsShowTicks() {
        val list = listOf(ListItem("a", "x", checked = true), ListItem("b", "y", indent = 1))
        assertEquals(listOf("[x]", "[ ]"), ListNesting.labels(ListKind.CHECKBOX, list))
    }

    @Test fun unlistKeepsItemsAboveAndStraightensItemsBelow() {
        val list = items(0, 1, 2, 1, 0)
        val split = ListNesting.unlist(list, 1)!!
        assertEquals(listOf("i0"), split.before.map { it.id })
        assertEquals("i1", split.item.id)
        // Below: the old level 2 item becomes the first (top level), the level 1 and 0 items keep fitting.
        assertEquals(listOf("i2", "i3", "i4"), split.after.map { it.id })
        assertEquals(listOf(0, 1, 0), split.after.map { it.indent })
    }

    @Test fun unlistOfFirstAndLastItem() {
        val list = items(0, 0)
        assertEquals(emptyList<ListItem>(), ListNesting.unlist(list, 0)!!.before)
        assertEquals(listOf("i1"), ListNesting.unlist(list, 0)!!.after.map { it.id })
        assertEquals(emptyList<ListItem>(), ListNesting.unlist(list, 1)!!.after)
    }

    @Test fun unlistOutOfRangeDoesNothing() = assertEquals(null, ListNesting.unlist(items(0), 3))
}
