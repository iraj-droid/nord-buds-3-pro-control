package com.jariones.nordbuds3pro.protocol

import java.io.ByteArrayOutputStream

/**
 * Decoded OPOv1 RFCOMM frame.
 *
 * Whole wire format:
 *   AA <TotalLen LEB128> 00 00 <Cmd u16 LE> <Seq u8> <PayLen u16 LE> <Payload...>
 *
 * Sliced wire format:
 *   AA <TotalLen LEB128> <Slice 01|02|03> 00 <Fsn u8> <Chunk...>
 */
data class OpoFrame(
    val cmd: Int,
    val seq: Int,
    val payload: ByteArray,
    val raw: ByteArray = ByteArray(0)
) {
    val isReply: Boolean get() = (cmd and 0x8000) != 0
    val baseCmd: Int get() = cmd and 0x7FFF

    fun toHexString(): String =
        (if (raw.isNotEmpty()) raw else OpoWireCodec.encode(cmd, seq, payload)).toHex()

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is OpoFrame) return false
        return cmd == other.cmd && seq == other.seq && payload.contentEquals(other.payload)
    }

    override fun hashCode(): Int {
        var result = cmd
        result = 31 * result + seq
        result = 31 * result + payload.contentHashCode()
        return result
    }
}

object OpoWireCodec {

    const val START_BYTE: Byte = 0xAA.toByte()
    const val SLICE_WHOLE = 0x00
    const val SLICE_FIRST = 0x01
    const val SLICE_MIDDLE = 0x02
    const val SLICE_LAST = 0x03

    /**
     * Encodes a single whole OPOv1 frame using standard LEB128 for TotalLen.
     */
    fun encode(cmd: Int, seq: Int, payload: ByteArray = ByteArray(0)): ByteArray {
        val totalLen = 7 + payload.size
        val lenBytes = encodeLeb128(totalLen)
        val out = ByteArrayOutputStream(1 + lenBytes.size + totalLen)
        out.write(START_BYTE.toInt())
        out.write(lenBytes)
        out.write(SLICE_WHOLE)
        out.write(0x00)
        out.write(cmd and 0xFF)
        out.write((cmd ushr 8) and 0xFF)
        out.write(seq and 0xFF)
        out.write(payload.size and 0xFF)
        out.write((payload.size ushr 8) and 0xFF)
        out.write(payload)
        return out.toByteArray()
    }

    fun encodeLeb128(value: Int): ByteArray {
        require(value >= 0) { "LEB128 value must be non-negative" }
        val out = ByteArrayOutputStream(3)
        var v = value
        do {
            var byte = v and 0x7F
            v = v ushr 7
            if (v != 0) byte = byte or 0x80
            out.write(byte)
        } while (v != 0)
        return out.toByteArray()
    }
}

/**
 * Stateful stream reassembler for OPOv1 RFCOMM byte streams.
 * Supports partial TCP/RFCOMM reads, LEB128 lengths up to 4096 bytes,
 * and multi-slice messages (Slice 01 -> 02* -> 03).
 */
class OpoFrameReassembler {
    private val buffer = ByteArrayOutputStream()
    private val sliceAccumulator = ByteArrayOutputStream()
    private var accumulatingSlices = false

    fun reset() {
        buffer.reset()
        sliceAccumulator.reset()
        accumulatingSlices = false
    }

