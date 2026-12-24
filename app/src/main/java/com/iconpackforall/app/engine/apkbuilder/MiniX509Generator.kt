package com.iconpackforall.app.engine.apkbuilder

import java.io.ByteArrayOutputStream
import java.io.File
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.Signature
import java.security.spec.PKCS8EncodedKeySpec

data class SigningCredentials(
    val privateKey: PrivateKey,
    val certDer: ByteArray
)

/**
 * Pure Kotlin RSA-2048 keypair + self-signed X.509 v3 DER certificate generator.
 * Persists credentials in private app storage so every exported custom icon pack APK
 * (`com.iconpackforall.exported`) is signed with the exact same key and updates in-place.
 */
object MiniX509Generator {

    fun getOrCreateCredentials(storageDir: File): SigningCredentials {
        storageDir.mkdirs()
        val keyFile = File(storageDir, "exported_pack.pk8")
        val certFile = File(storageDir, "exported_pack.der")

        if (keyFile.exists() && certFile.exists()) {
            val loaded = runCatching {
                val keySpec = PKCS8EncodedKeySpec(keyFile.readBytes())
                val privateKey = KeyFactory.getInstance("RSA").generatePrivate(keySpec)
                SigningCredentials(privateKey, certFile.readBytes())
            }.getOrNull()
            if (loaded != null) return loaded
        }

        val generated = generateSelfSignedRsa2048()
        keyFile.writeBytes(generated.privateKey.encoded)
        certFile.writeBytes(generated.certDer)
        return generated
    }

    /** The certificate packs are signed with on this phone, or null if no pack was ever built here. */
    fun existingCertificate(storageDir: File): ByteArray? =
        File(storageDir, "exported_pack.der").takeIf { it.exists() }?.readBytes()

    fun generateSelfSignedRsa2048(): SigningCredentials {
        val kpg = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }
        val keyPair = kpg.generateKeyPair()

        // AlgorithmIdentifier: sha256WithRSAEncryption (OID 1.2.840.113549.1.1.11) + NULL
        val sha256WithRsaAlgId = derSequence(
            derOid(intArrayOf(1, 2, 840, 113549, 1, 1, 11)),
            derNull()
        )

        // Distinguished Name: CN=Icon Pack For All Exported
        val dn = derSequence(
            derSet(
                derSequence(
                    derOid(intArrayOf(2, 5, 4, 3)),
                    derUtf8String("Icon Pack For All Exported")
                )
            )
        )

        // Validity: 2024-01-01 to 2049-12-31 (UTCTime)
        val validity = derSequence(
            derUtcTime("240101000000Z"),
            derUtcTime("491231235959Z")
        )

        // TBSCertificate (v3 = integer 2, explicit tag [0])
        val version = derExplicitTag(0, derInteger(BigInteger.valueOf(2)))
        val serial = derInteger(BigInteger.valueOf(System.currentTimeMillis() and 0x7FFFFFFFFFFFFFFFL))
        val spki = keyPair.public.encoded // Already a valid DER SubjectPublicKeyInfo SEQUENCE

        val tbsCert = derSequence(
            version,
            serial,
            sha256WithRsaAlgId,
            dn,
            validity,
            dn,
            spki
        )

        val sigBytes = Signature.getInstance("SHA256withRSA").run {
            initSign(keyPair.private)
            update(tbsCert)
            sign()
        }

        val fullCert = derSequence(
            tbsCert,
            sha256WithRsaAlgId,
            derBitString(sigBytes)
        )

        return SigningCredentials(keyPair.private, fullCert)
    }

    private fun derLength(len: Int): ByteArray {
        return when {
            len < 0x80 -> byteArrayOf(len.toByte())
            len <= 0xFF -> byteArrayOf(0x81.toByte(), len.toByte())
            len <= 0xFFFF -> byteArrayOf(0x82.toByte(), (len ushr 8).toByte(), (len and 0xFF).toByte())
            else -> byteArrayOf(
                0x83.toByte(),
                (len ushr 16).toByte(),
                ((len ushr 8) and 0xFF).toByte(),
                (len and 0xFF).toByte()
            )
        }
    }

    private fun derTlv(tag: Int, content: ByteArray): ByteArray {
        val len = derLength(content.size)
        return ByteArrayOutputStream(1 + len.size + content.size).apply {
            write(tag)
            write(len)
            write(content)
        }.toByteArray()
    }

    private fun derSequence(vararg elements: ByteArray): ByteArray {
        val body = ByteArrayOutputStream().apply { elements.forEach { write(it) } }.toByteArray()
        return derTlv(0x30, body)
    }

    private fun derSet(vararg elements: ByteArray): ByteArray {
        val body = ByteArrayOutputStream().apply { elements.forEach { write(it) } }.toByteArray()
        return derTlv(0x31, body)
    }

    private fun derExplicitTag(tagNum: Int, inner: ByteArray): ByteArray {
        return derTlv(0xA0 or tagNum, inner)
    }

    private fun derNull(): ByteArray = byteArrayOf(0x05, 0x00)

    private fun derInteger(value: BigInteger): ByteArray = derTlv(0x02, value.toByteArray())

    private fun derUtf8String(text: String): ByteArray = derTlv(0x0C, text.toByteArray(Charsets.UTF_8))

    private fun derUtcTime(utc: String): ByteArray = derTlv(0x17, utc.toByteArray(Charsets.US_ASCII))

    private fun derBitString(bytes: ByteArray): ByteArray {
        val body = ByteArray(bytes.size + 1)
        body[0] = 0 // 0 unused bits
        System.arraycopy(bytes, 0, body, 1, bytes.size)
        return derTlv(0x03, body)
    }

    private fun derOid(nodes: IntArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(nodes[0] * 40 + nodes[1])
        for (i in 2 until nodes.size) {
            var v = nodes[i]
            val stack = IntArray(5)
            var count = 0
            stack[count++] = v and 0x7F
            v = v ushr 7
            while (v > 0) {
                stack[count++] = (v and 0x7F) or 0x80
                v = v ushr 7
            }
            for (j in count - 1 downTo 0) {
                out.write(stack[j])
            }
        }
        return derTlv(0x06, out.toByteArray())
    }
}
