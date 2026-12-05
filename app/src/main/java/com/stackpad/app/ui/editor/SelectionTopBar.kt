package com.stackpad.app.ui.editor

import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.stackpad.app.R
import com.stackpad.app.ui.icons.AppIcons

/**
 * Top bar while blocks are being selected: close, how many are selected, select / deselect all,
 * move up and down, copy, delete, and a menu to move or copy the blocks into a new note.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectionTopBar(
    selectedCount: Int,
    allSelected: Boolean,
    onClose: () -> Unit,
    onToggleSelectAll: () -> Unit,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
    onMoveToNewNote: () -> Unit,
    onCopyToNewNote: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val button = Modifier.size(40.dp)
    TopAppBar(
        // Only the number: "24 selected" does not fit beside six buttons.
        title = {
            Text(
                text = selectedCount.toString(),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
            )
        },
        navigationIcon = {
            IconButton(onClick = onClose) {
                Icon(AppIcons.Close, contentDescription = stringResource(R.string.cd_close_selection))
            }
        },
        actions = {
            IconButton(onClick = onToggleSelectAll, modifier = button) {
                Icon(
                    imageVector = if (allSelected) AppIcons.CheckBox else AppIcons.SelectAll,
                    contentDescription = stringResource(if (allSelected) R.string.action_deselect_all else R.string.action_select_all),
                    tint = if (allSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onMoveUp, enabled = canMoveUp, modifier = button) {
                Icon(AppIcons.ArrowUpward, contentDescription = stringResource(R.string.action_move_up))
            }
            IconButton(onClick = onMoveDown, enabled = canMoveDown, modifier = button) {
                Icon(AppIcons.ArrowDownward, contentDescription = stringResource(R.string.action_move_down))
            }
            IconButton(onClick = onCopy, enabled = selectedCount > 0, modifier = button) {
                Icon(AppIcons.ContentCopy, contentDescription = stringResource(R.string.action_copy_selected))
            }
            IconButton(onClick = onDelete, enabled = selectedCount > 0, modifier = button) {
                Icon(AppIcons.Delete, contentDescription = stringResource(R.string.action_delete_selected))
            }
            IconButton(onClick = { menuOpen = true }, enabled = selectedCount > 0, modifier = button) {
                Icon(AppIcons.MoreVert, contentDescription = stringResource(R.string.cd_more_options))
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_move_to_new_note)) },
                    onClick = { menuOpen = false; onMoveToNewNote() },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_copy_to_new_note)) },
                    onClick = { menuOpen = false; onCopyToNewNote() },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_delete_selected)) },
                    onClick = { menuOpen = false; onDelete() },
                )
            }
        },
    )
}
