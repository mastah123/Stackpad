package com.stackpad.app.domain

import com.stackpad.app.domain.sync.Framing
import com.stackpad.app.domain.sync.PairingPayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.Base64

class PairingPayloadTest {
    private fun qr(json: String) = "stackpad://pair?d=" + Base64.getUrlEncoder().withoutPadding().encodeToString(json.toByteArray())

    // The shape the desktop app writes (camelCase fields).
    private val json =
        """{"version":1,"deviceId":"dev","deviceName":"My PC","addresses":["192.168.1.5"],"port":48500,"fingerprint":"ab","token":"cd","expiresAt":99}"""

    @Test
    fun readsWhatTheDesktopWrites() {
        val payload = PairingPayload.fromQrText(qr(json))!!
        assertEquals("dev", payload.deviceId)
        assertEquals(listOf("192.168.1.5"), payload.addresses)
        assertEquals(48500, payload.port)
        assertEquals(99L, payload.expiresAt)
        assertEquals(payload, PairingPayload.fromQrText("  " + qr(json) + "\n"))
    }

    @Test
    fun otherTextIsNotAPairingCode() {
        assertNull(PairingPayload.fromQrText("https://example.com"))
        assertNull(PairingPayload.fromQrText("stackpad://pair?d=@@@"))
        assertNull(PairingPayload.fromQrText(qr("""{"version":2,"deviceId":"d","deviceName":"n","addresses":["1.1.1.1"],"port":1,"fingerprint":"f","token":"t","expiresAt":1}""")))
        assertNull(PairingPayload.fromQrText(qr(json.replace("48500", "0"))))
        assertNull(PairingPayload.fromQrText(qr(json.replace("[\"192.168.1.5\"]", "[]"))))
    }

    @Test
    fun framesRoundTripAndHugeLengthsAreRefused() {
        val out = ByteArrayOutputStream()
        Framing.write(out, "one".toByteArray())
        Framing.write(out, ByteArray(0))
        val input = ByteArrayInputStream(out.toByteArray())
        assertEquals("one", String(Framing.read(input)))
        assertEquals(0, Framing.read(input).size)
        assertTrue(runCatching { Framing.read(ByteArrayInputStream(byteArrayOf(-1, -1, -1, -1))) }.exceptionOrNull() is IOException)
        assertTrue(runCatching { Framing.read(input) }.isFailure)
    }
}
