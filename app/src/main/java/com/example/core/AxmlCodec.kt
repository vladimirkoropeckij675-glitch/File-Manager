package com.example.core

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class DecodedManifestInfo(
    val xmlText: String,
    val packageName: String,
    val versionName: String,
    val versionCode: String,
    val minSdk: String,
    val targetSdk: String,
    val permissions: List<String>
)

/**
 * Real Android Binary XML (AXML) decoder for inspecting AndroidManifest.xml inside APKs,
 * plus a minimal binary AXML encoder for APK Studio builds.
 */
object AxmlCodec {

    private const val RES_XML_TYPE = 0x0003
    private const val RES_STRING_POOL_TYPE = 0x0001
    private const val RES_XML_RESOURCE_MAP_TYPE = 0x0180
    private const val RES_XML_START_NAMESPACE_TYPE = 0x0100
    private const val RES_XML_END_NAMESPACE_TYPE = 0x0101
    private const val RES_XML_START_ELEMENT_TYPE = 0x0102
    private const val RES_XML_END_ELEMENT_TYPE = 0x0103
    private const val RES_XML_CDATA_TYPE = 0x0104

    fun decodeAxml(bytes: ByteArray): DecodedManifestInfo {
        if (bytes.size < 8) {
            return DecodedManifestInfo("<!-- Empty manifest -->", "unknown", "1.0", "1", "24", "35", emptyList())
        }
        // Check if already plain text XML
        val head = String(bytes, 0, minOf(bytes.size, 64), Charsets.UTF_8).trimStart()
        if (head.startsWith("<?xml") || head.startsWith("<manifest")) {
            val text = String(bytes, Charsets.UTF_8)
            return extractInfoFromTextXml(text)
        }

        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val fileType = buf.short.toInt() and 0xFFFF
        if (fileType != RES_XML_TYPE) {
            return DecodedManifestInfo(
                xmlText = "<!-- Unrecognized binary manifest header: 0x${fileType.toString(16)} -->",
                packageName = "unknown",
                versionName = "1.0",
                versionCode = "1",
                minSdk = "?",
                targetSdk = "?",
                permissions = emptyList()
            )
        }

        val headerSize = buf.short.toInt() and 0xFFFF
        val fileSize = buf.int
        var pos = headerSize

        var strings = emptyList<String>()
        val xml = StringBuilder("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n")
        var indent = 0
        var pkgName = "unknown"
        var verName = "1.0"
        var verCode = "1"
        var minSdk = "?"
        var targetSdk = "?"
        val permissions = mutableListOf<String>()
        val nsPrefixes = mutableMapOf<String, String>()

        while (pos + 8 <= minOf(bytes.size, fileSize)) {
            val chunkType = getU16(bytes, pos)
            val chunkHeaderSize = getU16(bytes, pos + 2)
            val chunkSize = getI32(bytes, pos + 4)
            if (chunkSize <= 0 || pos + chunkSize > bytes.size) break

            when (chunkType) {
                RES_STRING_POOL_TYPE -> {
                    strings = parseStringPool(bytes, pos, chunkSize)
                }
                RES_XML_RESOURCE_MAP_TYPE -> {
                    // Resource ID map skipped cleanly
                }
                RES_XML_START_NAMESPACE_TYPE -> {
                    val prefixIdx = getI32(bytes, pos + 16)
                    val uriIdx = getI32(bytes, pos + 20)
                    val prefix = strings.getOrNull(prefixIdx) ?: "android"
                    val uri = strings.getOrNull(uriIdx) ?: ""
                    if (uri.isNotEmpty()) nsPrefixes[uri] = prefix
                }
                RES_XML_START_ELEMENT_TYPE -> {
                    val nsIdx = getI32(bytes, pos + 16)
                    val nameIdx = getI32(bytes, pos + 20)
                    val attrStart = getU16(bytes, pos + 24)
                    val attrSize = getU16(bytes, pos + 26)
                    val attrCount = getU16(bytes, pos + 28)
                    val tagName = strings.getOrNull(nameIdx) ?: "tag"

                    xml.append("  ".repeat(indent)).append('<').append(tagName)
                    if (indent == 0 && nsPrefixes.isNotEmpty()) {
                        nsPrefixes.forEach { (uri, pfx) ->
                            xml.append("\n    xmlns:").append(pfx).append("=\"").append(uri).append("\"")
                        }
                    }

                    val attrBase = pos + chunkHeaderSize + (attrStart - 20).coerceAtLeast(0)
                    for (a in 0 until attrCount) {
                        val aOff = pos + 16 + attrStart + a * attrSize
                        if (aOff + 20 > pos + chunkSize) break
                        val aNsIdx = getI32(bytes, aOff)
                        val aNameIdx = getI32(bytes, aOff + 4)
                        val aRawStrIdx = getI32(bytes, aOff + 8)
                        val aValType = bytes[aOff + 15].toInt() and 0xFF
                        val aValData = getI32(bytes, aOff + 16)

                        val attrName = strings.getOrNull(aNameIdx) ?: "attr_$a"
                        val nsUri = if (aNsIdx >= 0) strings.getOrNull(aNsIdx) else null
                        val nsPrefix = nsUri?.let { nsPrefixes[it] ?: "android" }
                        val fullAttrName = if (nsPrefix != null) "$nsPrefix:$attrName" else attrName

                        val attrValue = formatAttrValue(aValType, aValData, aRawStrIdx, strings)

                        xml.append(if (attrCount > 2) "\n" + "  ".repeat(indent + 1) else " ")
                        xml.append(fullAttrName).append("=\"").append(escapeXml(attrValue)).append('"')

                        if (tagName == "manifest") {
                            when (attrName) {
                                "package" -> pkgName = attrValue
                                "versionName" -> verName = attrValue
                                "versionCode" -> verCode = attrValue
                            }
                        } else if (tagName == "uses-sdk") {
                            when (attrName) {
                                "minSdkVersion" -> minSdk = attrValue
                                "targetSdkVersion" -> targetSdk = attrValue
                            }
                        } else if (tagName == "uses-permission" && attrName == "name") {
                            permissions.add(attrValue)
                        }
                    }
                    xml.append(">\n")
                    indent++
                }
                RES_XML_END_ELEMENT_TYPE -> {
                    indent = (indent - 1).coerceAtLeast(0)
                    val nameIdx = getI32(bytes, pos + 20)
                    val tagName = strings.getOrNull(nameIdx) ?: "tag"
                    xml.append("  ".repeat(indent)).append("</").append(tagName).append(">\n")
                }
                RES_XML_CDATA_TYPE -> {
                    val dataIdx = getI32(bytes, pos + 16)
                    val text = strings.getOrNull(dataIdx) ?: ""
                    if (text.isNotBlank()) {
                        xml.append("  ".repeat(indent)).append(escapeXml(text)).append('\n')
                    }
                }
            }

            pos += chunkSize
        }

        return DecodedManifestInfo(
            xmlText = xml.toString(),
            packageName = pkgName,
            versionName = verName,
            versionCode = verCode,
            minSdk = minSdk,
            targetSdk = targetSdk,
            permissions = permissions.distinct()
        )
    }

