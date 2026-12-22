package com.iconpackforall.app.engine.apkbuilder

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.security.Signature
import java.util.zip.CRC32
import java.util.zip.Deflater

/**
 * Pure Kotlin 4-byte-aligned APK ZIP packager + APK Signature Scheme v2 signer.
 *
 * Guarantees Android 11–15 (Galaxy S25 Ultra / One UI 7) installability:
 * - `resources.arsc` and all `.png` icons are STORED uncompressed and 4-byte aligned.
 * - Signed with APK Signature Scheme v2 (`RSASSA-PKCS1-v1_5` with SHA-256, alg ID `0x0103`),
 *   passing official `apksigner verify --verbose`.
 */
object ApkV2Signer {

    private const val APK_SIG_BLOCK_MAGIC = "APK Sig Block 42"
    private const val APK_SIGNATURE_SCHEME_V2_BLOCK_ID = 0x7109871a
    private const val SIGNATURE_RSA_PKCS1_V1_5_WITH_SHA256 = 0x0103
    private const val CHUNK_SIZE = 1024 * 1024 // 1 MB

    data class ApkEntry(
        val path: String,
        val data: ByteArray,
        val storeUncompressed: Boolean
    )

    private data class WrittenEntryMeta(
        val pathBytes: ByteArray,
        val method: Int,
        val crc32: Long,
        val compressedSize: Int,
        val uncompressedSize: Int,
        val localHeaderOffset: Int
    )

