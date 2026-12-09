package com.stackpad.app.domain.sync

import java.io.DataInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** Length-prefixed messages: 4 bytes (big endian) of length, then the bytes. Same as the desktop app. */
object Framing {
    /** The largest message accepted (a picture or recording is sent as one message). */
    const val MAX_FRAME = 64 * 1024 * 1024

    fun write(out: OutputStream, bytes: ByteArray) {
        if (bytes.size > MAX_FRAME) throw IOException("message too large")
        val n = bytes.size
        out.write(byteArrayOf((n ushr 24).toByte(), (n ushr 16).toByte(), (n ushr 8).toByte(), n.toByte()))
        out.write(bytes)
    }

    fun read(input: InputStream): ByteArray {
        val data = DataInputStream(input)
        val length = data.readInt()
        if (length < 0 || length > MAX_FRAME) throw IOException("message too large")
        return ByteArray(length).also { data.readFully(it) }
    }
}
