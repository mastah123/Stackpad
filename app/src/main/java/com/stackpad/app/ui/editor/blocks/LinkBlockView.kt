package com.stackpad.app.ui.editor.blocks

import com.stackpad.app.ui.icons.AppIcons
import com.stackpad.app.ui.theme.BlockAccent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import java.io.File
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.stackpad.app.R
import com.stackpad.app.data.model.LinkBlock
import com.stackpad.app.data.model.PreviewIssue
import com.stackpad.app.domain.text.UrlUtils
import com.stackpad.app.ui.components.BlockSurface
import com.stackpad.app.ui.components.InlineTextField
import com.stackpad.app.ui.components.SmallIconButton

/** Standalone link: optional title plus a validated URL that opens in the browser. */
@Composable
fun LinkBlockView(
    block: LinkBlock,
    onBlockFocused: () -> Unit,
    onEdit: ((LinkBlock) -> LinkBlock) -> Unit,
    imageFile: File?,
    iconFile: File?,
    loading: Boolean,
    onLoadPreview: () -> Unit,
    onOpen: (String) -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val validUrl = UrlUtils.normalize(block.url)
    val invalid = block.url.isNotBlank() && validUrl == null

    // Fetch the preview a moment after the address stops changing (once per address).
    var reloads by remember { mutableIntStateOf(0) }
    var waiting by remember { mutableStateOf(false) }
    LaunchedEffect(block.url, block.previewChecked, reloads) {
        if (validUrl != null && !block.previewChecked) {
            // A typed address waits a moment; the Reload button starts right away.
            waiting = true
            try {
                if (reloads == 0) delay(PREVIEW_DELAY_MS)
            } finally {
                waiting = false
            }
            onLoadPreview()
        }
    }
    val pictureReady = remember(imageFile) { imageFile != null && imageFile.exists() && imageFile.length() > 0 }
    val iconReady = remember(iconFile) { iconFile != null && iconFile.exists() && iconFile.length() > 0 }
    // With no picture, the site's icon, name and description stand in for it.
    val fallback = !pictureReady && block.previewChecked && (iconReady || block.summary.isNotBlank())
    val spin by rememberInfiniteTransition(label = "reload").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 900, easing = LinearEasing)),
        label = "reload-angle",
    )

    BlockSurface(modifier = modifier, accent = BlockAccent.LINK) {
        if (pictureReady) {
            AsyncImage(
                model = imageFile,
                contentDescription = stringResource(R.string.cd_link_preview),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = validUrl != null, role = Role.Button) { onOpen(block.url) },
            )
            Spacer(Modifier.height(6.dp))
        }
        if (fallback) {
            Row(
                verticalAlignment = Alignment.Top,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = validUrl != null, role = Role.Button) { onOpen(block.url) }
                    .padding(bottom = 6.dp),
            ) {
                if (iconReady) {
                    AsyncImage(
                        model = iconFile,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(36.dp).clip(RoundedCornerShape(8.dp)),
                    )
                    Spacer(Modifier.width(10.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    val name = block.siteName.ifBlank { hostOf(validUrl) }
                    if (name.isNotBlank()) {
                        Text(
                            text = name,
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (block.summary.isNotBlank()) {
                        Text(
                            text = block.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = AppIcons.Link,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = colors.primary,
            )
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                InlineTextField(
                    text = block.title,
                    onTextChange = { text -> onEdit { it.copy(title = text) } },
                    placeholder = stringResource(R.string.link_title_hint),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    singleLine = true,
                    onFocusChange = { if (it) onBlockFocused() },
                )
                InlineTextField(
                    text = block.url,
                    // A new address means a new preview.
                    onTextChange = { text ->
                        onEdit { it.copy(url = text, image = null, previewChecked = false, previewIssue = null, icon = null, siteName = "", summary = "") }
                    },
                    placeholder = stringResource(R.string.link_url_hint),
                    textStyle = MaterialTheme.typography.bodySmall.copy(
                        color = if (invalid) colors.error else colors.primary,
                    ),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, keyboardType = KeyboardType.Uri),
                    onFocusChange = { if (it) onBlockFocused() },
                )
                val issue = block.previewIssue
                if (!pictureReady && !fallback && block.previewChecked && issue != null) {
                    Text(
                        text = stringResource(issue.messageRes()),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(top = 1.dp),
                    )
                }
                if (invalid) {
                    Text(
                        text = stringResource(R.string.link_invalid),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.error,
                        modifier = Modifier.padding(top = 1.dp),
                    )
                }
            }
            SmallIconButton(
                icon = AppIcons.Refresh,
                contentDescription = stringResource(R.string.cd_reload_preview),
                onClick = {
                    onEdit { it.copy(image = null, previewChecked = false, previewIssue = null, icon = null, siteName = "", summary = "") }
                    reloads++
                },
                enabled = validUrl != null,
                // Read while drawing, so the spin does not recompose the card.
                modifier = Modifier.graphicsLayer { rotationZ = if (loading || waiting) spin else 0f },
                size = 28.dp,
                iconSize = 16.dp,
            )
            SmallIconButton(
                icon = AppIcons.OpenInNew,
                contentDescription = stringResource(R.string.cd_open_link),
                onClick = { onOpen(block.url) },
                enabled = validUrl != null,
                tint = colors.primary,
                size = 30.dp,
            )
            SmallIconButton(
                icon = AppIcons.Close,
                contentDescription = stringResource(R.string.cd_remove_link),
                onClick = onRemove,
                size = 28.dp,
                iconSize = 16.dp,
            )
        }
    }
}

private const val PREVIEW_DELAY_MS = 1200L

private fun PreviewIssue.messageRes(): Int = when (this) {
    PreviewIssue.NO_PICTURE -> R.string.link_preview_no_picture
    PreviewIssue.BLOCKED -> R.string.link_preview_blocked
    PreviewIssue.FAILED -> R.string.link_preview_failed
}

/** The host of a link ("example.com" for https://www.example.com/a), for the card's name line. */
private fun hostOf(url: String?): String =
    url?.substringAfter("://")?.substringBefore('/')?.substringBefore('?')?.removePrefix("www.").orEmpty()
