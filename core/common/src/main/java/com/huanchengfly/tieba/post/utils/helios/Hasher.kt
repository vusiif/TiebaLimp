package com.huanchengfly.tieba.post.utils.helios

import java.util.BitSet
import java.util.zip.CRC32

object Hasher {
    private sealed class Encoder(val start: Int, val flag: Int, val length: Int = 32) {
        abstract fun encode(bytes: ByteArray, off: Int, len: Int): BitSet
    }

    private class Crc32Encoder(start: Int, flag: Int) : Encoder(start, flag) {
        override fun encode(bytes: ByteArray, off: Int, len: Int): BitSet {
            val result = try {
                CRC32().apply { update(bytes, off, len) }.value
            } catch (_: Exception) {
                0xFFFFFFFFL
            }
            return BitSet.valueOf(longArrayOf(result))
        }
    }

    private class XXHashEncoder(start: Int, flag: Int) : Encoder(start, flag) {
        override fun encode(bytes: ByteArray, off: Int, len: Int): BitSet {
            val hash = XXHash32().apply { update(bytes, off, len) }.getValue()
            return BitSet.valueOf(longArrayOf(hash))
        }
    }

    private val encoders: Array<Encoder> = arrayOf(
        Crc32Encoder(8, 0),
        XXHashEncoder(0, 1),
        XXHashEncoder(1, 1),
        Crc32Encoder(7, 1),
    )

    @JvmStatic
    fun hash(bytes: ByteArray): ByteArray {
        val bits = BitSet(40).apply { set(0, 40, true) }
        val buffer = bytes.copyOf(bytes.size + (encoders.size + 1) * 5)
        bits.toByteArray().let { it.copyInto(buffer, destinationOffset = bytes.size) }

        for (i in encoders.indices) {
            val encoder = encoders[i]
            val len = bytes.size + (i + 1) * 5
            val encoded = encoder.encode(buffer, 0, len)
            val slice = bits.get(encoder.start, encoder.start + encoder.length)
            when (encoder.flag) {
                0 -> slice.and(encoded)
                2 -> slice.andNot(encoded)
                3 -> slice.or(encoded)
                else -> slice.xor(encoded)
            }
            for (bitIdx in 0 until encoder.length) {
                bits.set(encoder.start + bitIdx, slice.get(bitIdx))
            }
            bits.toByteArray().let { it.copyInto(buffer, destinationOffset = len) }
        }

        return bits.toByteArray().copyOf(5)
    }
}

private class XXHash32(private val seed: Int = 0) {
    private val state = IntArray(4)
    private val buffer = ByteArray(16)
    private var totalLen = 0
    private var bufSize = 0

    init {
        state[0] = seed - 1640531535 - 2048144777
        state[1] = seed - 2048144777
        state[2] = seed
        state[3] = seed + 1640531535
    }

    private fun readIntLE(data: ByteArray, offset: Int): Int {
        var acc = 0L
        for (idx in 0 until 4) {
            acc = acc or ((data[offset + idx].toLong() and 0xFFL) shl (idx * 8))
        }
        return (acc and 0xFFFFFFFFL).toInt()
    }

    private fun processBlock(data: ByteArray, offset: Int) {
        val v0 = Integer.rotateLeft(state[0] + readIntLE(data, offset) * -2048144777, 13)
        val v1 = Integer.rotateLeft(state[1] + readIntLE(data, offset + 4) * -2048144777, 13)
        val v2 = Integer.rotateLeft(state[2] + readIntLE(data, offset + 8) * -2048144777, 13)
        val v3 = Integer.rotateLeft(state[3] + readIntLE(data, offset + 12) * -2048144777, 13)
        state[0] = v0 * -1640531535
        state[1] = v1 * -1640531535
        state[2] = v2 * -1640531535
        state[3] = v3 * -1640531535
        bufSize = 0
    }

    fun update(data: ByteArray, offset: Int, length: Int) {
        if (length <= 0) return
        totalLen += length
        val end = offset + length
        if (bufSize + length < 16) {
            data.copyInto(buffer, destinationOffset = bufSize, startIndex = offset, endIndex = end)
            bufSize += length
            return
        }
        var pos = offset
        if (bufSize > 0) {
            val fill = 16 - bufSize
            data.copyInto(buffer, destinationOffset = bufSize, startIndex = offset, endIndex = offset + fill)
            processBlock(buffer, 0)
            pos = offset + fill
        }
        while (pos <= end - 16) {
            processBlock(data, pos)
            pos += 16
        }
        if (pos < end) {
            bufSize = end - pos
            data.copyInto(buffer, destinationOffset = 0, startIndex = pos, endIndex = end)
        }
    }

    fun getValue(): Long {
        var h32 = if (totalLen > 16) {
            Integer.rotateLeft(state[0], 1) +
                Integer.rotateLeft(state[1], 7) +
                Integer.rotateLeft(state[2], 12) +
                Integer.rotateLeft(state[3], 18)
        } else {
            state[2] + 374761393
        }
        h32 += totalLen
        var idx = 0
        while (idx <= bufSize - 4) {
            h32 = Integer.rotateLeft(h32 + readIntLE(buffer, idx) * -1028477379, 17) * 668265263
            idx += 4
        }
        while (idx < bufSize) {
            h32 = Integer.rotateLeft((buffer[idx].toInt() and 0xFF) * 374761393 + h32, 11) * -1640531535
            idx++
        }
        h32 = (h32 xor (h32 ushr 15)) * -2048144777
        h32 = (h32 xor (h32 ushr 13)) * -1028477379
        return (h32 xor (h32 ushr 16)).toLong() and 0xFFFFFFFFL
    }
}
