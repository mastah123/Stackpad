package com.stackpad.app.ui.editor.blocks

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextLayoutResult
import com.stackpad.app.domain.text.UrlUtils

/**
 * Opens the web address under a tap in an editable text. The tap is only watched, never consumed,
 * so the field still places its cursor.
 */
fun Modifier.openLinksOnTap(
    layout: () -> TextLayoutResult?,
    text: () -> String,
    onOpen: (String) -> Unit,
): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val up = waitForUpOrCancellation(PointerEventPass.Initial) ?: return@awaitEachGesture
        val quick = up.uptimeMillis - down.uptimeMillis < viewConfiguration.longPressTimeoutMillis
        val still = (up.position - down.position).getDistance() < viewConfiguration.touchSlop
        if (quick && still) {
            layout()?.let { result -> tappedUrl(result, text(), up.position)?.let(onOpen) }
        }
    }
}

/** The URL under [position] in [text], or null when the tap landed elsewhere. */
private fun tappedUrl(layout: TextLayoutResult, text: String, position: Offset): String? {
    if (text.isEmpty()) return null
    val offset = layout.getOffsetForPosition(position)
    return UrlUtils.findUrls(text).firstOrNull { url ->
        offset in url.start until url.end ||
            (offset == url.end && layout.getBoundingBox(url.end - 1).contains(position))
    }?.url
}
