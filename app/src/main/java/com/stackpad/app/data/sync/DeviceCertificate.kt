package com.stackpad.app.data.sync

import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.File
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Date

/** This phone's certificate for the secure connection, made once and kept in app-private storage. */
class DeviceCertificate(val certificate: X509Certificate, val privateKey: PrivateKey) {
    val fingerprint: String get() = fingerprintOf(certificate.encoded)

    companion object {
        private const val TEN_YEARS_MS = 10L * 365 * 24 * 60 * 60 * 1000

        fun fingerprintOf(der: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(der).joinToString("") { "%02x".format(it) }

        /** The stored certificate in [dir], made and saved the first time. */
        fun loadOrCreate(dir: File): DeviceCertificate {
            val certFile = File(dir, "certificate.der")
            val keyFile = File(dir, "private-key.der")
            if (certFile.exists() && keyFile.exists()) {
                runCatching {
                    val cert = CertificateFactory.getInstance("X.509").generateCertificate(certFile.inputStream()) as X509Certificate
                    val key = KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(keyFile.readBytes()))
                    return DeviceCertificate(cert, key)
                }
            }
            val made = generate()
            dir.mkdirs()
            certFile.writeBytes(made.certificate.encoded)
            keyFile.writeBytes(made.privateKey.encoded)
            return made
        }

        /** An ECDSA P-256 certificate, the same kind the desktop app makes. */
        fun generate(): DeviceCertificate {
            val generator = KeyPairGenerator.getInstance("EC")
            generator.initialize(ECGenParameterSpec("secp256r1"))
            val pair = generator.generateKeyPair()
            val name = X500Name("CN=stackpad-android")
            val now = System.currentTimeMillis()
            val holder = JcaX509v3CertificateBuilder(
                name,
                BigInteger.valueOf(now),
                Date(now - 60_000),
                Date(now + TEN_YEARS_MS),
                name,
                pair.public,
            ).build(JcaContentSignerBuilder("SHA256withECDSA").build(pair.private))
            return DeviceCertificate(JcaX509CertificateConverter().getCertificate(holder), pair.private)
        }
    }
}
