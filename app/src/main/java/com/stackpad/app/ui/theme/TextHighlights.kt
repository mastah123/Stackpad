package com.stackpad.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontFamily
import com.stackpad.app.data.model.TextFont

/** Highlight colors for text blocks: yellow, green, blue, pink, purple, orange (index 1..6). */
object TextHighlights {
    private val swatches = listOf(
        Color(0xFFFFE066),
        Color(0xFF9AE6A0),
        Color(0xFF9CC7FF),
        Color(0xFFFFB3C7),
        Color(0xFFD1B8FF),
        Color(0xFFFFC08A),
    )

    /** The solid swatch for [index], or null for none or an unknown index. */
    fun swatch(index: Int): Color? = swatches.getOrNull(index - 1)

    /** The color drawn behind the text: translucent so the text stays readable in both themes. */
    @Composable
    fun background(index: Int): Color? {
        val swatch = swatch(index) ?: return null
        val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
        return swatch.copy(alpha = if (dark) 0.35f else 0.6f)
    }
}

/** Text colors for text blocks: red, orange, green, blue, purple, pink (index 1..6). */
object TextColors {
    private val light = listOf(
        Color(0xFFD32F2F), Color(0xFFE65100), Color(0xFF2E7D32),
        Color(0xFF1565C0), Color(0xFF6A1B9A), Color(0xFFC2185B),
    )
    private val dark = listOf(
        Color(0xFFFF8A80), Color(0xFFFFAB66), Color(0xFF81D985),
        Color(0xFF82B1FF), Color(0xFFCE93D8), Color(0xFFF48FB1),
    )

    /** The swatch shown in the menu for [index], or null for none or an unknown index. */
    fun swatch(index: Int): Color? = light.getOrNull(index - 1)

    /** The color the letters get: lighter in the dark theme so they stay readable. */
    @Composable
    fun text(index: Int): Color? {
        val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
        return (if (isDark) dark else light).getOrNull(index - 1)
    }
}

/** The font family for a text block's font choice, or null to keep the app font. */
fun TextFont.family(): FontFamily? = when (this) {
    TextFont.DEFAULT -> null
    TextFont.SERIF -> FontFamily.Serif
    TextFont.MONO -> FontFamily.Monospace
    TextFont.HANDWRITING -> FontFamily.Cursive
}
