package com.visionai.smartcamera.data.model

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipFile

/**
 * Metadata extracted directly from a real TFLite FlatBuffer (.tflite) file
 * without requiring native inference initialization or extra dependencies.
 */
data class TfliteModelSpec(
    val isValidFlatBuffer: Boolean,
    val inputWidth: Int = 320,
    val inputHeight: Int = 320,
    val inputChannels: Int = 3,
    val inputType: String = "UINT8",
    val outputCount: Int = 0,
    val description: String = "",
    val embeddedLabels: List<String> = emptyList()
) {
    val isQuantized: Boolean
        get() = inputType == "UINT8" || inputType == "INT8"
}

object TfliteModelInspector {

    private const val MIN_HEADER_BYTES = 16
    private const val MAX_DIRECT_READ_BYTES = 24L * 1024L * 1024L

    fun isValidTfliteHeader(headerBytes: ByteArray): Boolean {
        if (headerBytes.size < 8) return false
        return headerBytes[4] == 'T'.code.toByte() &&
            headerBytes[5] == 'F'.code.toByte() &&
            headerBytes[6] == 'L'.code.toByte() &&
            headerBytes[7] == '3'.code.toByte()
    }

    fun inspectFile(file: File): TfliteModelSpec {
        if (!file.exists() || !file.canRead() || file.length() < MIN_HEADER_BYTES) {
            return TfliteModelSpec(isValidFlatBuffer = false)
        }
        val header = runCatching {
            file.inputStream().use { stream ->
                val bytes = ByteArray(8)
                val read = stream.read(bytes)
                if (read == 8) bytes else null
            }
        }.getOrNull() ?: return TfliteModelSpec(isValidFlatBuffer = false)

        if (!isValidTfliteHeader(header)) {
            return TfliteModelSpec(isValidFlatBuffer = false)
        }

        val embeddedLabels = extractEmbeddedLabels(file)

        if (file.length() > MAX_DIRECT_READ_BYTES) {
            return TfliteModelSpec(
                isValidFlatBuffer = true,
                outputCount = 4,
                embeddedLabels = embeddedLabels
            )
        }

        return runCatching {
            val bytes = file.readBytes()
            val parsed = parseFlatBuffer(bytes)
            parsed.copy(embeddedLabels = embeddedLabels)
        }.getOrElse {
            TfliteModelSpec(
                isValidFlatBuffer = true,
                embeddedLabels = embeddedLabels
            )
        }
    }

    fun parseFlatBuffer(data: ByteArray): TfliteModelSpec {
        if (data.size < MIN_HEADER_BYTES || !isValidTfliteHeader(data)) {
            return TfliteModelSpec(isValidFlatBuffer = false)
        }
        val bb = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)

        fun u32(off: Int): Int = bb.getInt(off)
        fun i32(off: Int): Int = bb.getInt(off)
        fun u16(off: Int): Int = bb.getShort(off).toInt() and 0xFFFF
        fun u8(off: Int): Int = bb.get(off).toInt() and 0xFF
        fun inBounds(off: Int, len: Int = 4): Boolean = off >= 0 && len >= 0 && off + len <= data.size

        fun fieldOffset(table: Int, slot: Int): Int {
            if (!inBounds(table, 4)) return 0
            val vtable = table - i32(table)
            if (!inBounds(vtable, 4)) return 0
            val vtSize = u16(vtable)
            val entryOff = 4 + slot * 2
            if (entryOff + 2 > vtSize || !inBounds(vtable + entryOff, 2)) return 0
            val rel = u16(vtable + entryOff)
            return if (rel == 0) 0 else table + rel
        }

        fun indirect(pos: Int): Int = if (inBounds(pos, 4)) pos + u32(pos) else -1

        fun vectorInfo(table: Int, slot: Int): Pair<Int, Int> {
            val fo = fieldOffset(table, slot)
            if (fo == 0) return 0 to 0
            val vecPos = indirect(fo)
            if (vecPos < 0 || !inBounds(vecPos, 4)) return 0 to 0
            val count = u32(vecPos)
            if (count < 0 || vecPos + 4L + count * 4L > data.size) return 0 to 0
            return (vecPos + 4) to count
        }

        fun readString(table: Int, slot: Int): String {
            val fo = fieldOffset(table, slot)
            if (fo == 0) return ""
            val strPos = indirect(fo)
            if (strPos < 0 || !inBounds(strPos, 4)) return ""
            val len = u32(strPos)
            if (len < 0 || !inBounds(strPos + 4, len)) return ""
            return String(data, strPos + 4, len, Charsets.UTF_8)
        }

        val root = u32(0)
        if (!inBounds(root, 4)) return TfliteModelSpec(isValidFlatBuffer = false)

        // Model table slots: 2=subgraphs, 3=description
        val description = readString(root, 3)
        val (sgVec, sgLen) = vectorInfo(root, 2)
        if (sgLen <= 0) {
            return TfliteModelSpec(isValidFlatBuffer = true, description = description)
        }
        val sg0 = indirect(sgVec)
        if (sg0 < 0) return TfliteModelSpec(isValidFlatBuffer = true, description = description)

        // SubGraph table slots: 0=tensors, 1=inputs, 2=outputs
        val (tVec, tLen) = vectorInfo(sg0, 0)
        val (inVec, inLen) = vectorInfo(sg0, 1)
        val (_, outLen) = vectorInfo(sg0, 2)

        var inputWidth = 320
        var inputHeight = 320
        var inputChannels = 3
        var inputType = "UINT8"

        if (inLen > 0 && tLen > 0) {
            val inputTensorIdx = i32(inVec)
            if (inputTensorIdx in 0 until tLen) {
                val tensorTable = indirect(tVec + inputTensorIdx * 4)
                if (tensorTable >= 0) {
                    // Tensor table slots: 0=shape, 1=type
                    val (shapeVec, shapeLen) = vectorInfo(tensorTable, 0)
                    if (shapeLen == 4) {
                        val h = i32(shapeVec + 4)
                        val w = i32(shapeVec + 8)
                        val c = i32(shapeVec + 12)
                        if (h > 0 && w > 0 && c > 0) {
                            inputHeight = h
                            inputWidth = w
                            inputChannels = c
                        }
                    }
                    val typeFo = fieldOffset(tensorTable, 1)
                    val typeCode = if (typeFo != 0 && inBounds(typeFo, 1)) u8(typeFo) else 0
                    inputType = tensorTypeName(typeCode)
                }
            }
        }

        return TfliteModelSpec(
            isValidFlatBuffer = true,
            inputWidth = inputWidth,
            inputHeight = inputHeight,
            inputChannels = inputChannels,
            inputType = inputType,
            outputCount = outLen,
            description = description
        )
    }

    fun extractEmbeddedLabels(file: File): List<String> {
        return runCatching {
            ZipFile(file).use { zip ->
                val entry = zip.getEntry("labelmap.txt")
                    ?: zip.getEntry("labels.txt")
                    ?: zip.entries().asSequence().firstOrNull {
                        it.name.endsWith(".txt", ignoreCase = true) && !it.name.contains("/")
                    }
                    ?: return@use emptyList()
                zip.getInputStream(entry).bufferedReader(Charsets.UTF_8).use { reader ->
                    reader.readLines().map { it.trim() }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun tensorTypeName(code: Int): String = when (code) {
        0 -> "FLOAT32"
        1 -> "FLOAT16"
        2 -> "INT32"
        3 -> "UINT8"
        4 -> "INT64"
        5 -> "STRING"
        6 -> "BOOL"
        7 -> "INT16"
        9 -> "INT8"
        else -> "FLOAT32"
    }
}
