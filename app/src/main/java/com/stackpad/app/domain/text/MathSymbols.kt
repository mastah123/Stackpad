package com.stackpad.app.domain.text

/** The groups of the Math chip, each with the symbols it types. */
enum class MathGroup(val symbols: List<String>) {
    OPERATORS(listOf("+", "−", "×", "÷", "±", "∓", "=", "·", "∗", "/", "(", ")", "√", "∛", "∜", "π", "∞", "%")),
    COMPARE(listOf("=", "≠", "≈", "≡", "<", ">", "≤", "≥", "≪", "≫", "∝", "∼")),
    GREEK(listOf("α", "β", "γ", "δ", "ε", "θ", "λ", "μ", "π", "ρ", "σ", "τ", "φ", "ω", "Δ", "Σ", "Φ", "Ψ", "Ω")),
    CALCULUS(listOf("∑", "∏", "∫", "∮", "∂", "∇", "∆", "′", "″", "∞", "lim")),
    SETS(listOf("∈", "∉", "⊂", "⊆", "⊃", "∪", "∩", "∅", "∀", "∃", "¬", "∧", "∨", "⇒", "⇔")),
    ARROWS(listOf("→", "←", "↔", "↑", "↓", "⇒", "⇐", "⇔", "↦")),
    SPECIAL(listOf("°", "‰", "½", "¼", "¾", "²", "³", "∠", "⊥", "∥", "…", "•", "©", "®", "™", "§", "¶", "†")),
}

object MathSymbols {
    /** [text] with [symbol] replacing the selection `[start, end)`, and where the caret goes. */
    fun insert(text: String, start: Int, end: Int, symbol: String): Pair<String, Int> {
        val from = start.coerceIn(0, text.length)
        val to = end.coerceIn(from, text.length)
        return (text.substring(0, from) + symbol + text.substring(to)) to (from + symbol.length)
    }
}