    private fun extractInfoFromTextXml(xml: String): DecodedManifestInfo {
        fun attr(name: String): String {
            val regex = Regex("""(?:android:)?$name\s*=\s*"([^"]+)"""")
            return regex.find(xml)?.groupValues?.getOrNull(1) ?: ""
        }
        val perms = Regex("""<uses-permission[^>]*name="([^"]+)"""")
            .findAll(xml).map { it.groupValues[1] }.toList()
        return DecodedManifestInfo(
            xmlText = xml,
            packageName = attr("package").ifBlank { "com.apexmods.app" },
            versionName = attr("versionName").ifBlank { "1.0" },
            versionCode = attr("versionCode").ifBlank { "1" },
            minSdk = attr("minSdkVersion").ifBlank { "24" },
            targetSdk = attr("targetSdkVersion").ifBlank { "35" },
            permissions = perms
        )
    }

    private fun parseStringPool(bytes: ByteArray, offset: Int, size: Int): List<String> {
        val stringCount = getI32(bytes, offset + 8)
        val flags = getI32(bytes, offset + 16)
        val stringsStart = getI32(bytes, offset + 20)
        val isUtf8 = (flags and (1 shl 8)) != 0
        val offsetsStart = offset + 28
        val dataBase = offset + stringsStart
        val list = ArrayList<String>(stringCount.coerceAtLeast(0))

        for (i in 0 until stringCount) {
            val offPos = offsetsStart + i * 4
            if (offPos + 4 > offset + size) break
            val relOff = getI32(bytes, offPos)
            val strPos = dataBase + relOff
            if (strPos < 0 || strPos >= bytes.size) {
                list.add("")
                continue
            }
            if (isUtf8) {
                var p = strPos
                // Skip UTF-16 char length (1 or 2 bytes)
                val first = bytes[p].toInt() and 0xFF
                p += if ((first and 0x80) != 0) 2 else 1
                // Read UTF-8 byte length (1 or 2 bytes)
                val b0 = bytes.getOrNull(p)?.toInt()?.and(0xFF) ?: 0
                val byteLen: Int
                if ((b0 and 0x80) != 0) {
                    val b1 = bytes.getOrNull(p + 1)?.toInt()?.and(0xFF) ?: 0
                    byteLen = ((b0 and 0x7F) shl 8) or b1
                    p += 2
                } else {
                    byteLen = b0
                    p += 1
                }
                val safeLen = byteLen.coerceIn(0, (bytes.size - p).coerceAtLeast(0))
                list.add(String(bytes, p, safeLen, Charsets.UTF_8))
            } else {
                var p = strPos
                val len0 = getU16(bytes, p)
                val charLen: Int
                if ((len0 and 0x8000) != 0) {
                    val len1 = getU16(bytes, p + 2)
                    charLen = ((len0 and 0x7FFF) shl 16) or len1
                    p += 4
                } else {
                    charLen = len0
                    p += 2
                }
                val byteLen = (charLen * 2).coerceIn(0, (bytes.size - p).coerceAtLeast(0))
                list.add(String(bytes, p, byteLen, Charsets.UTF_16LE))
            }
        }
        return list
    }

    private fun formatAttrValue(type: Int, data: Int, rawStrIdx: Int, strings: List<String>): String {
        return when (type) {
            0x03 -> strings.getOrNull(data) ?: strings.getOrNull(rawStrIdx) ?: ""
            0x01 -> "@0x${data.toUInt().toString(16).padStart(8, '0')}"
            0x02 -> "?0x${data.toUInt().toString(16).padStart(8, '0')}"
            0x04 -> java.lang.Float.intBitsToFloat(data).toString()
            0x10 -> data.toString()
            0x11 -> "0x${data.toUInt().toString(16)}"
            0x12 -> if (data != 0) "true" else "false"
            else -> strings.getOrNull(rawStrIdx) ?: "0x${data.toUInt().toString(16)}"
        }
    }

    /**
     * Builds a valid binary AXML AndroidManifest.xml with package, versionName, versionCode,
     * minSdk, targetSdk, application label, and MainActivity so built APKs decode cleanly.
     */
    fun encodeSimpleManifestAxml(
        packageName: String,
        appLabel: String,
        versionName: String = "1.0.0",
        versionCode: Int = 1,
        minSdk: Int = 24,
        targetSdk: Int = 35
    ): ByteArray {
        val pool = listOf(
            "android",
            "http://schemas.android.com/apk/res/android",
            "manifest",
            "package",
            packageName,
            "versionCode",
            "versionName",
            versionName,
            "uses-sdk",
            "minSdkVersion",
            "targetSdkVersion",
            "application",
            "label",
            appLabel,
            "activity",
            "name",
            ".MainActivity",
            "exported"
        )

        val stringPoolChunk = buildStringPoolChunk(pool)
        val body = ByteArrayOutputStream()
        body.write(stringPoolChunk)

        // Start namespace android -> http://schemas.android.com/apk/res/android
        body.write(buildNamespaceChunk(RES_XML_START_NAMESPACE_TYPE, 0, 1))

        // <manifest package="..." android:versionCode="..." android:versionName="...">
        body.write(
            buildStartElementChunk(
                nsIdx = -1,
                nameIdx = 2,
                attrs = listOf(
                    AxmlAttr(-1, 3, 4, 0x03, 4),
                    AxmlAttr(1, 5, -1, 0x10, versionCode),
                    AxmlAttr(1, 6, 7, 0x03, 7)
                )
            )
        )

        // <uses-sdk android:minSdkVersion="..." android:targetSdkVersion="..."/>
        body.write(
            buildStartElementChunk(
                nsIdx = -1,
                nameIdx = 8,
                attrs = listOf(
                    AxmlAttr(1, 9, -1, 0x10, minSdk),
                    AxmlAttr(1, 10, -1, 0x10, targetSdk)
                )
            )
        )
        body.write(buildEndElementChunk(-1, 8))

        // <application android:label="...">
        body.write(
            buildStartElementChunk(
                nsIdx = -1,
                nameIdx = 11,
                attrs = listOf(AxmlAttr(1, 12, 13, 0x03, 13))
            )
        )

        // <activity android:name=".MainActivity" android:exported="true"/>
        body.write(
            buildStartElementChunk(
                nsIdx = -1,
                nameIdx = 14,
                attrs = listOf(
                    AxmlAttr(1, 15, 16, 0x03, 16),
                    AxmlAttr(1, 17, -1, 0x12, -1)
                )
            )
        )
        body.write(buildEndElementChunk(-1, 14))
        body.write(buildEndElementChunk(-1, 11))
        body.write(buildEndElementChunk(-1, 2))
        body.write(buildNamespaceChunk(RES_XML_END_NAMESPACE_TYPE, 0, 1))

        val bodyBytes = body.toByteArray()
        val totalSize = 8 + bodyBytes.size
        val out = ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN)
        out.putShort(RES_XML_TYPE.toShort())
        out.putShort(8)
        out.putInt(totalSize)
        out.put(bodyBytes)
        return out.array()
    }

    private data class AxmlAttr(
        val nsIdx: Int,
        val nameIdx: Int,
        val rawStrIdx: Int,
        val valueType: Int,
        val valueData: Int
    )

    private fun buildStringPoolChunk(strings: List<String>): ByteArray {
        val offsets = IntArray(strings.size)
        val dataOut = ByteArrayOutputStream()
        strings.forEachIndexed { idx, s ->
            offsets[idx] = dataOut.size()
            val utf16 = s.toByteArray(Charsets.UTF_16LE)
            dataOut.write(s.length and 0xFF)
            dataOut.write((s.length ushr 8) and 0xFF)
            dataOut.write(utf16)
            dataOut.write(0)
            dataOut.write(0)
        }
        while (dataOut.size() % 4 != 0) dataOut.write(0)

        val strData = dataOut.toByteArray()
        val headerSize = 28
        val stringsStart = headerSize + strings.size * 4
        val totalSize = stringsStart + strData.size

        val buf = ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN)
        buf.putShort(RES_STRING_POOL_TYPE.toShort())
        buf.putShort(headerSize.toShort())
        buf.putInt(totalSize)
        buf.putInt(strings.size)
        buf.putInt(0) // styleCount
        buf.putInt(0) // flags (UTF-16)
        buf.putInt(stringsStart)
        buf.putInt(0) // stylesStart
        offsets.forEach { buf.putInt(it) }
        buf.put(strData)
        return buf.array()
    }

