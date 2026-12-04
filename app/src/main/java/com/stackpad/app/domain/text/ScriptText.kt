package com.stackpad.app.domain.text

/** Small raised (exponent) or lowered (index) writing, done with the Unicode characters ², ₂, ⁿ, ₙ. */
enum class ScriptMode { SUPER, SUB }

object ScriptText {
    val SUPERSCRIPTS: Map<Char, Char> = buildMap {
        "⁰¹²³⁴⁵⁶⁷⁸⁹".forEachIndexed { i, c -> put('0' + i, c) }
        put('+', '⁺'); put('-', '⁻'); put('−', '⁻'); put('=', '⁼'); put('(', '⁽'); put(')', '⁾')
        "ᵃᵇᶜᵈᵉᶠᵍʰⁱʲᵏˡᵐⁿᵒᵖ".forEachIndexed { i, c -> put('a' + i, c) }
        put('r', 'ʳ'); put('s', 'ˢ'); put('t', 'ᵗ'); put('u', 'ᵘ'); put('v', 'ᵛ'); put('w', 'ʷ')
        put('x', 'ˣ'); put('y', 'ʸ'); put('z', 'ᶻ')
    }

    val SUBSCRIPTS: Map<Char, Char> = buildMap {
        "₀₁₂₃₄₅₆₇₈₉".forEachIndexed { i, c -> put('0' + i, c) }
        put('+', '₊'); put('-', '₋'); put('−', '₋'); put('=', '₌'); put('(', '₍'); put(')', '₎')
        put('a', 'ₐ'); put('e', 'ₑ'); put('h', 'ₕ'); put('i', 'ᵢ'); put('j', 'ⱼ'); put('k', 'ₖ'); put('l', 'ₗ')
        put('m', 'ₘ'); put('n', 'ₙ'); put('o', 'ₒ'); put('p', 'ₚ'); put('r', 'ᵣ'); put('s', 'ₛ'); put('t', 'ₜ')
        put('u', 'ᵤ'); put('v', 'ᵥ'); put('x', 'ₓ')
    }

    private fun map(mode: ScriptMode) = if (mode == ScriptMode.SUPER) SUPERSCRIPTS else SUBSCRIPTS

    /** [text] with every character that has a small form written that way; others stay as they are. */
    fun convert(text: String, mode: ScriptMode): String {
        val table = map(mode)
        return text.map { table[it] ?: it }.joinToString("")
    }

    /**
     * For an edit that typed characters while [mode] is on: the new text with those characters turned
     * small. Every character maps to one character, so the caret does not move. Null when nothing changes.
     */
    fun convertInsertion(oldText: String, newText: String, mode: ScriptMode): String? {
        val change = SpanEditing.diff(oldText, newText)
        if (change.inserted < 1) return null
        val typed = newText.substring(change.prefix, change.newEnd)
        val converted = convert(typed, mode)
        if (converted == typed) return null
        return newText.substring(0, change.prefix) + converted + newText.substring(change.newEnd)
    }
}
