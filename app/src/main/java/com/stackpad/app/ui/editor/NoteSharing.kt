package com.stackpad.app.ui.editor

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.core.content.ContextCompat
import com.stackpad.app.R
import com.stackpad.app.data.export.GallerySaver
import com.stackpad.app.data.export.NoteFileExporter
import com.stackpad.app.data.export.NoteTooTallException
import com.stackpad.app.data.media.MediaStorage
import com.stackpad.app.data.model.Note
import com.stackpad.app.domain.export.ExportFormat
import com.stackpad.app.domain.export.NoteExporter
import com.stackpad.app.domain.notes.AutoTitle
import com.stackpad.app.domain.share.ShareOptions
import com.stackpad.app.ui.theme.NoteColors
import com.stackpad.app.util.shareFile
import com.stackpad.app.util.shareFiles
import com.stackpad.app.util.shareText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Copy, share and export of one note (text, Markdown, image, PDF), used by the editor and by the
 * note menu in Home. Returns the function to call with what to do and the note to do it with
 * (null or empty notes only produce a message). Also shows the share options sheet when needed.
 */
@Composable
fun rememberNoteSharing(
    media: MediaStorage,
    shareOptions: ShareOptions,
    askBeforeSharing: Boolean,
    onSaveOptions: (ShareOptions, askEachTime: Boolean) -> Unit,
    showMessage: (Int) -> Unit,
): (ShareTarget, Note?) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val appIsDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val fileExporter = remember { NoteFileExporter(context, media) }
    val gallerySaver = remember { GallerySaver(context) }
    var pendingImageNote by remember { mutableStateOf<Note?>(null) }
    var pendingPdfNote by remember { mutableStateOf<Note?>(null) }
    var pendingOptions by remember { mutableStateOf(ShareOptions()) }
    /** The share waiting for the options sheet: what to share and which note. */
    var optionsSheetFor by remember { mutableStateOf<Pair<ShareTarget, Note?>?>(null) }

    /** The note's color as 0xAARRGGBB, or null for a plain note. */
    fun accentOf(note: Note): Int? = NoteColors.accent(note.color)?.toArgb()

    /** Renders the note as one PNG, saves it to the gallery, then opens the share sheet. */
    fun shareImage(note: Note, options: ShareOptions, saveToGallery: Boolean) {
        scope.launch {
            val title = AutoTitle.orDefault(note.title, note.createdAt)
            val result = runCatching { fileExporter.toPngs(note, options, appIsDark, accentOf(note)) }
            val files = result.getOrNull()
            if (files.isNullOrEmpty()) {
                showMessage(if (result.exceptionOrNull() is NoteTooTallException) R.string.msg_share_too_tall else R.string.msg_share_render_failed)
                return@launch
            }
            if (saveToGallery) {
                val stamp = System.currentTimeMillis()
                val saved = files.withIndex().all { (i, file) ->
                    gallerySaver.savePng(file, "${fileExporter.baseName(note)}-$stamp-${i + 1}")
                }
                showMessage(if (saved) R.string.msg_image_saved else R.string.msg_image_save_failed)
            } else {
                showMessage(R.string.msg_image_save_failed)
            }
            if (!shareFiles(context, files, "image/png", title)) showMessage(R.string.msg_share_failed)
        }
    }

    val storagePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        pendingImageNote?.let { shareImage(it, pendingOptions, saveToGallery = granted) }
        pendingImageNote = null
    }

    // The person picks where the PDF is saved; afterwards it is shared too.
    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val note = pendingPdfNote
        pendingPdfNote = null
        if (uri == null || note == null) return@rememberLauncherForActivityResult
        scope.launch {
            val title = AutoTitle.orDefault(note.title, note.createdAt)
            val result = runCatching { fileExporter.toPdf(note, pendingOptions, appIsDark, accentOf(note)) }
            val file = result.getOrNull()
            if (file == null) {
                showMessage(R.string.msg_share_render_failed)
                return@launch
            }
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } } != null
                }.getOrDefault(false)
            }
            if (!saved) {
                showMessage(R.string.msg_pdf_save_failed)
                return@launch
            }
            showMessage(R.string.msg_pdf_saved)
            if (!shareFile(context, file, "application/pdf", title)) showMessage(R.string.msg_share_failed)
        }
    }

    /** Shares the note as an image or a PDF with [options]. */
    fun shareVisual(target: ShareTarget, note: Note?, options: ShareOptions) {
        if (note == null) {
            showMessage(R.string.msg_share_empty)
            return
        }
        pendingOptions = options
        if (target == ShareTarget.IMAGE) {
            // Android 9 and older must be allowed to write to the gallery first.
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                pendingImageNote = note
                storagePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            } else {
                shareImage(note, options, saveToGallery = true)
            }
        } else {
            pendingPdfNote = note
            pdfLauncher.launch(fileExporter.baseName(note))
        }
    }

    optionsSheetFor?.let { (target, note) ->
        ShareOptionsSheet(
            initial = shareOptions,
            dontShowAgain = !askBeforeSharing,
            confirmLabel = if (target == ShareTarget.OPTIONS) R.string.share_save_options else R.string.share_confirm,
            onDismiss = { optionsSheetFor = null },
            onConfirm = { options, dontShowAgain ->
                optionsSheetFor = null
                onSaveOptions(options, !dontShowAgain)
                if (target != ShareTarget.OPTIONS) shareVisual(target, note, options)
            },
        )
    }

    return { target, note ->
        val text = { format: ExportFormat -> note?.let { NoteExporter.export(it, format) }?.takeIf { it.isNotBlank() } }
        when (target) {
            ShareTarget.COPY -> {
                val plain = text(ExportFormat.PLAIN)
                if (plain == null) {
                    showMessage(R.string.msg_share_empty)
                } else {
                    clipboard.setText(AnnotatedString(plain))
                    showMessage(R.string.msg_note_copied)
                }
            }
            ShareTarget.TEXT, ShareTarget.MARKDOWN -> {
                val shared = text(if (target == ShareTarget.TEXT) ExportFormat.PLAIN else ExportFormat.MARKDOWN)
                when {
                    shared == null || note == null -> showMessage(R.string.msg_share_empty)
                    !shareText(context, AutoTitle.orDefault(note.title, note.createdAt), shared) -> showMessage(R.string.msg_share_failed)
                }
            }
            ShareTarget.IMAGE, ShareTarget.PDF ->
                if (askBeforeSharing) optionsSheetFor = target to note else shareVisual(target, note, shareOptions)
            ShareTarget.OPTIONS -> optionsSheetFor = target to note
        }
    }
}
