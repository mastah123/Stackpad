package com.stackpad.app.ui.editor.blocks

import com.stackpad.app.ui.icons.AppIcons
import com.stackpad.app.ui.components.keepCaretVisible
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.rememberTextMeasurer
import com.stackpad.app.data.model.ListKind
import com.stackpad.app.domain.text.isBullet
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stackpad.app.R
import com.stackpad.app.data.model.BlockFactory
import com.stackpad.app.data.model.ListBlock
import com.stackpad.app.data.model.ListItem
import com.stackpad.app.domain.text.HeadingSpans
import com.stackpad.app.domain.text.ListNesting
import com.stackpad.app.domain.text.ListSpans
import com.stackpad.app.domain.text.SpanEditing
import com.stackpad.app.ui.components.SmallIconButton

/**
 * Bullet, numbered or lettered list. The marker lives in its own fixed-width column, so long
 * items wrap under the item text and never drop beneath the marker (hanging indent).
 */
@Composable
fun ListBlockView(
    block: ListBlock,
    requestFocus: Boolean,
    onFocusHandled: () -> Unit,
    onBlockFocused: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onEdit: ((ListBlock) -> ListBlock) -> Unit,
    onRemove: () -> Unit,
    /** Backspace at the start of an item with text: the item leaves the list, its text stays. */
    onUnlist: (itemId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val requesters = remember { HashMap<String, FocusRequester>() }
    val looks = rememberSpanLooks()
    var pendingFocusId by remember { mutableStateOf<String?>(null) }

    // The marker column is as wide as the widest real marker (III. is wider than 1.), so nothing is indented more than needed.
    val measurer = rememberTextMeasurer()
    val markerStyle = MaterialTheme.typography.bodyMedium
    val density = LocalDensity.current
    val labels = ListNesting.labels(block.kind, block.items)
    val markerWidth = if (block.kind.isBullet) {
        BULLET_COLUMN
    } else if (block.kind == ListKind.CHECKBOX) {
        CHECKBOX_COLUMN
    } else {
        val widest = labels.maxOfOrNull { measurer.measure(it, markerStyle).size.width } ?: 0
        with(density) { widest.toDp() } + MARKER_GAP
    }

    run {
        Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            block.items.forEachIndexed { index, item ->
              // Keyed by id so a row keeps its text field (and the keyboard's connection to it) when items above it go.
              key(item.id) {
                ListItemRow(
                    kind = block.kind,
                    marker = labels[index],
                    canIndent = ListNesting.canIndent(block.items, index),
                    canOutdent = ListNesting.canOutdent(block.items, index),
                    onIndent = { onEdit { b -> b.copy(items = ListNesting.indent(b.items, b.items.indexOfFirst { it.id == item.id })) } },
                    onOutdent = { onEdit { b -> b.copy(items = ListNesting.outdent(b.items, b.items.indexOfFirst { it.id == item.id })) } },
                    markerWidth = markerWidth,
                    item = item,
                    looks = looks,
                    onToggleChecked = {
                        onEdit { b -> b.copy(items = b.items.map { if (it.id == item.id) it.copy(checked = !it.checked) else it }) }
                    },
                    focusRequester = requesters.getOrPut(item.id) { FocusRequester() },
                    onOpenUrl = onOpenUrl,
                    onFocused = onBlockFocused,
                    onTextChange = { text ->
                        onEdit { b ->
                            b.copy(items = b.items.map {
                                // Formatting (headings, bold, ...) stays on the same letters while the text changes.
                                if (it.id == item.id) it.copy(text = text, spans = SpanEditing.adjustForEdit(it.spans, it.text, text)) else it
                            })
                        }
                    },
                    onSplit = { before, after ->
                        val newItem = ListItem(BlockFactory.newId(), after, indent = item.indent)
                        pendingFocusId = newItem.id
                        onEdit { b ->
                            val at = b.items.indexOfFirst { it.id == item.id }
                            if (at < 0) {
                                b
                            } else {
                                val updated = b.items.toMutableList()
                                val current = updated[at]
                                val (headSpans, tailSpans) = ListSpans.split(current.text, current.spans, before, after)
                                updated[at] = current.copy(text = before, spans = headSpans)
                                updated.add(at + 1, newItem.copy(spans = tailSpans))
                                b.copy(items = updated)
                            }
                        }
                    },
                    onBackspaceAtStart = { onUnlist(item.id) },
                    onBackspaceWhenEmpty = {
                        if (block.items.size <= 1) {
                            onRemove()
                        } else if (index > 0) {
                            // The empty item takes the place of the one above (its text, level and tick). The field that
                            // has focus stays the same one, so holding Backspace keeps on deleting up the list.
                            onEdit { b ->
                                val at = b.items.indexOfFirst { it.id == item.id }
                                if (at <= 0) {
                                    b
                                } else {
                                    val above = b.items[at - 1]
                                    val moved = b.items[at].copy(text = above.text, spans = above.spans, indent = above.indent, checked = above.checked)
                                    b.copy(items = b.items.take(at - 1) + moved + b.items.drop(at + 1))
                                }
                            }
                        } else {
                            onEdit { b -> b.copy(items = b.items.filterNot { it.id == item.id }) }
                        }
                    },
                )
                DisposableEffect(item.id) {
                    onDispose { requesters.remove(item.id) }
                }
              }
            }
        }
    }

    // Focus a freshly created block, or an item created by Enter / revealed by Backspace.
    LaunchedEffect(requestFocus) {
        if (requestFocus) {
            block.items.firstOrNull()?.let { runCatching { requesters[it.id]?.requestFocus() } }
            onFocusHandled()
        }
    }
    LaunchedEffect(pendingFocusId, block.items.size) {
        val id = pendingFocusId ?: return@LaunchedEffect
        val requester = requesters[id] ?: return@LaunchedEffect
        runCatching { requester.requestFocus() }
        pendingFocusId = null
    }
}

