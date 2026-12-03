package com.stackpad.app.domain.text

/**
 * Turns LaTeX math pasted from AI chats (`$x^2$`, `$$\frac{a}{b}$$`, `\( \alpha \)`, `\[ ... \]`)
 * into readable symbols (x², a/b, α). Only the math parts change; money like "$5 and $6" is left alone.
 */
object LatexSymbols {
    private val display = Regex("\\$\\$(.+?)\\$\\$", RegexOption.DOT_MATCHES_ALL)
    private val bracket = Regex("\\\\\\[(.+?)\\\\]", RegexOption.DOT_MATCHES_ALL)
    private val paren = Regex("\\\\\\((.+?)\\\\\\)", RegexOption.DOT_MATCHES_ALL)
    private val inline = Regex("(?<![\\\\$])\\$(?=\\S)([^$\\n]+?)(?<=\\S)\\$(?!\\$)")

    private val symbols = mapOf(
        "alpha" to "α", "beta" to "β", "gamma" to "γ", "delta" to "δ", "epsilon" to "ε", "varepsilon" to "ε",
        "zeta" to "ζ", "eta" to "η", "theta" to "θ", "vartheta" to "ϑ", "iota" to "ι", "kappa" to "κ",
        "lambda" to "λ", "mu" to "μ", "nu" to "ν", "xi" to "ξ", "pi" to "π", "rho" to "ρ", "sigma" to "σ",
        "tau" to "τ", "upsilon" to "υ", "phi" to "φ", "varphi" to "φ", "chi" to "χ", "psi" to "ψ", "omega" to "ω",
        "Gamma" to "Γ", "Delta" to "Δ", "Theta" to "Θ", "Lambda" to "Λ", "Xi" to "Ξ", "Pi" to "Π",
        "Sigma" to "Σ", "Phi" to "Φ", "Psi" to "Ψ", "Omega" to "Ω",
        "leq" to "≤", "le" to "≤", "geq" to "≥", "ge" to "≥", "neq" to "≠", "ne" to "≠", "approx" to "≈",
        "equiv" to "≡", "sim" to "∼", "propto" to "∝", "times" to "×", "div" to "÷", "cdot" to "·",
        "pm" to "±", "mp" to "∓", "infty" to "∞", "sum" to "∑", "prod" to "∏", "int" to "∫", "oint" to "∮",
        "partial" to "∂", "nabla" to "∇", "to" to "→", "rightarrow" to "→", "leftarrow" to "←",
        "leftrightarrow" to "↔", "Rightarrow" to "⇒", "Leftarrow" to "⇐", "Leftrightarrow" to "⇔",
        "implies" to "⇒", "iff" to "⇔", "mapsto" to "↦", "in" to "∈", "notin" to "∉", "subset" to "⊂",
        "subseteq" to "⊆", "supset" to "⊃", "cup" to "∪", "cap" to "∩", "emptyset" to "∅", "varnothing" to "∅",
        "forall" to "∀", "exists" to "∃", "neg" to "¬", "land" to "∧", "lor" to "∨", "wedge" to "∧", "vee" to "∨",
        "degree" to "°", "circ" to "∘", "angle" to "∠", "perp" to "⊥", "parallel" to "∥", "ldots" to "…",
        "dots" to "…", "cdots" to "⋯", "vdots" to "⋮", "ll" to "≪", "gg" to "≫", "star" to "⋆", "ast" to "∗",
        "prime" to "′", "hbar" to "ℏ", "ell" to "ℓ", "Re" to "ℜ", "Im" to "ℑ", "aleph" to "ℵ",
        "sin" to "sin", "cos" to "cos", "tan" to "tan", "log" to "log", "ln" to "ln", "exp" to "exp",
        "lim" to "lim", "min" to "min", "max" to "max", "det" to "det", "gcd" to "gcd", "sup" to "sup", "inf" to "inf",
        "quad" to " ", "qquad" to "  ", "," to " ", ";" to " ", ":" to " ", "!" to "", " " to " ",
        "{" to "{", "}" to "}", "%" to "%", "&" to "&", "#" to "#", "_" to "_", "\$" to "\$", "|" to "‖",
    )
    private val wrappers = setOf(
        "text", "mathrm", "mathbf", "mathit", "mathbb", "mathcal", "mathsf", "mathtt", "textbf", "textit",
        "operatorname", "boldsymbol", "vec", "hat", "bar", "tilde", "overline", "underline", "mbox",
    )
    private val drop = setOf("left", "right", "big", "Big", "bigg", "Bigg", "displaystyle", "limits", "nolimits")

    private val superscripts = mapOf(
        '0' to '⁰', '1' to '¹', '2' to '²', '3' to '³', '4' to '⁴', '5' to '⁵', '6' to '⁶', '7' to '⁷',
        '8' to '⁸', '9' to '⁹', '+' to '⁺', '-' to '⁻', '=' to '⁼', '(' to '⁽', ')' to '⁾', 'n' to 'ⁿ', 'i' to 'ⁱ',
    )
    private val subscripts = mapOf(
        '0' to '₀', '1' to '₁', '2' to '₂', '3' to '₃', '4' to '₄', '5' to '₅', '6' to '₆', '7' to '₇',
        '8' to '₈', '9' to '₉', '+' to '₊', '-' to '₋', '=' to '₌', '(' to '₍', ')' to '₎',
        'a' to 'ₐ', 'e' to 'ₑ', 'h' to 'ₕ', 'i' to 'ᵢ', 'j' to 'ⱼ', 'k' to 'ₖ', 'l' to 'ₗ', 'm' to 'ₘ',
        'n' to 'ₙ', 'o' to 'ₒ', 'p' to 'ₚ', 'r' to 'ᵣ', 's' to 'ₛ', 't' to 'ₜ', 'u' to 'ᵤ', 'v' to 'ᵥ', 'x' to 'ₓ',
    )

