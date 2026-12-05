package com.stackpad.app.data.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import com.stackpad.app.data.media.MediaStorage
import com.stackpad.app.data.model.Note
import com.stackpad.app.domain.export.DocItems
import com.stackpad.app.domain.export.ImageSlices
import com.stackpad.app.domain.export.Paginator
import com.stackpad.app.domain.share.ExportPalette
import com.stackpad.app.domain.share.ShareOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** The note is longer than one picture can be. */
class NoteTooTallException : Exception()

/** Writes a note as a PNG picture or a paginated PDF into the app's cache, ready to be shared. Looks follow the [ShareOptions]. */
class NoteFileExporter(private val context: Context, private val media: MediaStorage) {

    private val directory: File get() = File(context.cacheDir, "exports").apply { mkdirs() }

    /**
     * The note as a long picture, like a long screenshot. A very long note is cut into several PNGs
     * (each at most [MAX_IMAGE_HEIGHT] pixels), preferably between two blocks. [appIsDark] decides the page when
     * the theme option is "match app"; [noteAccent] is the note's color (0xAARRGGBB) or null.
     * Throws [NoteTooTallException] only when more than [MAX_IMAGES] pictures would be needed.
     */
    suspend fun toPngs(note: Note, options: ShareOptions, appIsDark: Boolean, noteAccent: Int?): List<File> = withContext(Dispatchers.Default) {
        val palette = ExportPalette.forShare(options, appIsDark, noteAccent)
        val painter = DocPainter(IMAGE_WIDTH - 2 * IMAGE_MARGIN, media, palette, options.textSize.scale)
        val prepared = DocItems.from(note, options).map(painter::prepare)
        // Where each block starts, measured from the top of the picture.
        val tops = ArrayList<Int>()
        var y = IMAGE_MARGIN
        prepared.forEach { item -> tops += y; y += item.height + painter.gap }
        val total = (y - painter.gap + IMAGE_MARGIN).coerceAtLeast(1)
        val cuts = ImageSlices.cuts(total, tops, MAX_IMAGE_HEIGHT)
        if (cuts.size - 1 > MAX_IMAGES) throw NoteTooTallException()

        directory.listFiles()?.forEach { it.delete() }
        val files = ArrayList<File>()
        for (index in 0 until cuts.size - 1) {
            val from = cuts[index]
            val to = cuts[index + 1]
            val bitmap = Bitmap.createBitmap(IMAGE_WIDTH, to - from, Bitmap.Config.ARGB_8888)
            try {
                val canvas = Canvas(bitmap)
                canvas.drawColor(palette.page)
                prepared.forEachIndexed { i, item ->
                    // Only blocks that reach into this slice are drawn.
                    if (tops[i] + item.height > from && tops[i] < to) {
                        canvas.save()
                        canvas.translate(IMAGE_MARGIN.toFloat(), (tops[i] - from).toFloat())
                        item.draw(canvas)
                        canvas.restore()
                    }
                }
                val suffix = if (cuts.size > 2) "-${index + 1}" else ""
                val file = File(directory, "${baseName(note)}$suffix.png")
                file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) { "PNG encoding failed" } }
                files += file
            } finally {
                bitmap.recycle()
            }
        }
        files
    }

    /** Pages of the chosen size, looking like [toPng]. Items that fit are kept whole; taller ones continue on the next page. */
    suspend fun toPdf(note: Note, options: ShareOptions, appIsDark: Boolean, noteAccent: Int?): File = withContext(Dispatchers.Default) {
        val palette = ExportPalette.forShare(options, appIsDark, noteAccent)
        val pageWidth = options.pageSize.width
        val pageHeight = options.pageSize.height
        val contentWidth = pageWidth - 2 * PAGE_MARGIN
        val contentHeight = pageHeight - 2 * PAGE_MARGIN
        val painter = DocPainter(contentWidth, media, palette, options.textSize.scale)
        val prepared = DocItems.from(note, options).map(painter::prepare)
        val pages = Paginator.paginate(prepared.map { it.height }, contentHeight, painter.gap)

        val pdf = PdfDocument()
        try {
            pages.ifEmpty { listOf(emptyList()) }.forEachIndexed { number, slices ->
                val page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, number + 1).create())
                val canvas = page.canvas
                canvas.drawColor(palette.page)
                if (options.pageNumbers) drawPageNumber(canvas, pageWidth, pageHeight, number + 1, pages.size.coerceAtLeast(1), palette.muted)
                canvas.translate(PAGE_MARGIN.toFloat(), PAGE_MARGIN.toFloat())
                var top = 0
                slices.forEach { slice ->
                    if (top > 0) top += painter.gap
                    canvas.save()
                    canvas.translate(0f, top.toFloat())
                    canvas.clipRect(0f, 0f, contentWidth.toFloat(), slice.height.toFloat())
                    canvas.translate(0f, -slice.offset.toFloat())
                    prepared[slice.index].draw(canvas)
                    canvas.restore()
                    top += slice.height
                }
                pdf.finishPage(page)
            }
            val file = newFile(note, "pdf")
            file.outputStream().use { pdf.writeTo(it) }
            file
        } finally {
            pdf.close()
        }
    }

    /** "2 / 5" centred in the bottom margin. */
    private fun drawPageNumber(canvas: Canvas, pageWidth: Int, pageHeight: Int, number: Int, total: Int, color: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = PAGE_NUMBER_SIZE
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("$number / $total", pageWidth / 2f, pageHeight - PAGE_MARGIN / 2f + PAGE_NUMBER_SIZE / 3f, paint)
    }

    /** A safe file name (no extension) for [note], used for saved and shared files. */
    fun baseName(note: Note): String =
        note.title.trim().replace(Regex("[^\\p{L}\\p{N} _-]"), "").trim().take(40).ifEmpty { "note" }

    /** Old exports are removed first so the cache never grows. */
    @Throws(IOException::class)
    private fun newFile(note: Note, extension: String): File {
        directory.listFiles()?.forEach { it.delete() }
        return File(directory, "${baseName(note)}.$extension")
    }

    private companion object {
        const val IMAGE_WIDTH = 1080
        const val IMAGE_MARGIN = 54
        const val MAX_IMAGE_HEIGHT = 8_000
        const val MAX_IMAGES = 20
        const val PAGE_MARGIN = 40
        const val PAGE_NUMBER_SIZE = 10f
    }
}
