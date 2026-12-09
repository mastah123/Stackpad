package com.stackpad.app.data.sync

import java.net.InetSocketAddress
import java.security.KeyStore
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509TrustManager

/**
 * The secure connection to the desktop. The phone presents its own certificate and only talks to
 * a server whose certificate has exactly the fingerprint it was given (from the QR code or the
 * pairing list).
 */
object PinnedTls {
    private const val CONNECT_TIMEOUT_MS = 4_000
    private const val READ_TIMEOUT_MS = 60_000

    private class PinnedTrust(private val fingerprint: String) : X509TrustManager {
        override fun checkClientTrusted(chain: Array<out X509Certificate>, authType: String) =
            throw CertificateException("not a server")

        override fun checkServerTrusted(chain: Array<out X509Certificate>, authType: String) {
            val found = chain.firstOrNull()?.let { DeviceCertificate.fingerprintOf(it.encoded) }
            if (found == null || !found.equals(fingerprint, ignoreCase = true)) {
                throw CertificateException("the certificate is not the one of the paired device")
            }
        }

        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }

    /** Opens a finished handshake to [host]:[port] or throws. */
    fun connect(host: String, port: Int, own: DeviceCertificate, serverFingerprint: String): SSLSocket {
        val keys = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
            load(null)
            setKeyEntry("device", own.privateKey, CharArray(0), arrayOf(own.certificate))
        }
        val keyManagers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
            .apply { init(keys, CharArray(0)) }.keyManagers
        val context = SSLContext.getInstance("TLS")
        context.init(keyManagers, arrayOf(PinnedTrust(serverFingerprint)), null)
        val socket = context.socketFactory.createSocket() as SSLSocket
        try {
            socket.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
            socket.soTimeout = READ_TIMEOUT_MS
            socket.startHandshake()
            return socket
        } catch (e: Exception) {
            runCatching { socket.close() }
            throw e
        }
    }
}
