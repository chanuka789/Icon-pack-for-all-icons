package com.iconpackforall.app.engine.apkbuilder

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Pure Kotlin Android `resources.arsc` binary table writer for exported Icon Pack APKs.
 * Produces 100% spec-compliant `drawable` (NODPI), `xml`, and `string` resources readable by
 * Android 15, Samsung Good Lock Theme Park, Nova, Lawnchair, Niagara, and `aapt2`.
 */
object ArscWriter {

    const val DRAWABLE_TYPE_ID = 1 // 0x7f01xxxx
    const val XML_TYPE_ID = 2      // 0x7f02xxxx
    const val STRING_TYPE_ID = 3   // 0x7f03xxxx

    data class ResourceEntry(
        val keyName: String,
        val stringValue: String
    )

    fun resId(typeId: Int, entryIndex: Int): Int {
        return (0x7F shl 24) or ((typeId and 0xFF) shl 16) or (entryIndex and 0xFFFF)
    }

    fun build(
        packageName: String,
        drawables: List<ResourceEntry>,
        xmls: List<ResourceEntry>,
        strings: List<ResourceEntry>
    ): ByteArray {
        // 1. Global value string pool
        val valueStrings = ArrayList<String>(drawables.size + xmls.size + strings.size)
        val valueIndexMap = HashMap<String, Int>()
        fun valueIdx(v: String): Int {
            return valueIndexMap.getOrPut(v) {
                val i = valueStrings.size
                valueStrings.add(v)
                i
            }
        }
        drawables.forEach { valueIdx(it.stringValue) }
        xmls.forEach { valueIdx(it.stringValue) }
        strings.forEach { valueIdx(it.stringValue) }

        val globalStringPool = BinaryXmlWriter.encodeUtf16StringPool(valueStrings)

        // 2. Type string pool: ["drawable", "xml", "string"]
        val typeStringsPool = BinaryXmlWriter.encodeUtf16StringPool(listOf("drawable", "xml", "string"))

        // 3. Key string pool (resource entry names)
        val keyStrings = ArrayList<String>(drawables.size + xmls.size + strings.size)
        val keyIndexMap = HashMap<String, Int>()
        fun keyIdx(k: String): Int {
            return keyIndexMap.getOrPut(k) {
                val i = keyStrings.size
                keyStrings.add(k)
                i
            }
        }
        drawables.forEach { keyIdx(it.keyName) }
        xmls.forEach { keyIdx(it.keyName) }
        strings.forEach { keyIdx(it.keyName) }
        val keyStringsPool = BinaryXmlWriter.encodeUtf16StringPool(keyStrings)

        // 4. Encode TypeSpec + Type chunks for drawable (NODPI=0xFFFF, NOT 0xFFFE anydpi!), xml (default), string (default)
        val typeChunks = ByteArrayOutputStream()
        typeChunks.write(encodeTypeSpec(DRAWABLE_TYPE_ID, drawables.size))
        typeChunks.write(encodeTypeChunk(DRAWABLE_TYPE_ID, drawables, density = 0xFFFF, ::keyIdx, ::valueIdx))

        typeChunks.write(encodeTypeSpec(XML_TYPE_ID, xmls.size))
        typeChunks.write(encodeTypeChunk(XML_TYPE_ID, xmls, density = 0, ::keyIdx, ::valueIdx))

        typeChunks.write(encodeTypeSpec(STRING_TYPE_ID, strings.size))
        typeChunks.write(encodeTypeChunk(STRING_TYPE_ID, strings, density = 0, ::keyIdx, ::valueIdx))

        val typeChunksBytes = typeChunks.toByteArray()

        // 5. Encode ResTable_package (headerSize = 288)
        val pkgHeaderSize = 288
        val typeStringsOffset = pkgHeaderSize
        val keyStringsOffset = typeStringsOffset + typeStringsPool.size
        val pkgTotalSize = pkgHeaderSize + typeStringsPool.size + keyStringsPool.size + typeChunksBytes.size

        val pkgBuf = ByteBuffer.allocate(pkgTotalSize).order(ByteOrder.LITTLE_ENDIAN)
        pkgBuf.putShort(0x0200.toShort()) // RES_TABLE_PACKAGE_TYPE
        pkgBuf.putShort(pkgHeaderSize.toShort())
        pkgBuf.putInt(pkgTotalSize)
        pkgBuf.putInt(0x7F) // packageId

        // 128 UTF-16LE chars (256 bytes) for packageName
        val nameChars = CharArray(128)
        val copyLen = minOf(packageName.length, 127)
        for (i in 0 until copyLen) nameChars[i] = packageName[i]
        for (ch in nameChars) pkgBuf.putShort(ch.code.toShort())

        pkgBuf.putInt(typeStringsOffset)
        pkgBuf.putInt(3) // lastPublicType
        pkgBuf.putInt(keyStringsOffset)
        pkgBuf.putInt(keyStrings.size) // lastPublicKey
        pkgBuf.putInt(0) // typeIdOffset

        pkgBuf.put(typeStringsPool)
        pkgBuf.put(keyStringsPool)
        pkgBuf.put(typeChunksBytes)
        val pkgBytes = pkgBuf.array()

        // 6. Encode outer ResTable_header (12 bytes)
        val totalTableSize = 12 + globalStringPool.size + pkgBytes.size
        val tableBuf = ByteBuffer.allocate(totalTableSize).order(ByteOrder.LITTLE_ENDIAN)
        tableBuf.putShort(0x0002.toShort()) // RES_TABLE_TYPE
        tableBuf.putShort(12.toShort())
        tableBuf.putInt(totalTableSize)
        tableBuf.putInt(1) // packageCount
        tableBuf.put(globalStringPool)
        tableBuf.put(pkgBytes)
        return tableBuf.array()
    }