    /** True when [text] holds something [convert] would change. */
    fun hasMath(text: String): Boolean =
        text.indexOf('$') >= 0 && (display.containsMatchIn(text) || inline.containsMatchIn(text)) ||
            text.contains("\\(") || text.contains("\\[")

    /** [text] with every math part written as plain symbols. */
    fun convert(text: String): String {
        if (!hasMath(text)) return text
        var out = text
        out = display.replace(out) { math(it.groupValues[1]) }
        out = bracket.replace(out) { math(it.groupValues[1]) }
        out = paren.replace(out) { math(it.groupValues[1]) }
        out = inline.replace(out) { math(it.groupValues[1]) }
        return out
    }

    /**
     * For a paste (several characters inserted at once) that holds math: the edited text with the
     * math turned into symbols, and where the caret goes. Null when nothing should change.
     */
    fun convertPaste(oldText: String, newText: String, caret: Int): Pair<String, Int>? {
        val change = SpanEditing.diff(oldText, newText)
        if (change.inserted < 3) return null
        val inserted = newText.substring(change.prefix, change.newEnd)
        val converted = convert(inserted)
        if (converted == inserted) return null
        val text = newText.substring(0, change.prefix) + converted + newText.substring(change.newEnd)
        val newCaret = if (caret >= change.newEnd) caret - inserted.length + converted.length else caret.coerceAtMost(text.length)
        return text to newCaret
    }

    /** One formula as readable text. */
    fun math(source: String): String = Parser(source.trim()).parseAll().replace(Regex("[ \\t]{2,}"), " ").trim()

    private class Parser(private val s: String) {
        var i = 0

        fun parseAll(): String {
            val out = StringBuilder()
            while (i < s.length) out.append(next())
            return out.toString()
        }

        /** One unit: a command, a braced group, a character with its ^ and _ attached. */
        private fun next(): String {
            val base = atom()
            val sb = StringBuilder(base)
            while (i < s.length && (s[i] == '^' || s[i] == '_')) {
                val up = s[i] == '^'
                i++
                sb.append(script(arg(), up))
            }
            return sb.toString()
        }

        private fun atom(): String {
            val c = s[i]
            return when (c) {
                '{' -> { val inner = group(); inner }
                '}' -> { i++; "" }
                '\\' -> command()
                '~' -> { i++; " " }
                else -> { i++; c.toString() }
            }
        }

        private fun group(): String {
            i++ // {
            val start = i
            var depth = 1
            while (i < s.length && depth > 0) {
                when (s[i]) {
                    '\\' -> i++
                    '{' -> depth++
                    '}' -> depth--
                }
                i++
            }
            val end = if (depth == 0) i - 1 else i
            return Parser(s.substring(start, minOf(end, s.length))).parseAll()
        }

        /** The next argument of a command: a braced group or one character or command. */
        private fun arg(): String {
            while (i < s.length && s[i] == ' ') i++
            if (i >= s.length) return ""
            return when (s[i]) {
                '{' -> group()
                '\\' -> command()
                else -> { val c = s[i]; i++; c.toString() }
            }
        }

        private fun command(): String {
            i++ // backslash
            if (i >= s.length) return ""
            if (!s[i].isLetter()) { val key = s[i].toString(); i++; return if (key == "\\") "\n" else symbols[key] ?: key }
            val start = i
            while (i < s.length && s[i].isLetter()) i++
            val name = s.substring(start, i)
            return when {
                name == "frac" || name == "dfrac" || name == "tfrac" -> {
                    val top = arg(); val bottom = arg()
                    "${wrap(top)}/${wrap(bottom)}"
                }
                name == "sqrt" -> {
                    var index = ""
                    if (i < s.length && s[i] == '[') {
                        val close = s.indexOf(']', i)
                        if (close > 0) { index = Parser(s.substring(i + 1, close)).parseAll(); i = close + 1 }
                    }
                    val inner = arg()
                    val root = if (index == "3") "∛" else if (index == "4") "∜" else if (index.isNotEmpty()) "${script(index, true)}√" else "√"
                    root + wrap(inner)
                }
                name == "binom" -> "C(${arg()}, ${arg()})"
                name == "begin" || name == "end" -> { arg(); "" }
                name in drop -> { if (i < s.length && s[i] in "()[]|.") i++; "" }
                name in wrappers -> arg()
                else -> {
                    val symbol = symbols[name] ?: name
                    // "\pi r" reads as "πr": TeX ignores the space after a command.
                    if (symbol.length == 1 && symbol[0].code > 127 && symbol[0].isLetter() &&
                        i + 1 < s.length && s[i] == ' ' && s[i + 1].isLetter()
                    ) i++
                    symbol
                }
            }
        }

        private fun wrap(text: String): String =
            if (text.length <= 1 || text.all { it.isLetterOrDigit() || it == '.' } || (text.startsWith("(") && text.endsWith(")"))) text else "($text)"

        private fun script(text: String, up: Boolean): String {
            if (text.isEmpty()) return ""
            val map = if (up) superscripts else subscripts
            return if (text.all { it in map }) text.map { map.getValue(it) }.joinToString("")
            else (if (up) "^" else "_") + wrap(text)
        }
    }
}