    private fun buildNamespaceChunk(type: Int, prefixIdx: Int, uriIdx: Int): ByteArray {
        val buf = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN)
        buf.putShort(type.toShort())
        buf.putShort(16)
        buf.putInt(24)
        buf.putInt(1)
        buf.putInt(-1)
        buf.putInt(prefixIdx)
        buf.putInt(uriIdx)
        return buf.array()
    }

    private fun buildStartElementChunk(nsIdx: Int, nameIdx: Int, attrs: List<AxmlAttr>): ByteArray {
        val size = 36 + attrs.size * 20
        val buf = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)
        buf.putShort(RES_XML_START_ELEMENT_TYPE.toShort())
        buf.putShort(16)
        buf.putInt(size)
        buf.putInt(1)
        buf.putInt(-1)
        buf.putInt(nsIdx)
        buf.putInt(nameIdx)
        buf.putShort(20) // attrStart
        buf.putShort(20) // attrSize
        buf.putShort(attrs.size.toShort())
        buf.putShort(0) // idIndex
        buf.putShort(0) // classIndex
        buf.putShort(0) // styleIndex
        for (a in attrs) {
            buf.putInt(a.nsIdx)
            buf.putInt(a.nameIdx)
            buf.putInt(a.rawStrIdx)
            buf.putShort(8)
            buf.put(0)
            buf.put(a.valueType.toByte())
            buf.putInt(a.valueData)
        }
        return buf.array()
    }

    private fun buildEndElementChunk(nsIdx: Int, nameIdx: Int): ByteArray {
        val buf = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN)
        buf.putShort(RES_XML_END_ELEMENT_TYPE.toShort())
        buf.putShort(16)
        buf.putInt(24)
        buf.putInt(1)
        buf.putInt(-1)
        buf.putInt(nsIdx)
        buf.putInt(nameIdx)
        return buf.array()
    }

    private fun getU16(b: ByteArray, off: Int): Int {
        if (off + 2 > b.size) return 0
        return (b[off].toInt() and 0xFF) or ((b[off + 1].toInt() and 0xFF) shl 8)
    }

    private fun getI32(b: ByteArray, off: Int): Int {
        if (off + 4 > b.size) return 0
        return (b[off].toInt() and 0xFF) or
            ((b[off + 1].toInt() and 0xFF) shl 8) or
            ((b[off + 2].toInt() and 0xFF) shl 16) or
            ((b[off + 3].toInt() and 0xFF) shl 24)
    }

    private fun escapeXml(raw: String): String =
        raw.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
}
