package com.stackpad.app.domain

import com.stackpad.app.domain.text.MathGroup
import com.stackpad.app.domain.text.ScriptMode
import com.stackpad.app.domain.text.ScriptText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScriptTextTest {
    @Test fun exponentsAreWrittenRaised() = assertEquals("x²⁺ⁿ", "x" + ScriptText.convert("2+n", ScriptMode.SUPER))
    @Test fun indexesAreWrittenLowered() = assertEquals("x₁₂ₙ", "x" + ScriptText.convert("12n", ScriptMode.SUB))
    @Test fun charactersWithoutSmallFormStayAsTheyAre() = assertEquals("₁Q", ScriptText.convert("1Q", ScriptMode.SUB))

    @Test fun typedCharacterIsConvertedWhereItWasTyped() {
        assertEquals("ab²c", ScriptText.convertInsertion("abc", "ab2c", ScriptMode.SUPER))
        assertEquals("x₃", ScriptText.convertInsertion("x", "x3", ScriptMode.SUB))
    }

    @Test fun nothingToConvertGivesNull() {
        assertNull(ScriptText.convertInsertion("ab", "ab ", ScriptMode.SUPER))
        assertNull(ScriptText.convertInsertion("abc", "ac", ScriptMode.SUPER))
    }

    @Test fun everyGroupHasSymbolsWithoutRepeats() {
        MathGroup.values().forEach { group ->
            assertTrue(group.symbols.isNotEmpty())
            assertEquals(group.symbols.size, group.symbols.distinct().size)
        }
    }
}
