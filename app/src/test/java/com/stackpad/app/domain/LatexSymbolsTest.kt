package com.stackpad.app.domain

import com.stackpad.app.domain.text.LatexSymbols
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LatexSymbolsTest {
    private val d = "$"

    private fun inline(math: String) = "$d$math$d"

    @Test fun powersAndGreek() =
        assertEquals("Energy is E = mc² and α + β", LatexSymbols.convert("Energy is ${inline("E = mc^2")} and ${inline("\\alpha + \\beta")}"))

    @Test fun fractionOfWords() = assertEquals("x = (a + b)/2", LatexSymbols.convert(inline("x = \\frac{a + b}{2}")))
    @Test fun simpleFraction() = assertEquals("a/b", LatexSymbols.convert("\\(\\frac{a}{b}\\)"))
    @Test fun squareRoot() = assertEquals("√(x+1) ≤ 3", LatexSymbols.convert(inline("\\sqrt{x+1} \\leq 3")))
    @Test fun displayMath() = assertEquals("Sum:\n∑ᵢ₌₁ⁿ xᵢ", LatexSymbols.convert("Sum:\n$d$d\\sum_{i=1}^{n} x_i$d$d"))
    @Test fun subscriptThatCannotBeMapped() = assertEquals("x_ab", LatexSymbols.convert(inline("x_{ab}")))

    @Test fun moneyIsLeftAlone() {
        val text = "It costs ${d}5 and then ${d}6 more."
        assertFalse(LatexSymbols.hasMath(text))
        assertEquals(text, LatexSymbols.convert(text))
    }

    @Test fun textWithoutMathIsUnchanged() = assertEquals("plain text", LatexSymbols.convert("plain text"))
    @Test fun bracketDisplay() = assertEquals("∫ f(x) dx", LatexSymbols.convert("\\[ \\int f(x)\\, dx \\]"))
    @Test fun wrappersKeepTheirText() = assertEquals("speed = d/t", LatexSymbols.convert(inline("\\text{speed} = \\frac{d}{t}")))

    @Test fun detectsMath() {
        assertTrue(LatexSymbols.hasMath("a ${inline("x")} b"))
        assertTrue(LatexSymbols.hasMath("\\(x\\)"))
    }
}
