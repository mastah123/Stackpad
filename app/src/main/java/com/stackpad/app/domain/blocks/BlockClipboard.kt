package com.stackpad.app.domain.blocks

import com.stackpad.app.data.model.Block
import com.stackpad.app.data.model.BlockFactory
import com.stackpad.app.data.model.ChecklistBlock
import com.stackpad.app.data.model.ListBlock
import com.stackpad.app.data.model.TextBlock
import com.stackpad.app.data.model.mediaFileNames

/**
 * Remembers the blocks of the last "Copy" in the editor next to the Markdown that went to the system
 * clipboard. Pasting that same Markdown into a Stackpad text block brings back the blocks exactly (text
 * size, fonts, colors, highlights, line spacing, list levels, ticks, due dates), not what Markdown can
 * carry. Anything else on the clipboard is read as Markdown, as before. Kept in memory only.
 */
object BlockClipboard {
    private var markdown: String? = null
    private var blocks: List<Block> = emptyList()

    /**
     * Remembers [chosen] for the Markdown [text]. Pictures and recordings are left out of this (they
     * stay Markdown): their files belong to one note, so a second block must not point at the same file.
     */
    fun remember(text: String, chosen: List<Block>) {
        if (chosen.isEmpty() || chosen.any { it.mediaFileNames().isNotEmpty() }) {
            forget()
            return
        }
        markdown = text.trim()
        blocks = chosen
    }

    fun forget() {
        markdown = null
        blocks = emptyList()
    }

    /** Fresh copies (new ids) of the remembered blocks when [pasted] is the Markdown that was copied, else null. */
    fun blocksFor(pasted: String): List<Block>? {
        val remembered = markdown ?: return null
        if (pasted.trim() != remembered) return null
        return blocks.map(::withNewIds)
    }

    /** Ids only have to be unique inside one note, so every pasted block and item gets a new one. */
    internal fun withNewIds(block: Block): Block = when (block) {
        is TextBlock -> block.copy(id = BlockFactory.newId())
        is ListBlock -> block.copy(id = BlockFactory.newId(), items = block.items.map { it.copy(id = BlockFactory.newId()) })
        is ChecklistBlock -> block.copy(id = BlockFactory.newId(), items = block.items.map { it.copy(id = BlockFactory.newId()) })
        else -> block.withFreshId()
    }

    private fun Block.withFreshId(): Block = when (this) {
        is com.stackpad.app.data.model.SheetBlock -> copy(id = BlockFactory.newId())
        is com.stackpad.app.data.model.LinkBlock -> copy(id = BlockFactory.newId())
        is com.stackpad.app.data.model.PromptBlock -> copy(id = BlockFactory.newId())
        is com.stackpad.app.data.model.QuoteBlock -> copy(id = BlockFactory.newId())
        is com.stackpad.app.data.model.CodeBlock -> copy(id = BlockFactory.newId())
        is com.stackpad.app.data.model.DividerBlock -> copy(id = BlockFactory.newId())
        is com.stackpad.app.data.model.ImageBlock -> copy(id = BlockFactory.newId())
        is com.stackpad.app.data.model.AudioBlock -> copy(id = BlockFactory.newId())
        else -> this
    }
}
