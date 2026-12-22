package com.stackpad.app.domain.text

/**
 * Finds hex colors typed in text (`#1A2B3C`, `#fff`) so the editor can show them in their own color.
 * Only the display changes; the text is never rewritten.
 */
object HexColors {

    /** A color found in text, covering `[start, end)`. [rgb] is `0xRRGGBB`. */
    data class HexMatch(val start: Int, val end: Int, val rgb: Int)

    // "#" not glued to a word, "&" (HTML entities) or another "#"; then 3 or 6 hex digits that end the word.
    private val hexRegex = Regex("""(?<![\p{L}\p{N}_#&])#([0-9a-fA-F]{6}|[0-9a-fA-F]{3})(?![\p{L}\p{N}_])""")

    fun find(text: String): List<HexMatch> {
        if ('#' !in text) return emptyList()
        return hexRegex.findAll(text).mapNotNull { match ->
            val digits = match.groupValues[1]
            // Plain numbers such as "#123" or "#404" (issue numbers) are not colors; "#000" and "#111" are.
            if (digits.length == 3 && digits.all { it.isDigit() } && digits.toSet().size > 1) return@mapNotNull null
            HexMatch(match.range.first, match.range.last + 1, parse(digits))
        }.toList()
    }

    private fun parse(digits: String): Int {
        val full = if (digits.length == 3) digits.map { "$it$it" }.joinToString("") else digits
        return full.toInt(16)
    }

    /** WCAG relative luminance of `0xRRGGBB`, 0 (black) to 1 (white). */
    fun luminance(rgb: Int): Double {
        fun channel(value: Int): Double {
            val c = value / 255.0
            return if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * channel((rgb shr 16) and 0xFF) + 0.7152 * channel((rgb shr 8) and 0xFF) + 0.0722 * channel(rgb and 0xFF)
    }

    /** Black or white (`0xRRGGBB`), whichever reads better on top of [rgb]. */
    fun readableTextOn(rgb: Int): Int {
        val lum = luminance(rgb)
        val onWhite = 1.05 / (lum + 0.05)
        val onBlack = (lum + 0.05) / 0.05
        return if (onBlack >= onWhite) 0x000000 else 0xFFFFFF
    }
}
