package com.stackpad.app.ui.editor

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.stackpad.app.R
import com.stackpad.app.audio.PlaybackState
import com.stackpad.app.data.media.MediaStorage
import com.stackpad.app.data.model.AudioBlock
import com.stackpad.app.data.model.Block
import com.stackpad.app.data.model.ChecklistBlock
import com.stackpad.app.data.model.CodeBlock
import com.stackpad.app.data.model.DividerBlock
import com.stackpad.app.data.model.ImageBlock
import com.stackpad.app.data.model.LinkBlock
import com.stackpad.app.data.model.ListBlock
import com.stackpad.app.data.model.PromptBlock
import com.stackpad.app.data.model.QuoteBlock
import com.stackpad.app.data.model.SheetBlock
import com.stackpad.app.data.model.TextBlock
import com.stackpad.app.ui.editor.blocks.AudioBlockView
import com.stackpad.app.ui.editor.blocks.ChecklistBlockView
import com.stackpad.app.ui.editor.blocks.CodeBlockView
import com.stackpad.app.ui.editor.blocks.DividerBlockView
import com.stackpad.app.ui.editor.blocks.ImageBlockView
import com.stackpad.app.ui.editor.blocks.LinkBlockView
import com.stackpad.app.ui.editor.blocks.ListBlockView
import com.stackpad.app.ui.editor.blocks.PromptBlockView
import com.stackpad.app.ui.editor.blocks.QuoteBlockView
import com.stackpad.app.ui.editor.blocks.SpreadsheetBlockView
import com.stackpad.app.ui.editor.blocks.TextBlockView

/** Picks the right view for a [Block] and wires it to the view model. */
@Composable
fun EditorBlockItem(
    block: Block,
    isOnlyBlock: Boolean,
    focusRequested: Boolean,
    focusCaret: Int?,
    playback: PlaybackState,
    viewModel: NoteEditorViewModel,
    media: MediaStorage,
    onOpenUrl: (String) -> Unit,
    onCopied: () -> Unit,
    onDueDateSet: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val id = block.id
    val onFocusHandled = { viewModel.consumeFocus(id) }
    val onBlockFocused = { viewModel.onBlockFocused(id) }
    val onRemove = { viewModel.removeBlock(id) }

    when (block) {
        is TextBlock -> TextBlockView(
            block = block,
            placeholder = if (isOnlyBlock) stringResource(R.string.editor_start_writing) else null,
            requestFocus = focusRequested,
            focusCaret = focusCaret,
            onFocusHandled = onFocusHandled,
            onTextChange = { text, caret -> viewModel.onTextChanged(id, text, caret) },
            onSelectionChange = { start, end -> viewModel.onTextSelection(id, start, end) },
            onBackspaceAtStart = { viewModel.onBackspaceAtStart(id) },
            onLinesChange = { viewModel.setLines(id, it) },
            onToggleTask = { viewModel.toggleTask(id, it) },
            onIndent = { start, end, delta -> viewModel.changeIndent(id, start, end, delta) },
            onOpenUrl = onOpenUrl,
            scriptMode = viewModel.scriptMode.collectAsState().value,
            onPasteMarkdown = { at, markdown -> viewModel.pasteMarkdown(id, at, markdown) },
            modifier = modifier,
        )

        is ListBlock -> ListBlockView(
            block = block,
            requestFocus = focusRequested,
            onFocusHandled = onFocusHandled,
            onBlockFocused = onBlockFocused,
            onEdit = { transform -> viewModel.edit<ListBlock>(id, transform) },
            onOpenUrl = onOpenUrl,
            onRemove = onRemove,
            onUnlist = { itemId -> viewModel.unlistItem(id, itemId) },
            modifier = modifier,
        )

        is ChecklistBlock -> ChecklistBlockView(
            block = block,
            requestFocus = focusRequested,
            onFocusHandled = onFocusHandled,
            onBlockFocused = onBlockFocused,
            onEdit = { transform -> viewModel.edit<ChecklistBlock>(id, transform) },
            onEditStep = { transform -> viewModel.editStep<ChecklistBlock>(id, transform) },
            onOfferUndo = { viewModel.offerUndo(it) },
            onDueDateSet = onDueDateSet,
            onRemove = onRemove,
            modifier = modifier,
        )

        is ImageBlock -> ImageBlockView(
            file = media.file(block.fileName),
            // Editing always starts from the untouched picture, so it can be cropped again from scratch.
            editSource = media.file(block.originalFileName ?: block.fileName),
            hasOriginal = block.originalFileName != null,
            onSaveEdit = { change -> viewModel.saveImageEdit(id, change) },
            onRestoreOriginal = { viewModel.restoreOriginalImage(id) },
            onReadText = { viewModel.readPictureText(id) },
            onRemove = onRemove,
            modifier = modifier,
        )

        is SheetBlock -> SpreadsheetBlockView(
            block = block,
            onBlockFocused = onBlockFocused,
            onEdit = { transform -> viewModel.edit<SheetBlock>(id, transform) },
            onEditStep = { transform -> viewModel.editStep<SheetBlock>(id, transform) },
            onOfferUndo = { viewModel.offerUndo(it) },
            onMessage = { viewModel.notify(it) },
            onRemove = onRemove,
            modifier = modifier,
        )

        is AudioBlock -> AudioBlockView(
            block = block,
            playback = playback,
            available = viewModel.isAudioAvailable(block),
            onTogglePlay = { viewModel.togglePlayback(block) },
            onSeek = { fraction -> viewModel.seekAudio(block, fraction) },
            onCycleSpeed = viewModel::cycleAudioSpeed,
            onRemove = onRemove,
            modifier = modifier,
        )

        is LinkBlock -> LinkBlockView(
            block = block,
            onBlockFocused = onBlockFocused,
            onEdit = { transform -> viewModel.edit<LinkBlock>(id, transform) },
            imageFile = block.image?.let(media::file),
            iconFile = block.icon?.let(media::file),
            loading = id in viewModel.loadingPreviews.collectAsState().value,
            onLoadPreview = { viewModel.loadLinkPreview(id) },
            onOpen = onOpenUrl,
            onRemove = onRemove,
            modifier = modifier,
        )

        is PromptBlock -> PromptBlockView(
            block = block,
            requestFocus = focusRequested,
            onFocusHandled = onFocusHandled,
            onBlockFocused = onBlockFocused,
            onEdit = { transform -> viewModel.edit<PromptBlock>(id, transform) },
            onCopied = onCopied,
            onRemove = onRemove,
            modifier = modifier,
        )

        is QuoteBlock -> QuoteBlockView(
            block = block,
            requestFocus = focusRequested,
            onFocusHandled = onFocusHandled,
            onBlockFocused = onBlockFocused,
            onEdit = { transform -> viewModel.edit<QuoteBlock>(id, transform) },
            onRemove = onRemove,
            modifier = modifier,
        )

        is CodeBlock -> CodeBlockView(
            block = block,
            requestFocus = focusRequested,
            onFocusHandled = onFocusHandled,
            onBlockFocused = onBlockFocused,
            onEdit = { transform -> viewModel.edit<CodeBlock>(id, transform) },
            onCopied = onCopied,
            onRemove = onRemove,
            modifier = modifier,
        )

        is DividerBlock -> {
            // Nothing to type into, so release the focus request right away.
            LaunchedEffect(focusRequested) { if (focusRequested) onFocusHandled() }
            DividerBlockView(onRemove = onRemove, modifier = modifier)
        }
    }
}
