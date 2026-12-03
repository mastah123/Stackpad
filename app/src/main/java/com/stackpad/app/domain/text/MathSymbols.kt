package com.stackpad.app.domain.text

/** The symbols of the Math chip: powers, roots, comparisons, Greek letters, sets and arrows. */
object MathSymbols {
    val ALL: List<String> = listOf(
        "²", "³", "ⁿ", "₁", "₂", "√", "∛", "π", "∞", "±", "×", "÷", "=", "≠", "≈", "≤", "≥", "<", ">",
        "°", "%", "½", "¼", "¾", "∑", "∏", "∫", "∂", "∆", "∇",
        "α", "β", "γ", "δ", "θ", "λ", "μ", "σ", "φ", "ω", "Ω",
        "→", "←", "↔", "⇒", "⇔", "∈", "∉", "⊂", "∪", "∩", "∀", "∃", "¬", "∧", "∨", "∠", "⊥", "∥", "…",
    )

    /** [text] with [symbol] replacing the selection `[start, end)`, and where the caret goes. */
    fun insert(text: String, start: Int, end: Int, symbol: String): Pair<String, Int> {
        val from = start.coerceIn(0, text.length)
        val to = end.coerceIn(from, text.length)
        return (text.substring(0, from) + symbol + text.substring(to)) to (from + symbol.length)
    }
}
