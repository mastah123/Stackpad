package com.stackpad.app.data.share

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.stackpad.app.data.NoteRepository
import com.stackpad.app.data.model.Block
import com.stackpad.app.data.model.BlockFactory
import com.stackpad.app.data.model.ImageBlock
import com.stackpad.app.data.model.Note
import com.stackpad.app.data.model.TextBlock
import com.stackpad.app.domain.importing.ImportRules
import com.stackpad.app.domain.importing.MarkdownParser
import com.stackpad.app.domain.importing.PlainTextParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/** Saves a Markdown or text file opened with Stackpad (from a file manager or another app) as a new note. */
class OpenedFileNoteCreator(
    private val context: Context,
    private val repository: NoteRepository,
) {
    /** Returns the new note's id, or null when the file could not be read or was empty. */
    suspend fun create(uri: Uri): String? = withContext(Dispatchers.IO) {
        val name = displayName(uri)
        val bytes = try {
            context.contentResolver.openInputStream(uri)?.use { it.readNBytes(MAX_BYTES + 1) }
        } catch (e: IOException) {
            null
        } catch (e: SecurityException) {
            null
        } ?: return@withContext null
        if (bytes.size > MAX_BYTES) return@withContext null

        val text = bytes.toString(Charsets.UTF_8).removePrefix("﻿")
        val markdown = ImportRules.isMarkdown(name)
        val title: String
        val tags: List<String>
        val parsed: List<Block>
        if (markdown) {
            val result = MarkdownParser.parse(text)
            title = result.title.orEmpty().ifBlank { PlainTextParser.titleFromFileName(name) }
            tags = result.tags
            // Pictures that sit next to the file cannot be reached from here, so they are left out.
            parsed = result.blocks.filterNot { it is ImageBlock }
        } else {
            title = PlainTextParser.titleFromFileName(name)
            tags = emptyList()
            parsed = PlainTextParser.parse(text)
        }
        if (parsed.isEmpty() && title.isBlank()) return@withContext null

        val blocks = parsed.toMutableList()
        if (blocks.lastOrNull() !is TextBlock) blocks += BlockFactory.text()
        val now = System.currentTimeMillis()
        val note = Note(
            id = BlockFactory.newId(),
            title = title,
            blocks = blocks,
            pinned = false,
            createdAt = now,
            updatedAt = now,
            tags = tags.take(MAX_TAGS),
        )
        repository.save(note)
        note.id
    }

    private fun displayName(uri: Uri): String {
        val fromProvider = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
        return fromProvider ?: uri.lastPathSegment.orEmpty().substringAfterLast('/')
    }

    private companion object {
        const val MAX_BYTES = 2 * 1024 * 1024
        const val MAX_TAGS = 10
    }
}
