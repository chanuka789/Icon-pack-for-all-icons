package com.iconpackforall.app.engine.apkbuilder

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Pure Kotlin Android Binary XML (AXML) encoder for generating spec-compliant
 * `AndroidManifest.xml`, `res/xml/appfilter.xml`, and `res/xml/drawable.xml` on-device.
 */
object BinaryXmlWriter {

    const val ANDROID_NS = "http://schemas.android.com/apk/res/android"
    const val TYPE_REFERENCE = 0x01
    const val TYPE_STRING = 0x03
    const val TYPE_INT_DEC = 0x10
    const val TYPE_INT_BOOLEAN = 0x12

    // Standard android.R.attr resource IDs
    const val ATTR_LABEL = 0x01010001
    const val ATTR_ICON = 0x01010002
    const val ATTR_NAME = 0x01010003
    const val ATTR_HAS_CODE = 0x0101000c
    const val ATTR_EXPORTED = 0x01010010
    const val ATTR_MIN_SDK = 0x0101020c
    const val ATTR_VERSION_CODE = 0x0101021b
    const val ATTR_VERSION_NAME = 0x0101021c
    const val ATTR_TARGET_SDK = 0x01010270
    const val ATTR_COMPILE_SDK = 0x01010572

    data class XmlAttr(
        val namespace: String? = null,
        val name: String,
        val resourceId: Int? = null,
        val valueType: Int = TYPE_STRING,
        val stringValue: String? = null,
        val intData: Int = 0
    )

    data class XmlNode(
        val name: String,
        val attrs: List<XmlAttr> = emptyList(),
        val children: List<XmlNode> = emptyList()
    )

