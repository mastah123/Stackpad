package com.stackpad.app.domain

import com.stackpad.app.domain.text.FormatSpans
import com.stackpad.app.domain.text.HexColors
import com.stackpad.app.data.model.SpanType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HexColorsTest {
    @Test
    fun findsSixAndThreeDigitColors() {
        val text = "brand #FF5733 and #0af, done"
        val found = HexColors.find(text)
        assertEquals(2, found.size)
        assertEquals("#FF5733", text.substring(found[0].start, found[0].end))
        assertEquals(0xFF5733, found[0].rgb)
        assertEquals("#0af", text.substring(found[1].start, found[1].end))
        assertEquals(0x00AAFF, found[1].rgb)
    }

    @Test
    fun colorAtTheEndOrStartOfTextCounts() {
        assertEquals(1, HexColors.find("#ffffff").size)
        assertEquals(1, HexColors.find("x #000").size)
        assertEquals(1, HexColors.find("(#abc)").size)
    }

    @Test
    fun leavesNumbersWordsAndEntitiesAlone() {
        assertEquals(0, HexColors.find("see issue #123 and #404").size)
        assertEquals(0, HexColors.find("#ff573 and #ff57333 and #ffgg00").size)
        assertEquals(0, HexColors.find("a#abc and &#123abc; and ##abc").size)
        assertEquals(0, HexColors.find("no hash here ff5733").size)
        assertEquals(0, HexColors.find("#hashtag").size)
    }

    @Test
    fun repeatedDigitShortColorsCount() {
        assertEquals(2, HexColors.find("#000 #111").size)
    }

    @Test
    fun textTurnsLightOnDarkAndDarkOnLight() {
        assertEquals(0xFFFFFF, HexColors.readableTextOn(0x000000))
        assertEquals(0xFFFFFF, HexColors.readableTextOn(0x1A237E))
        assertEquals(0x000000, HexColors.readableTextOn(0xFFFFFF))
        assertEquals(0x000000, HexColors.readableTextOn(0xFFE066))
    }

    @Test
    fun luminanceRunsFromBlackToWhite() {
        assertEquals(0.0, HexColors.luminance(0x000000), 1e-9)
        assertEquals(1.0, HexColors.luminance(0xFFFFFF), 1e-6)
        assertTrue(HexColors.luminance(0x808080) in 0.2..0.25)
    }

    @Test
    fun textColorIsAPickOneGroup() {
        assertEquals(SpanType.COLOR_3, FormatSpans.colorType(3))
        assertEquals(3, FormatSpans.colorIndex(SpanType.COLOR_3))
        assertEquals(null, FormatSpans.colorType(0))
        assertEquals(0, FormatSpans.colorIndex(null))
        val spans = FormatSpans.setInline(emptyList(), 0, 5, FormatSpans.COLORS, SpanType.COLOR_1)
        val changed = FormatSpans.setInline(spans, 0, 5, FormatSpans.COLORS, SpanType.COLOR_2)
        assertEquals(listOf(SpanType.COLOR_2), changed.map { it.type })
    }
}
