package com.stackpad.app.domain.export

import com.stackpad.app.data.model.AudioBlock
import com.stackpad.app.data.model.Block
import com.stackpad.app.data.model.ChecklistBlock
import com.stackpad.app.data.model.CodeBlock
import com.stackpad.app.data.model.DividerBlock
import com.stackpad.app.data.model.ImageBlock
import com.stackpad.app.data.model.LinkBlock
import com.stackpad.app.data.model.ListBlock
import com.stackpad.app.data.model.ListKind
import com.stackpad.app.domain.text.HeadingSpans
import com.stackpad.app.data.model.ListItem
import com.stackpad.app.data.model.Note
import com.stackpad.app.data.model.PromptBlock
import com.stackpad.app.data.model.QuoteBlock
import com.stackpad.app.data.model.SheetBlock
import com.stackpad.app.data.model.SpanType
import com.stackpad.app.data.model.TextBlock
import com.stackpad.app.data.model.TextLevel
import com.stackpad.app.data.model.TextSpan
import com.stackpad.app.data.model.isBlank
import com.stackpad.app.domain.formula.SheetEvaluator
import com.stackpad.app.domain.text.ListNesting
import com.stackpad.app.domain.text.isBullet
import com.stackpad.app.domain.text.TextRuns
import com.stackpad.app.util.formatDuration

/** How a note is turned into text for sharing. */
enum class ExportFormat { MARKDOWN, PLAIN }

/**
 * Turns a note into shareable text. Images and audio cannot travel as text, so they appear as
 * short placeholders such as `[Image]`. Table formulas are replaced by their results.
 */
object NoteExporter {

    /** Exports just [blocks], without a title (used to copy a selection). */
    fun exportBlocks(blocks: List<Block>, format: ExportFormat): String =
        export(Note(id = "", title = "", blocks = blocks, pinned = false, createdAt = 0, updatedAt = 0), format)

    /**
     * [imagePath] gives a picture's relative file path for Markdown (an archive that includes the
     * pictures); without it, or when it returns null, pictures stay a placeholder.
     */
    fun export(note: Note, format: ExportFormat, imagePath: ((ImageBlock) -> String?)? = null): String {
        val markdown = format == ExportFormat.MARKDOWN
        val parts = ArrayList<Part>()

        if (note.title.isNotBlank()) {
            parts += Part(if (markdown) "# ${note.title.trim()}" else note.title.trim(), Kind.OTHER)
        }
        TextRuns.expand(note.blocks).forEach { block ->
            when {
                // Markdown keeps an empty line of the note as a blank line; plain text has always dropped them.
                markdown && block is TextBlock && block.text.isBlank() -> parts += Part("", Kind.GAP)
                block.isBlank() -> Unit
                else -> {
                    // In Markdown only a normal line joins the line above it; a heading stands apart.
                    val joinsLines = if (markdown) block is TextBlock && block.level == TextLevel.PARAGRAPH else block is TextBlock
                    parts += Part(render(block, markdown, imagePath), if (joinsLines) Kind.LINE else Kind.OTHER)
                }
            }
        }

        // Lines of one paragraph stay together (a hard break in Markdown); everything else is a paragraph of its own.
        val lineBreak = if (markdown) "  \n" else "\n"
        val out = StringBuilder()
        var previous: Part? = null
        var gap = false
        for (part in parts) {
            if (part.kind == Kind.GAP) {
                if (previous != null) gap = true
                continue
            }
            if (previous != null) {
                out.append(if (!gap && part.kind == Kind.LINE && previous.kind == Kind.LINE) lineBreak else "\n\n")
            }
            out.append(part.text)
            previous = part
            gap = false
        }
        return out.toString().trim()
    }

    private enum class Kind { LINE, OTHER, GAP }

    private class Part(val text: String, val kind: Kind)

    private fun render(block: Block, markdown: Boolean, imagePath: ((ImageBlock) -> String?)?): String = when (block) {
        is TextBlock -> renderText(block, markdown)
        is ListBlock -> renderList(block, markdown)
        is ChecklistBlock -> renderChecklist(block, markdown)
        is ImageBlock -> when {
            markdown && imagePath?.invoke(block) != null -> "![Image](${imagePath(block)})"
            markdown -> "*[Image]*"
            else -> "[Image]"
        }
        is SheetBlock -> renderSheet(block, markdown)
        is AudioBlock -> "[Audio note ${formatDuration(block.durationMs)}]"
        is LinkBlock -> renderLink(block, markdown)
        is PromptBlock -> if (markdown) fenced(block.text) else block.text.trim()
        is CodeBlock -> if (markdown) fenced(block.text) else block.text.trimEnd()
        is QuoteBlock -> block.text.trim().lines().joinToString("\n") { "> $it" }
        is DividerBlock -> "---"
    }

    private fun renderText(block: TextBlock, markdown: Boolean): String {
        if (!markdown) return block.text
        val prefix = when (block.level) {
            TextLevel.PARAGRAPH -> ""
            TextLevel.H1 -> "# "
            TextLevel.H2 -> "## "
            TextLevel.H3 -> "### "
        }
        return prefix + applySpans(block.text, block.spans)
    }

