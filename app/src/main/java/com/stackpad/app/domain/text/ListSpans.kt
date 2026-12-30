package com.stackpad.app.domain.text

import com.stackpad.app.data.model.TextSpan

/** Keeps the formatting of a list item together with its text. */
object ListSpans {
    /**
     * Splits the spans of [text] where Enter cut it into [before] and [after]. A span over the cut
     * continues in both halves. When [before] and [after] are not exactly [text] (a multi-line paste),
     * the formatting is dropped rather than guessed.
     */
    fun split(text: String, spans: List<TextSpan>, before: String, after: String): Pair<List<TextSpan>, List<TextSpan>> {
        if (spans.isEmpty() || text != before + after) return emptyList<TextSpan>() to emptyList()
        val cut = before.length
        val head = spans.mapNotNull { span ->
            val end = minOf(span.end, cut)
            if (end > span.start) span.copy(end = end) else null
        }
        val tail = spans.mapNotNull { span ->
            val start = maxOf(span.start, cut)
            if (span.end > start) span.copy(start = start - cut, end = span.end - cut) else null
        }
        return head to tail
    }
}