@Composable
private fun ListItemRow(
    kind: ListKind,
    marker: String,
    markerWidth: Dp,
    item: ListItem,
    looks: SpanLooks,
    canIndent: Boolean,
    canOutdent: Boolean,
    onIndent: () -> Unit,
    onOutdent: () -> Unit,
    onToggleChecked: () -> Unit,
    focusRequester: FocusRequester,
    onOpenUrl: (String) -> Unit,
    onFocused: () -> Unit,
    onTextChange: (String) -> Unit,
    onSplit: (before: String, after: String) -> Unit,
    onBackspaceAtStart: () -> Unit,
    onBackspaceWhenEmpty: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val tickable = kind == ListKind.CHECKBOX
    val textStyle = MaterialTheme.typography.bodyMedium.copy(
        color = if (tickable && item.checked) colors.onSurfaceVariant else colors.onSurface,
        textDecoration = if (tickable && item.checked) TextDecoration.LineThrough else TextDecoration.None,
    )
    // A heading item's first line is taller than a body line, so its marker sits on that taller line.
    val firstLineHeight = item.spans
        .firstOrNull { it.start == 0 && HeadingSpans.isHeading(it.type) }
        ?.let { looks.headingLineHeights[it.type] }
        ?: textStyle.lineHeight
    // A heading item lets the font decide its line height, like a heading in a text block.
    val fieldStyle = if (item.spans.any { HeadingSpans.isHeading(it.type) }) textStyle.copy(lineHeight = TextUnit.Unspecified) else textStyle
    val transformation = remember(item.spans, colors.primary, looks) {
        RichTextTransformation(item.spans, colors.primary, looks.styles, looks.lineHeights)
    }
    var focused by remember { mutableStateOf(false) }
    var layout by remember { mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }
    var value by remember(item.id) {
        mutableStateOf(TextFieldValue(item.text, TextRange(item.text.length)))
    }

    LaunchedEffect(item.text) {
        if (value.text != item.text) value = TextFieldValue(item.text, TextRange(item.text.length))
    }

    Row(modifier = Modifier.padding(start = (item.indent * INDENT_STEP_DP).dp), verticalAlignment = Alignment.Top) {
        if (tickable) {
            Box(
                modifier = Modifier
                    .width(markerWidth)
                    .height(with(LocalDensity.current) { firstLineHeight.toDp() })
                    .toggleable(value = item.checked, role = Role.Checkbox, onValueChange = { onToggleChecked() }),
                contentAlignment = Alignment.CenterStart,
            ) {
                Icon(
                    imageVector = if (item.checked) AppIcons.CheckBox else AppIcons.CheckBoxOutlineBlank,
                    contentDescription = stringResource(if (item.checked) R.string.cd_item_checked else R.string.cd_item_unchecked),
                    tint = if (item.checked) colors.primary else colors.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        } else if (kind.isBullet) {
            BulletMark(
                kind = kind,
                color = colors.onSurfaceVariant,
                lineHeight = with(LocalDensity.current) { firstLineHeight.toDp() },
                modifier = Modifier.width(markerWidth).padding(end = 6.dp),
            )
        } else {
            Text(
                text = marker,
                style = textStyle.copy(
                    color = colors.onSurfaceVariant,
                    textAlign = if (kind == ListKind.NUMBERED) TextAlign.End else TextAlign.Start,
                ),
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.width(markerWidth).padding(end = 6.dp),
            )
        }
        BasicTextField(
            value = value,
            onValueChange = { updated ->
                val newline = updated.text.indexOf('\n')
                if (newline >= 0) {
                    val before = updated.text.substring(0, newline)
                    val after = updated.text.substring(newline + 1).replace("\n", "")
                    value = TextFieldValue(before, TextRange(before.length))
                    onSplit(before, after)
                } else {
                    val changed = updated.text != value.text
                    value = updated
                    if (changed) onTextChange(updated.text)
                }
            },
            modifier = Modifier
                .weight(1f)
                .focusRequester(focusRequester)
                .onFocusChanged { focused = it.isFocused; if (it.isFocused) onFocused() }
                .keepCaretVisible(value.selection, layout, focused)
                .openLinksOnTap({ layout }, { item.text }, onOpenUrl)
                .onPreviewKeyEvent { event ->
                    val backspace = event.key == Key.Backspace && event.type == KeyEventType.KeyDown
                    if (backspace && item.indent > 0 && value.selection.collapsed && value.selection.start == 0) {
                        // Backspace at the start of a sub-item moves it back out one level.
                        onOutdent()
                        true
                    } else if (backspace && value.text.isEmpty()) {
                        onBackspaceWhenEmpty()
                        true
                    } else if (backspace && value.selection.collapsed && value.selection.start == 0) {
                        // Backspace in front of the first word of a top-level item takes it out of the list.
                        onBackspaceAtStart()
                        true
                    } else {
                        false
                    }
                },
            textStyle = fieldStyle,
            visualTransformation = transformation,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            cursorBrush = SolidColor(colors.primary),
            onTextLayout = { layout = it },
        )
        // Indent buttons for the item being edited.
        if (focused) {
            SmallIconButton(
                icon = AppIcons.FormatIndentDecrease,
                contentDescription = stringResource(R.string.cd_outdent),
                onClick = onOutdent,
                enabled = canOutdent,
                size = 28.dp,
                iconSize = 16.dp,
            )
            SmallIconButton(
                icon = AppIcons.FormatIndentIncrease,
                contentDescription = stringResource(R.string.cd_indent),
                onClick = onIndent,
                enabled = canIndent,
                size = 28.dp,
                iconSize = 16.dp,
            )
        }
    }
}

private const val INDENT_STEP_DP = 20
private val MARKER_GAP = 8.dp
private val BULLET_COLUMN = 16.dp
private val CHECKBOX_COLUMN = 28.dp
