package com.stackpad.app.domain.text

import com.stackpad.app.data.model.ListItem
import com.stackpad.app.data.model.ListKind

/** Sub-lists: items are one flat list, each with an indent level, like an outline. */
object ListNesting {
    const val MAX_INDENT = 4

    /**
     * Markers for [items]. Numbers and letters restart under each parent, so nested items
     * count 1, 2, 3 again; checkboxes show their tick.
     */
    fun labels(kind: ListKind, items: List<ListItem>): List<String> {
        val counts = IntArray(MAX_INDENT + 1)
        return items.map { item ->
            val level = item.indent.coerceIn(0, MAX_INDENT)
            val index = counts[level]
            counts[level] = index + 1
            for (deeper in level + 1..MAX_INDENT) counts[deeper] = 0
            ListMarkers.label(kind, index, item.checked)
        }
    }

    /** An item may sit at most one level below the item before it. */
    fun canIndent(items: List<ListItem>, index: Int): Boolean {
        if (index <= 0 || index >= items.size) return false
        val item = items[index]
        return item.indent <= items[index - 1].indent && subtreeMax(items, index) < MAX_INDENT
    }

    fun canOutdent(items: List<ListItem>, index: Int): Boolean = items.getOrNull(index)?.let { it.indent > 0 } == true

    /** One level deeper for the item and the sub-items under it; the list is unchanged when not allowed. */
    fun indent(items: List<ListItem>, index: Int): List<ListItem> = shift(items, index, +1, canIndent(items, index))

    /** One level shallower for the item and the sub-items under it. */
    fun outdent(items: List<ListItem>, index: Int): List<ListItem> = shift(items, index, -1, canOutdent(items, index))

    /** A list cut around one item: what stays above it, the item itself and what follows it. */
    data class Unlisted(val before: List<ListItem>, val item: ListItem, val after: List<ListItem>)

    /**
     * Takes the item at [index] out of the list. The items after it become a list of their own, so
     * their first item is moved to the top level and no item is nested deeper than the one above it.
     */
    fun unlist(items: List<ListItem>, index: Int): Unlisted? {
        val item = items.getOrNull(index) ?: return null
        var above = -1
        val after = items.drop(index + 1).map {
            val indent = minOf(it.indent, above + 1)
            above = indent
            it.copy(indent = indent)
        }
        return Unlisted(items.take(index), item, after)
    }

    private fun subtreeEnd(items: List<ListItem>, index: Int): Int {
        var end = index + 1
        while (end < items.size && items[end].indent > items[index].indent) end++
        return end
    }

    private fun subtreeMax(items: List<ListItem>, index: Int): Int =
        (index until subtreeEnd(items, index)).maxOf { items[it].indent }

    private fun shift(items: List<ListItem>, index: Int, by: Int, allowed: Boolean): List<ListItem> {
        if (!allowed) return items
        val end = subtreeEnd(items, index)
        return items.mapIndexed { i, item -> if (i in index until end) item.copy(indent = (item.indent + by).coerceIn(0, MAX_INDENT)) else item }
    }
}