    fun feed(chunk: ByteArray, length: Int = chunk.size): List<OpoFrame> {
        if (length <= 0) return emptyList()
        buffer.write(chunk, 0, length)
        val data = buffer.toByteArray()
        val frames = mutableListOf<OpoFrame>()
        var offset = 0

        while (offset < data.size) {
            // Find sync byte 0xAA
            if (data[offset] != OpoWireCodec.START_BYTE) {
                offset++
                continue
            }

            // Read LEB128 TotalLen (1..3 bytes)
            var lenPos = offset + 1
            var totalLen = 0
            var shift = 0
            var lenComplete = false
            var lenInvalid = false

            while (lenPos < data.size && shift <= 14) {
                val b = data[lenPos].toInt() and 0xFF
                totalLen = totalLen or ((b and 0x7F) shl shift)
                lenPos++
                if ((b and 0x80) == 0) {
                    lenComplete = true
                    break
                }
                shift += 7
            }

            if (!lenComplete) {
                if (lenPos - (offset + 1) >= 3) {
                    lenInvalid = true
                } else {
                    // Wait for more bytes
                    break
                }
            }

            if (lenInvalid || totalLen < 4 || totalLen > 4096) {
                // Noise sync byte; skip 0xAA and keep scanning
                offset++
                continue
            }

            val frameEnd = lenPos + totalLen
            if (frameEnd > data.size) {
                // Incomplete frame; wait for next RFCOMM read
                break
            }

            val sliceByte = data[lenPos].toInt() and 0xFF
            val sliceKind = sliceByte and 0x07
            val hasTrailingCheck = (sliceByte and 0x08) != 0
            val rawFrame = data.copyOfRange(offset, frameEnd)

            when (sliceKind) {
                OpoWireCodec.SLICE_WHOLE -> {
                    if (totalLen < 7) {
                        offset++
                        continue
                    }
                    accumulatingSlices = false
                    sliceAccumulator.reset()
                    val bodyStart = lenPos + 2 // skip Slice + 0x00
                    val bodyEnd = if (hasTrailingCheck && frameEnd - bodyStart >= 7) frameEnd - 2 else frameEnd
                    parseInnerBody(data, bodyStart, bodyEnd, rawFrame)?.let { frames.add(it) }
                }

                OpoWireCodec.SLICE_FIRST -> {
                    // Header: Slice (1) + 0x00 (1) + Fsn (1) = 3 bytes
                    val chunkStart = lenPos + 3
                    if (chunkStart < frameEnd) {
                        sliceAccumulator.reset()
                        sliceAccumulator.write(data, chunkStart, frameEnd - chunkStart)
                        accumulatingSlices = true
                    }
                }

                OpoWireCodec.SLICE_MIDDLE -> {
                    val chunkStart = lenPos + 3
                    if (accumulatingSlices && chunkStart < frameEnd) {
                        sliceAccumulator.write(data, chunkStart, frameEnd - chunkStart)
                    }
                }

                OpoWireCodec.SLICE_LAST -> {
                    val chunkStart = lenPos + 3
                    if (accumulatingSlices && chunkStart <= frameEnd) {
                        sliceAccumulator.write(data, chunkStart, frameEnd - chunkStart)
                        val joined = sliceAccumulator.toByteArray()
                        accumulatingSlices = false
                        sliceAccumulator.reset()
                        parseInnerBody(joined, 0, joined.size, rawFrame)?.let { frames.add(it) }
                    }
                }

                else -> {
                    // Unknown slice marker; discard this 0xAA and resync
                    offset++
                    continue
                }
            }

            offset = frameEnd
        }

        buffer.reset()
        if (offset < data.size) {
            buffer.write(data, offset, data.size - offset)
        }
        return frames
    }

    /**
     * Parses inner body: <Cmd u16 LE> <Seq u8> <PayLen u16 LE> <Payload...>
     * Note: Nord Buds 3 Pro can declare PayLen 1 byte short on 0x8114; we preserve
     * all actual payload bytes present in the frame rather than truncating.
     */
    private fun parseInnerBody(
        src: ByteArray,
        start: Int,
        end: Int,
        rawFrame: ByteArray
    ): OpoFrame? {
        if (end - start < 5) return null
        val cmd = (src[start].toInt() and 0xFF) or ((src[start + 1].toInt() and 0xFF) shl 8)
        val seq = src[start + 2].toInt() and 0xFF
        val availablePayload = end - (start + 5)
        val payload = if (availablePayload > 0) {
            src.copyOfRange(start + 5, end)
        } else {
            ByteArray(0)
        }
        return OpoFrame(cmd = cmd, seq = seq, payload = payload, raw = rawFrame)
    }
}

fun ByteArray.toHex(): String = joinToString(" ") { "%02X".format(it.toInt() and 0xFF) }

fun u16Le(bytes: ByteArray, offset: Int): Int =
    (bytes[offset].toInt() and 0xFF) or ((bytes[offset + 1].toInt() and 0xFF) shl 8)

fun u32Le(value: Long): ByteArray = byteArrayOf(
    (value and 0xFF).toByte(),
    ((value ushr 8) and 0xFF).toByte(),
    ((value ushr 16) and 0xFF).toByte(),
    ((value ushr 24) and 0xFF).toByte()
)
