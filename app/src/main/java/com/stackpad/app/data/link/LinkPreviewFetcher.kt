package com.stackpad.app.data.link

import android.graphics.BitmapFactory
import com.stackpad.app.data.media.MediaStorage
import com.stackpad.app.data.model.PreviewIssue
import com.stackpad.app.domain.link.HtmlMeta
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/** What was found for a link: its page title and a picture saved in the app's media folder. */
data class LinkPreview(
    val title: String?,
    val imageFile: String?,
    val issue: PreviewIssue? = null,
    val iconFile: String? = null,
    val siteName: String? = null,
    val summary: String? = null,
)

/**
 * Downloads the preview of a link: the picture itself when the address is a picture, otherwise
 * the page's title and Open Graph picture. The picture is saved with the note (media folder).
 * Only https addresses are used; a plain http address is tried as https.
 */
class LinkPreviewFetcher(private val media: MediaStorage) {

    /** The preview, or null when the network failed (so it can be tried again later). */
    suspend fun fetch(address: String): LinkPreview? = withContext(Dispatchers.IO) {
        try {
            val url = secure(address) ?: return@withContext LinkPreview(null, null)
            val response = open(url)
            response.use { reply ->
                val type = reply.contentType.orEmpty().lowercase()
                // Some servers label pictures "application/octet-stream"; the file name decides, and the
                // picture is checked when it is saved.
                val pictureAddress = HtmlMeta.looksLikeImageUrl(url) && !type.startsWith("text/")
                when {
                    type.startsWith("image/") || pictureAddress -> saveImage(reply.stream).let {
                        LinkPreview(null, it, if (it == null) PreviewIssue.FAILED else null)
                    }
                    type.startsWith("text/html") || type.isEmpty() -> {
                        val html = readText(reply.stream)
                        val meta = HtmlMeta.parse(html, reply.finalUrl)
                        val pictureUrl = meta.imageUrl?.let { secure(it) }
                        val (image, issue) = if (pictureUrl == null) {
                            null to PreviewIssue.NO_PICTURE
                        } else {
                            downloadImage(pictureUrl, reply.finalUrl)
                        }
                        // Without a picture the site's icon and description stand in for it.
                        val icon = if (image == null) meta.iconUrl?.let { secure(it) }?.let { downloadImage(it, reply.finalUrl).first } else null
                        LinkPreview(meta.title, image, issue, icon, meta.siteName, meta.description)
                    }
                    else -> LinkPreview(null, null)
                }
            }
        } catch (e: HttpStatusException) {
            LinkPreview(null, null, if (e.code in BLOCKED_CODES) PreviewIssue.BLOCKED else PreviewIssue.FAILED)
        } catch (e: IOException) {
            null
        } catch (e: SecurityException) {
            null
        }
    }

    /** Downloads a page's picture. [referer] is the page, which some picture servers insist on. */
    private fun downloadImage(url: String, referer: String): Pair<String?, PreviewIssue?> = try {
        open(url, referer).use { reply ->
            val saved = if (reply.contentType.orEmpty().lowercase().startsWith("text/")) null else saveImage(reply.stream)
            saved to if (saved == null) PreviewIssue.FAILED else null
        }
    } catch (e: HttpStatusException) {
        null to if (e.code in BLOCKED_CODES) PreviewIssue.BLOCKED else PreviewIssue.FAILED
    } catch (e: IOException) {
        null to PreviewIssue.FAILED
    }

    /** Saves the picture when it is readable; returns the stored file name. */
    private fun saveImage(stream: InputStream): String? {
        val name = media.newImageName()
        val target = media.file(name)
        try {
            var total = 0L
            target.outputStream().use { out ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val read = stream.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > MAX_IMAGE_BYTES) throw IOException("picture too large")
                    out.write(buffer, 0, read)
                }
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(target.path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                media.delete(name)
                return null
            }
            return name
        } catch (e: IOException) {
            media.delete(name)
            return null
        }
    }

    private fun readText(stream: InputStream): String {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        while (out.size() < MAX_HTML_BYTES) {
            val read = stream.read(buffer)
            if (read < 0) break
            out.write(buffer, 0, read)
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private class Reply(val connection: HttpURLConnection, val finalUrl: String) : AutoCloseable {
        val contentType: String? get() = connection.contentType
        val stream: InputStream get() = connection.inputStream
        override fun close() = connection.disconnect()
    }

    /** A server answered with an error code. */
    private class HttpStatusException(val code: Int) : IOException("HTTP $code")

    /**
     * Opens [start] like a browser would; a server that refuses it (403/429/401, as Wikimedia does
     * for unknown browsers) is asked again as the app, which such sites require.
     */
    private fun open(start: String, referer: String? = null): Reply {
        try {
            return openAs(BROWSER_AGENT, start, referer)
        } catch (e: HttpStatusException) {
            if (e.code !in BLOCKED_CODES) throw e
            return openAs(APP_AGENT, start, null)
        }
    }

    /** Opens [start], following up to a few redirects (only to https addresses). */
    private fun openAs(agent: String, start: String, referer: String?): Reply {
        var current = start
        repeat(MAX_REDIRECTS + 1) {
            val connection = (URL(current).openConnection() as HttpURLConnection).apply {
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", agent)
                setRequestProperty("Accept", "text/html,image/avif,image/webp,image/*;q=0.9,*/*;q=0.5")
                setRequestProperty("Accept-Language", "en-US,en;q=0.9")
                referer?.let { setRequestProperty("Referer", it) }
            }
            val code = connection.responseCode
            if (code in 300..399) {
                val next = connection.getHeaderField("Location")?.let { HtmlMeta.resolve(current, it) }?.let(::secure)
                connection.disconnect()
                current = next ?: throw IOException("bad redirect")
            } else if (code in 200..299) {
                return Reply(connection, current)
            } else {
                connection.disconnect()
                throw HttpStatusException(code)
            }
        }
        throw IOException("too many redirects")
    }

    private fun secure(address: String): String? {
        val trimmed = address.trim()
        return when {
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("http://", ignoreCase = true) -> "https://" + trimmed.substring(7)
            else -> null
        }
    }

    private companion object {
        const val TIMEOUT_MS = 8_000
        const val MAX_REDIRECTS = 4
        const val MAX_IMAGE_BYTES = 8L * 1024 * 1024
        const val MAX_HTML_BYTES = 512 * 1024
        val BLOCKED_CODES = setOf(401, 403, 429)
        const val APP_AGENT = "Stackpad/2.23 (Android notes app; link preview; +https://github.com/mastah123/stackpad)"
        const val BROWSER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
    }
}
