package com.stackpad.app.domain.export

import com.stackpad.app.data.model.TextLevel
import com.stackpad.app.domain.blocks.BlockTone
import com.stackpad.app.data.model.TextSpan

/** One drawable piece of a note when it is rendered as an image or a PDF page. */
sealed interface DocItem {
    /** Note title or a heading level of a text block. */
    data class Heading(val level: TextLevel, val text: String, val spans: List<TextSpan> = emptyList()) : DocItem

    data class Paragraph(val text: String, val spans: List<TextSpan> = emptyList()) : DocItem

    /** A list row. [marker] is `•`, `1.` or `a.`; [markerChars] is the longest marker in its list, which sets the marker column's width. */
    data class Row(val marker: String, val text: String, val markerChars: Int = marker.length, val indent: Int = 0) : DocItem

    /** A whole checklist, drawn as one green card with real boxes. */
    data class Checklist(val title: String, val tasks: List<Task>) : DocItem {
        data class Task(val text: String, val done: Boolean)
    }

    data class Quote(val text: String) : DocItem

    /** Prompt and code blocks on a tinted card; code is drawn monospaced. */
    data class Code(val text: String, val tone: BlockTone = BlockTone.CODE) : DocItem

    /** A link card; [image] is the saved preview picture (media file name) when pictures are included. */
    data class Link(val title: String, val url: String, val image: String? = null) : DocItem

    /** Empty space of [units] (1 unit = 1 dp of the app) between two items, such as under the title. */
    data class Gap(val units: Int) : DocItem

    data class Image(val fileName: String) : DocItem

    data class Table(val rows: List<List<String>>) : DocItem

    data class Audio(val label: String) : DocItem

    data object Divider : DocItem

    /** An empty text block: one blank line of space, as in the note. */
    data object Spacer : DocItem

    /** A small muted line (word count and dates, tags, footer). */
    data class Meta(val text: String, val centered: Boolean = false) : DocItem
}