    fun buildAndSignApk(
        entries: List<ApkEntry>,
        credentials: SigningCredentials,
        outputFile: File
    ) {
        // 1. Write ZIP Section 1 (Local File Headers + Data) with 4-byte alignment for STORED entries
        val section1Out = ByteArrayOutputStream()
        val metas = ArrayList<WrittenEntryMeta>(entries.size)

        for (entry in entries) {
            val pathBytes = entry.path.toByteArray(Charsets.UTF_8)
            val crc = CRC32().apply { update(entry.data) }.value

            val payload: ByteArray
            val method: Int
            if (entry.storeUncompressed) {
                payload = entry.data
                method = 0 // STORED
            } else {
                payload = deflateRaw(entry.data)
                method = 8 // DEFLATED
            }

            val localOffset = section1Out.size()
            val extraLen = if (entry.storeUncompressed) {
                val dataStartNoExtra = localOffset + 30 + pathBytes.size
                (4 - (dataStartNoExtra % 4)) % 4
            } else {
                0
            }

            val lfh = ByteBuffer.allocate(30 + pathBytes.size + extraLen).order(ByteOrder.LITTLE_ENDIAN)
            lfh.putInt(0x04034b50) // Local File Header signature
            lfh.putShort(20.toShort()) // version needed
            lfh.putShort(0.toShort()) // flags
            lfh.putShort(method.toShort())
            lfh.putShort(0.toShort()) // mod time
            lfh.putShort(0x0021.toShort()) // mod date (1980-01-01 deterministic)
            lfh.putInt(crc.toInt())
            lfh.putInt(payload.size)
            lfh.putInt(entry.data.size)
            lfh.putShort(pathBytes.size.toShort())
            lfh.putShort(extraLen.toShort())
            lfh.put(pathBytes)
            for (p in 0 until extraLen) lfh.put(0.toByte())

            section1Out.write(lfh.array())
            section1Out.write(payload)

            metas.add(
                WrittenEntryMeta(
                    pathBytes = pathBytes,
                    method = method,
                    crc32 = crc,
                    compressedSize = payload.size,
                    uncompressedSize = entry.data.size,
                    localHeaderOffset = localOffset
                )
            )
        }

        val section1 = section1Out.toByteArray()

        // 2. Write ZIP Section 3 (Central Directory)
        val cdOut = ByteArrayOutputStream()
        for (m in metas) {
            val cdh = ByteBuffer.allocate(46 + m.pathBytes.size).order(ByteOrder.LITTLE_ENDIAN)
            cdh.putInt(0x02014b50) // Central Directory Header signature
            cdh.putShort(20.toShort()) // version made by
            cdh.putShort(20.toShort()) // version needed
            cdh.putShort(0.toShort()) // flags
            cdh.putShort(m.method.toShort())
            cdh.putShort(0.toShort()) // mod time
            cdh.putShort(0x0021.toShort()) // mod date
            cdh.putInt(m.crc32.toInt())
            cdh.putInt(m.compressedSize)
            cdh.putInt(m.uncompressedSize)
            cdh.putShort(m.pathBytes.size.toShort())
            cdh.putShort(0.toShort()) // extra len
            cdh.putShort(0.toShort()) // comment len
            cdh.putShort(0.toShort()) // disk start
            cdh.putShort(0.toShort()) // internal attrs
            cdh.putInt(0) // external attrs
            cdh.putInt(m.localHeaderOffset)
            cdh.put(m.pathBytes)
            cdOut.write(cdh.array())
        }
        val centralDir = cdOut.toByteArray()

        // 3. Build Section 4 EOCD with cdOffset = section1.size (spec requires offset of Signing Block for digest)
        val eocdForDigest = buildEocd(metas.size, centralDir.size, cdOffset = section1.size)

        // 4. Compute APK Signature Scheme v2 Merkle SHA-256 content digest across Sections 1, 3, and 4
        val contentDigest = computeV2Sha256Digest(section1, centralDir, eocdForDigest)

        // 5. Assemble v2 Signed Data, RSA signature, and APK Signing Block
        val digestsBlock = lenPrefixed(
            lenPrefixed(
                ByteBuffer.allocate(4 + 4 + contentDigest.size).order(ByteOrder.LITTLE_ENDIAN).apply {
                    putInt(SIGNATURE_RSA_PKCS1_V1_5_WITH_SHA256)
                    putInt(contentDigest.size)
                    put(contentDigest)
                }.array()
            )
        )
        val certsBlock = lenPrefixed(lenPrefixed(credentials.certDer))
        val additionalAttrsBlock = lenPrefixed(ByteArray(0))

        val signedData = concat(digestsBlock, certsBlock, additionalAttrsBlock)

        val signatureBytes = Signature.getInstance("SHA256withRSA").run {
            initSign(credentials.privateKey)
            update(signedData)
            sign()
        }

        val signaturesBlock = lenPrefixed(
            lenPrefixed(
                ByteBuffer.allocate(4 + 4 + signatureBytes.size).order(ByteOrder.LITTLE_ENDIAN).apply {
                    putInt(SIGNATURE_RSA_PKCS1_V1_5_WITH_SHA256)
                    putInt(signatureBytes.size)
                    put(signatureBytes)
                }.array()
            )
        )

        // Public key SPKI DER is already inside cert or derived? Extract exact SubjectPublicKeyInfo from cert!
        val pubKeySpki = extractSpkiFromCert(credentials.certDer)

        val signer = concat(
            lenPrefixed(signedData),
            signaturesBlock,
            lenPrefixed(pubKeySpki)
        )
        val v2SchemeValue = lenPrefixed(lenPrefixed(signer))

        val apkSigningBlock = buildApkSigningBlock(APK_SIGNATURE_SCHEME_V2_BLOCK_ID, v2SchemeValue)

        // 6. Patch final EOCD central directory offset to section1.size + apkSigningBlock.size
        val finalEocd = buildEocd(
            entryCount = metas.size,
            cdSize = centralDir.size,
            cdOffset = section1.size + apkSigningBlock.size
        )

        outputFile.parentFile?.mkdirs()
        FileOutputStream(outputFile).use { fos ->
            fos.write(section1)
            fos.write(apkSigningBlock)
            fos.write(centralDir)
            fos.write(finalEocd)
        }
    }