    private fun renderList(block: ListBlock, markdown: Boolean): String =
        block.items.filter { it.text.isNotBlank() }.let { shown ->
            val labels = ListNesting.labels(block.kind, shown)
            shown.mapIndexed { index, item ->
                val marker = when {
                    !markdown -> labels[index]
                    block.kind.isBullet -> "-"
                    block.kind == ListKind.CHECKBOX -> "- " + labels[index]
                    else -> labels[index]
                }
                // Four spaces per level keep numbered sub-items nested in every Markdown reader.
                "${"    ".repeat(item.indent)}$marker ${itemText(item, markdown)}"
            }.joinToString("\n")
        }

    /** The item's text; in Markdown also its formatting, a heading as `## `. */
    private fun itemText(item: ListItem, markdown: Boolean): String {
        if (!markdown) return item.text.trim()
        val heading = item.spans.firstOrNull { HeadingSpans.isHeading(it.type) }?.type
        val prefix = when (heading) {
            SpanType.H1 -> "# "
            SpanType.H2 -> "## "
            SpanType.H3 -> "### "
            else -> ""
        }
        val others = item.spans.filterNot { HeadingSpans.isHeading(it.type) }
        return prefix + applySpans(item.text, others).trim()
    }

    private fun renderChecklist(block: ChecklistBlock, markdown: Boolean): String {
        val lines = ArrayList<String>()
        if (block.title.isNotBlank()) lines += if (markdown) "**${block.title.trim()}**" else block.title.trim()
        block.items.filter { it.text.isNotBlank() }.forEach { item ->
            val box = if (item.checked) "[x]" else "[ ]"
            val due = item.dueDate?.let { " (due $it)" }.orEmpty()
            lines += (if (markdown) "- " else "") + "$box ${item.text.trim()}$due"
        }
        return lines.joinToString("\n")
    }

    private fun renderSheet(block: SheetBlock, markdown: Boolean): String {
        val evaluator = SheetEvaluator(block.cells)
        val rows = block.cells.indices.map { r ->
            block.cells[r].indices.map { c -> evaluator.display(r, c).trim() }
        }.filter { row -> row.any { it.isNotEmpty() } }
        if (rows.isEmpty()) return ""
        if (!markdown) return rows.joinToString("\n") { it.joinToString(" | ") }

        val width = rows.maxOf { it.size }
        fun line(row: List<String>) =
            "| " + (0 until width).joinToString(" | ") { row.getOrElse(it) { "" }.replace("|", "\\|") } + " |"
        val separator = "| " + (0 until width).joinToString(" | ") { "---" } + " |"
        return (listOf(line(rows.first()), separator) + rows.drop(1).map(::line)).joinToString("\n")
    }

    private fun renderLink(block: LinkBlock, markdown: Boolean): String {
        val title = block.title.trim()
        val url = block.url.trim()
        return when {
            url.isEmpty() -> title
            title.isEmpty() -> url
            markdown -> "[$title]($url)"
            else -> "$title: $url"
        }
    }

    /** A code fence that is longer than any run of backticks inside the text. */
    private fun fenced(text: String): String {
        val longest = Regex("`+").findAll(text).maxOfOrNull { it.value.length } ?: 0
        val fence = "`".repeat(maxOf(3, longest + 1))
        return "$fence\n${text.trimEnd()}\n$fence"
    }

    /** Wraps styled ranges in Markdown markers (`**`, `*`, `~~`) and `<u>` for underline; characters that mean Markdown are escaped. */
    internal fun applySpans(text: String, spans: List<TextSpan>): String {
        if (text.isEmpty()) return text
        if (spans.isEmpty()) return escape(text)
        val valid = spans.map { TextSpan(it.start.coerceIn(0, text.length), it.end.coerceIn(0, text.length), it.type) }
            .filter { it.start < it.end }
        if (valid.isEmpty()) return escape(text)

        val cuts = (valid.flatMap { listOf(it.start, it.end) } + 0 + text.length).toSortedSet().toList()
        data class Segment(var start: Int, var end: Int, val styles: Set<SpanType>)
        val segments = ArrayList<Segment>()
        for (i in 0 until cuts.size - 1) {
            val start = cuts[i]
            val end = cuts[i + 1]
            val styles = valid.filter { it.start <= start && it.end >= end }.map { it.type }.toSet()
            val last = segments.lastOrNull()
            if (last != null && last.styles == styles) last.end = end else segments += Segment(start, end, styles)
        }

        return segments.joinToString("") { seg ->
            val piece = text.substring(seg.start, seg.end)
            if (seg.styles.isEmpty() || piece.isBlank()) return@joinToString piece
            val lead = piece.takeWhile { it.isWhitespace() }
            val trail = piece.takeLastWhile { it.isWhitespace() }
            var core = escape(piece.trim())
            if (SpanType.STRIKE in seg.styles) core = "~~$core~~"
            if (SpanType.ITALIC in seg.styles) core = "*$core*"
            if (SpanType.BOLD in seg.styles) core = "**$core**"
            if (SpanType.UNDERLINE in seg.styles) core = "<u>$core</u>"
            lead + core + trail
        }
    }

    /** Escapes `\\`, `*`, backticks, `~` and `_` at the edge of a word, so the text reads back the same. */
    internal fun escape(text: String): String {
        val sb = StringBuilder()
        text.forEachIndexed { i, c ->
            val intraword = c == '_' && i > 0 && i < text.lastIndex && text[i - 1].isLetterOrDigit() && text[i + 1].isLetterOrDigit()
            if ((c in "\\*`~" || c == '_') && !intraword) sb.append('\\')
            sb.append(c)
        }
        return sb.toString()
    }
}