    fun encode(root: XmlNode, includeAndroidNamespace: Boolean = true): ByteArray {
        // 1. Collect all attribute names that carry a resourceId first so ResourceMap aligns 0..K-1
        val attrResIdMap = LinkedHashMap<String, Int>()
        val otherStrings = LinkedHashSet<String>()

        fun collect(node: XmlNode) {
            for (attr in node.attrs) {
                if (attr.resourceId != null) {
                    attrResIdMap[attr.name] = attr.resourceId
                } else {
                    otherStrings.add(attr.name)
                }
                if (attr.namespace != null) otherStrings.add(attr.namespace)
                if (attr.valueType == TYPE_STRING && attr.stringValue != null) {
                    otherStrings.add(attr.stringValue)
                }
            }
            otherStrings.add(node.name)
            node.children.forEach(::collect)
        }

        if (includeAndroidNamespace) {
            otherStrings.add("android")
            otherStrings.add(ANDROID_NS)
        }
        collect(root)

        val stringList = ArrayList<String>(attrResIdMap.size + otherStrings.size)
        val resIds = IntArray(attrResIdMap.size)
        var rIdx = 0
        for ((name, resId) in attrResIdMap) {
            stringList.add(name)
            resIds[rIdx++] = resId
        }
        for (s in otherStrings) {
            if (!attrResIdMap.containsKey(s)) {
                stringList.add(s)
            }
        }
        val stringIndex = stringList.withIndex().associate { it.value to it.index }

        fun idx(s: String?): Int = if (s == null) -1 else stringIndex.getValue(s)

        val stringPoolChunk = encodeUtf16StringPool(stringList)
        val resMapChunk = if (resIds.isNotEmpty()) encodeResourceMap(resIds) else ByteArray(0)

        val body = ByteArrayOutputStream()
        var lineNumber = 1

        if (includeAndroidNamespace) {
            body.write(encodeNamespace(isStart = true, line = lineNumber++, prefixIdx = idx("android"), uriIdx = idx(ANDROID_NS)))
        }

        fun writeNode(node: XmlNode) {
            val line = lineNumber++
            // Sort attributes: android:* (with resourceId) ordered by ascending resourceId as aapt2 expects
            val sortedAttrs = node.attrs.sortedWith(
                compareBy<XmlAttr> { it.resourceId == null }
                    .thenBy { it.resourceId ?: Int.MAX_VALUE }
                    .thenBy { it.name }
            )
            body.write(
                encodeStartTag(
                    line = line,
                    nameIdx = idx(node.name),
                    attrs = sortedAttrs,
                    idxOf = ::idx
                )
            )
            node.children.forEach(::writeNode)
            body.write(encodeEndTag(line = lineNumber++, nameIdx = idx(node.name)))
        }
        writeNode(root)

        if (includeAndroidNamespace) {
            body.write(encodeNamespace(isStart = false, line = lineNumber, prefixIdx = idx("android"), uriIdx = idx(ANDROID_NS)))
        }

        val bodyBytes = body.toByteArray()
        val totalSize = 8 + stringPoolChunk.size + resMapChunk.size + bodyBytes.size
        val out = ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN)
        out.putShort(0x0003.toShort()) // RES_XML_TYPE
        out.putShort(8.toShort())
        out.putInt(totalSize)
        out.put(stringPoolChunk)
        out.put(resMapChunk)
        out.put(bodyBytes)
        return out.array()
    }

    internal fun encodeUtf16StringPool(strings: List<String>): ByteArray {
        val offsets = IntArray(strings.size)
        val strData = ByteArrayOutputStream()

        for (i in strings.indices) {
            offsets[i] = strData.size()
            val s = strings[i]
            val len = s.length
            if (len > 0x7FFF) {
                val hi = ((len ushr 16) and 0x7FFF) or 0x8000
                val lo = len and 0xFFFF
                strData.write(hi and 0xFF)
                strData.write((hi ushr 8) and 0xFF)
                strData.write(lo and 0xFF)
                strData.write((lo ushr 8) and 0xFF)
            } else {
                strData.write(len and 0xFF)
                strData.write((len ushr 8) and 0xFF)
            }
            for (ch in s) {
                val code = ch.code
                strData.write(code and 0xFF)
                strData.write((code ushr 8) and 0xFF)
            }
            // UTF-16 NUL terminator
            strData.write(0)
            strData.write(0)
        }
        while (strData.size() % 4 != 0) strData.write(0)

        val strBytes = strData.toByteArray()
        val headerSize = 28
        val stringsStart = headerSize + strings.size * 4
        val chunkSize = stringsStart + strBytes.size

        val buf = ByteBuffer.allocate(chunkSize).order(ByteOrder.LITTLE_ENDIAN)
        buf.putShort(0x0001.toShort()) // RES_STRING_POOL_TYPE
        buf.putShort(headerSize.toShort())
        buf.putInt(chunkSize)
        buf.putInt(strings.size) // stringCount
        buf.putInt(0) // styleCount
        buf.putInt(0) // flags (UTF-16)
        buf.putInt(stringsStart)
        buf.putInt(0) // stylesStart
        for (off in offsets) buf.putInt(off)
        buf.put(strBytes)
        return buf.array()
    }

    private fun encodeResourceMap(resIds: IntArray): ByteArray {
        val chunkSize = 8 + resIds.size * 4
        val buf = ByteBuffer.allocate(chunkSize).order(ByteOrder.LITTLE_ENDIAN)
        buf.putShort(0x0180.toShort()) // RES_XML_RESOURCE_MAP_TYPE
        buf.putShort(8.toShort())
        buf.putInt(chunkSize)
        for (id in resIds) buf.putInt(id)
        return buf.array()
    }

    private fun encodeNamespace(isStart: Boolean, line: Int, prefixIdx: Int, uriIdx: Int): ByteArray {
        val buf = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN)
        buf.putShort((if (isStart) 0x0100 else 0x0101).toShort())
        buf.putShort(16.toShort())
        buf.putInt(24)
        buf.putInt(line)
        buf.putInt(-1) // comment
        buf.putInt(prefixIdx)
        buf.putInt(uriIdx)
        return buf.array()
    }

    private fun encodeStartTag(
        line: Int,
        nameIdx: Int,
        attrs: List<XmlAttr>,
        idxOf: (String?) -> Int
    ): ByteArray {
        val chunkSize = 36 + attrs.size * 20
        val buf = ByteBuffer.allocate(chunkSize).order(ByteOrder.LITTLE_ENDIAN)
        buf.putShort(0x0102.toShort()) // RES_XML_START_ELEMENT_TYPE
        buf.putShort(16.toShort())
        buf.putInt(chunkSize)
        buf.putInt(line)
        buf.putInt(-1) // comment
        buf.putInt(-1) // ns
        buf.putInt(nameIdx)
        buf.putShort(20.toShort()) // attributeStart
        buf.putShort(20.toShort()) // attributeSize
        buf.putShort(attrs.size.toShort())
        buf.putShort(0.toShort()) // idIndex
        buf.putShort(0.toShort()) // classIndex
        buf.putShort(0.toShort()) // styleIndex

        for (attr in attrs) {
            val nsIdx = idxOf(attr.namespace)
            val attrNameIdx = idxOf(attr.name)
            val rawValIdx = if (attr.valueType == TYPE_STRING) idxOf(attr.stringValue) else -1
            val data = if (attr.valueType == TYPE_STRING) rawValIdx else attr.intData

            buf.putInt(nsIdx)
            buf.putInt(attrNameIdx)
            buf.putInt(rawValIdx)
            // Res_value (8 bytes)
            buf.putShort(8.toShort())
            buf.put(0.toByte())
            buf.put(attr.valueType.toByte())
            buf.putInt(data)
        }
        return buf.array()
    }

    private fun encodeEndTag(line: Int, nameIdx: Int): ByteArray {
        val buf = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN)
        buf.putShort(0x0103.toShort()) // RES_XML_END_ELEMENT_TYPE
        buf.putShort(16.toShort())
        buf.putInt(24)
        buf.putInt(line)
        buf.putInt(-1) // comment
        buf.putInt(-1) // ns
        buf.putInt(nameIdx)
        return buf.array()
    }
}