    private fun buildApkSigningBlock(pairId: Int, pairValue: ByteArray): ByteArray {
        // ID-value pair: uint64 len (= 4 + value.size) + uint32 id + value
        val pairLen = 4L + pairValue.size.toLong()
        val pairTotalBytes = 8 + 4 + pairValue.size
        // Block size field covers pairs + second size_uint64 (8) + magic (16)
        val blockSizeField = pairTotalBytes.toLong() + 8L + 16L
        val totalBlockBytes = 8 + blockSizeField.toInt()

        val buf = ByteBuffer.allocate(totalBlockBytes).order(ByteOrder.LITTLE_ENDIAN)
        buf.putLong(blockSizeField)
        buf.putLong(pairLen)
        buf.putInt(pairId)
        buf.put(pairValue)
        buf.putLong(blockSizeField)
        buf.put(APK_SIG_BLOCK_MAGIC.toByteArray(Charsets.US_ASCII))
        return buf.array()
    }

    private fun computeV2Sha256Digest(vararg sections: ByteArray): ByteArray {
        val chunkDigests = ArrayList<ByteArray>()
        val sha256 = MessageDigest.getInstance("SHA-256")
        val chunkHeader = ByteBuffer.allocate(5).order(ByteOrder.LITTLE_ENDIAN)

        for (section in sections) {
            var offset = 0
            while (offset < section.size) {
                val len = minOf(CHUNK_SIZE, section.size - offset)
                chunkHeader.clear()
                chunkHeader.put(0xa5.toByte())
                chunkHeader.putInt(len)
                sha256.reset()
                sha256.update(chunkHeader.array())
                sha256.update(section, offset, len)
                chunkDigests.add(sha256.digest())
                offset += len
            }
        }

        val topHeader = ByteBuffer.allocate(5).order(ByteOrder.LITTLE_ENDIAN).apply {
            put(0x5a.toByte())
            putInt(chunkDigests.size)
        }
        sha256.reset()
        sha256.update(topHeader.array())
        for (cd in chunkDigests) sha256.update(cd)
        return sha256.digest()
    }

    private fun buildEocd(entryCount: Int, cdSize: Int, cdOffset: Int): ByteArray {
        val buf = ByteBuffer.allocate(22).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(0x06054b50) // EOCD signature
        buf.putShort(0.toShort()) // disk number
        buf.putShort(0.toShort()) // cd disk
        buf.putShort(entryCount.toShort())
        buf.putShort(entryCount.toShort())
        buf.putInt(cdSize)
        buf.putInt(cdOffset)
        buf.putShort(0.toShort()) // comment len
        return buf.array()
    }

    private fun extractSpkiFromCert(certDer: ByteArray): ByteArray {
        val cf = java.security.cert.CertificateFactory.getInstance("X.509")
        val cert = cf.generateCertificate(certDer.inputStream())
        return cert.publicKey.encoded
    }

    private fun lenPrefixed(bytes: ByteArray): ByteArray {
        return ByteBuffer.allocate(4 + bytes.size).order(ByteOrder.LITTLE_ENDIAN).apply {
            putInt(bytes.size)
            put(bytes)
        }.array()
    }

    private fun concat(vararg arrays: ByteArray): ByteArray {
        val total = arrays.sumOf { it.size }
        val out = ByteArray(total)
        var pos = 0
        for (a in arrays) {
            System.arraycopy(a, 0, out, pos, a.size)
            pos += a.size
        }
        return out
    }

    private fun deflateRaw(input: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.DEFAULT_COMPRESSION, true)
        deflater.setInput(input)
        deflater.finish()
        val out = ByteArrayOutputStream(input.size)
        val buf = ByteArray(4096)
        while (!deflater.finished()) {
            val n = deflater.deflate(buf)
            if (n > 0) out.write(buf, 0, n)
        }
        deflater.end()
        return out.toByteArray()
    }
}
