package com.jobs.androidkotlin.demos

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.Base64
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream
import java.util.zip.Inflater
import java.util.zip.InflaterInputStream

internal object TextArchive {
    private const val marker = "JobsZlib1:"
    private val magic = marker.toByteArray(Charsets.UTF_8)
    private const val maxBytes = 2_000_000

    fun encode(value: String): String {
        val source = value.toByteArray(Charsets.UTF_8)
        require(source.size <= maxBytes) { "Text exceeds $maxBytes bytes" }
        val output = ByteArrayOutputStream()
        output.write(magic)
        val codec = Deflater(Deflater.DEFAULT_COMPRESSION, true)
        try {
            DeflaterOutputStream(output, codec).use { it.write(source) }
        } finally { codec.end() }
        return Base64.getEncoder().encodeToString(output.toByteArray())
    }

    fun decode(input: String): String {
        require(input.length <= maxBytes * 2) { "Archive exceeds size limit" }
        val compact = input.filterNot(Char::isWhitespace)
        val preRelease = compact.startsWith(marker)
        val bytes = Base64.getDecoder().decode(compact.removePrefix(marker))
        val decoded = when {
            preRelease -> expand(bytes, raw = false)
            hasMarker(bytes) -> expand(bytes.copyOfRange(magic.size, bytes.size), raw = true)
            else -> LegacyData(bytes).payload()
        }
        return Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(decoded)).toString()
    }

    private fun hasMarker(bytes: ByteArray): Boolean = bytes.size >= magic.size && magic.indices.all { bytes[it] == magic[it] }

    private fun expand(bytes: ByteArray, raw: Boolean): ByteArray {
        val codec = Inflater(raw)
        val encoded = if (raw) bytes.copyOf(bytes.size + 1) else bytes
        try {
            return InflaterInputStream(encoded.inputStream(), codec).use { stream ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(4096)
                while (true) {
                    val count = stream.read(buffer)
                    if (count < 0) break
                    check(output.size() + count <= maxBytes) { "Decoded text exceeds $maxBytes bytes" }
                    output.write(buffer, 0, count)
                }
                require(codec.finished()) { "Incomplete compressed payload" }
                output.toByteArray()
            }
        } finally { codec.end() }
    }

    private class LegacyData(private val bytes: ByteArray) {
        private val trailer = bytes.size - 32
        private val indexWidth: Int
        private val refWidth: Int
        private val count: Int
        private val root: Int
        private val offsets: Int
        init {
            require(bytes.size >= 40 && bytes.copyOfRange(0, 8).toString(Charsets.US_ASCII) == "bplist00") { "Unknown text archive" }
            indexWidth = number(trailer + 6, 1)
            refWidth = number(trailer + 7, 1)
            count = number(trailer + 8, 8)
            root = number(trailer + 16, 8)
            offsets = number(trailer + 24, 8)
            require(indexWidth in 1..8 && refWidth in 1..8 && offsets >= 8 && offsets + count.toLong() * indexWidth <= trailer)
        }
        private data class ObjectRange(val start: Int, val count: Int)
        private fun number(start: Int, width: Int): Int {
            require(width in 1..8 && start >= 0 && start <= bytes.size - width)
            var value = 0L
            for (index in start until start + width) {
                value = value * 256 + (bytes[index].toInt() and 255)
                require(value <= Int.MAX_VALUE) { "Archive number out of range" }
            }
            return value.toInt()
        }
        private fun item(index: Int, expectedType: Int): ObjectRange {
            require(index in 0 until count)
            val position = number(offsets + index * indexWidth, indexWidth)
            require(position in 8 until offsets)
            val kind = number(position, 1)
            require((kind ushr 4) == expectedType)
            val length = kind and 15
            if (expectedType == 8) return range(position + 1, length + 1)
            if (length != 15) return ObjectRange(position + 1, length)
            val next = number(position + 1, 1)
            require((next ushr 4) == 1 && (next and 15) <= 3)
            val space = 1 shl (next and 15)
            return ObjectRange(position + 2 + space, number(position + 2, space))
        }
        private fun range(start: Int, length: Int): ObjectRange {
            require(start in 8..offsets && length in 0..offsets - start)
            return ObjectRange(start, length)
        }
        private fun value(inObject: Int, key: String): Int {
            val dictionary = item(inObject, 13)
            require(dictionary.count.toLong() * refWidth * 2 <= offsets - dictionary.start)
            for (entry in 0 until dictionary.count) {
                val offset = dictionary.start + entry * refWidth
                val candidate = item(number(offset, refWidth), 5).let { range(it.start, it.count) }
                if (candidate.count == key.length && bytes.copyOfRange(candidate.start, candidate.start + candidate.count).toString(Charsets.US_ASCII) == key) {
                    return number(offset + dictionary.count * refWidth, refWidth)
                }
            }
            error("Invalid keyed archive")
        }
        fun payload(): ByteArray {
            val top = value(root, "\$top")
            val identifier = item(value(top, "root"), 8)
            val target = number(identifier.start, identifier.count)
            val objects = item(value(root, "\$objects"), 10)
            require(target in 0 until objects.count && objects.count.toLong() * refWidth <= offsets - objects.start)
            val result = item(number(objects.start + target * refWidth, refWidth), 4).let { range(it.start, it.count) }
            return bytes.copyOfRange(result.start, result.start + result.count)
        }
    }
}
