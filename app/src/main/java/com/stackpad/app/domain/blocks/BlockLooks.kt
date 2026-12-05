package com.stackpad.app.domain.blocks

/** Opaque 0xAARRGGBB colors of a card: fill, optional outline, label/icon and text. */
class BlockPaint(val container: Int, val border: Int?, val label: Int, val content: Int)

/**
 * The own looks of quote (cream), prompt (lavender) and code (dark navy) blocks. Shared by the editor
 * and by the image and PDF export so a card has the same colors in both.
 */
object BlockLooks {
    fun of(tone: BlockTone, dark: Boolean): BlockPaint? = when (tone) {
        BlockTone.QUOTE ->
            if (dark) BlockPaint(0xFF3D3417.toInt(), 0xFF6B5A24.toInt(), 0xFFF2CF66.toInt(), 0xFFF3EBD0.toInt())
            else BlockPaint(0xFFFFF1C9.toInt(), 0xFFF0D98C.toInt(), 0xFF9A6B00.toInt(), 0xFF3B3320.toInt())
        BlockTone.PROMPT ->
            if (dark) BlockPaint(0xFF33295A.toInt(), 0xFF54458F.toInt(), 0xFFC4B3FF.toInt(), 0xFFECE6FF.toInt())
            else BlockPaint(0xFFEADFFA.toInt(), 0xFFD2C0F0.toInt(), 0xFF6C4FBF.toInt(), 0xFF2A2250.toInt())
        BlockTone.CODE ->
            if (dark) BlockPaint(0xFF0B0F20.toInt(), 0xFF2E3558.toInt(), 0xFF7ED6A5.toInt(), 0xFFEDEFF8.toInt())
            else BlockPaint(0xFF1F2336.toInt(), null, 0xFF7ED6A5.toInt(), 0xFFEDEFF8.toInt())
        else -> null
    }
}
