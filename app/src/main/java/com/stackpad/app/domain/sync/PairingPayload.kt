package com.stackpad.app.domain.sync

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.Base64

/** What the QR code on the PC holds (same fields as the desktop app's `PairingPayload`). */
@Serializable
data class PairingPayload(
    val version: Int,
    val deviceId: String,
    val deviceName: String,
    val addresses: List<String>,
    val port: Int,
    /** SHA-256 of the PC's certificate; the phone only talks to a server with this one. */
    val fingerprint: String,
    val token: String,
    /** When the token stops working, on the PC's clock. */
    val expiresAt: Long,
) {
    companion object {
        const val VERSION = 1
        private const val PREFIX = "stackpad://pair?d="
        private val json = Json { ignoreUnknownKeys = true }

        /** Null when [text] is not a Stackpad pairing code, or is from a newer version. */
        fun fromQrText(text: String): PairingPayload? {
            val encoded = text.trim().removePrefix(PREFIX).takeIf { text.trim().startsWith(PREFIX) } ?: return null
            return try {
                val payload = json.decodeFromString<PairingPayload>(String(Base64.getUrlDecoder().decode(encoded), Charsets.UTF_8))
                payload.takeIf { it.version == VERSION && it.port in 1..65535 && it.addresses.isNotEmpty() }
            } catch (e: IllegalArgumentException) {
                null
            } catch (e: kotlinx.serialization.SerializationException) {
                null
            }
        }
    }
}