    private fun encodeTypeSpec(typeId: Int, entryCount: Int): ByteArray {
        val size = 16 + entryCount * 4
        val buf = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)
        buf.putShort(0x0202.toShort()) // RES_TABLE_TYPE_SPEC_TYPE
        buf.putShort(16.toShort())
        buf.putInt(size)
        buf.put(typeId.toByte())
        buf.put(0.toByte())
        buf.putShort(0.toShort())
        buf.putInt(entryCount)
        // Each entry config mask = 0 (no config variations)
        for (i in 0 until entryCount) buf.putInt(0)
        return buf.array()
    }

    private fun encodeTypeChunk(
        typeId: Int,
        entries: List<ResourceEntry>,
        density: Int,
        keyIdxOf: (String) -> Int,
        valIdxOf: (String) -> Int
    ): ByteArray {
        val configSize = 48
        val headerSize = 20 + configSize // 68 bytes
        val offsetsSize = entries.size * 4
        val entryRecordSize = 16 // 8-byte ResTable_entry + 8-byte Res_value
        val entriesStart = headerSize + offsetsSize
        val totalSize = entriesStart + entries.size * entryRecordSize

        val buf = ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN)
        buf.putShort(0x0201.toShort()) // RES_TABLE_TYPE_TYPE
        buf.putShort(headerSize.toShort())
        buf.putInt(totalSize)
        buf.put(typeId.toByte())
        buf.put(0.toByte()) // flags
        buf.putShort(0.toShort()) // reserved
        buf.putInt(entries.size)
        buf.putInt(entriesStart)

        // ResTable_config (48 bytes): size(4), imsi(4), locale(4), screenType(4: orientation, touchscreen, density), ...
        val configBytes = ByteBuffer.allocate(configSize).order(ByteOrder.LITTLE_ENDIAN)
        configBytes.putInt(configSize)
        configBytes.position(14) // offset of uint16_t density inside ResTable_config
        configBytes.putShort(density.toShort())
        buf.put(configBytes.array())

        // Offsets table
        for (i in entries.indices) {
            buf.putInt(i * entryRecordSize)
        }

        // Entry records
        for (entry in entries) {
            // ResTable_entry (8 bytes)
            buf.putShort(8.toShort()) // size
            buf.putShort(0.toShort()) // flags (simple value)
            buf.putInt(keyIdxOf(entry.keyName))
            // Res_value (8 bytes)
            buf.putShort(8.toShort()) // size
            buf.put(0.toByte()) // res0
            buf.put(BinaryXmlWriter.TYPE_STRING.toByte()) // dataType = TYPE_STRING
            buf.putInt(valIdxOf(entry.stringValue))
        }

        return buf.array()
    }
}
