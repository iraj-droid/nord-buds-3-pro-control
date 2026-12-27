package com.jariones.nordbuds3pro.protocol

import java.nio.charset.StandardCharsets

/**
 * Pure Kotlin parsers for all OPOv1 responses and pushes emitted by OnePlus Nord Buds 3 Pro (064414).
 */
object NordBudsParsers {

    fun parseBatteryList(payload: ByteArray, hasStatusPrefix: Boolean): Map<Int, Pair<Int?, Boolean>> {
        val offset = if (hasStatusPrefix) 1 else 0
        if (payload.size <= offset) return emptyMap()
        if (hasStatusPrefix && payload[0].toInt() != 0) return emptyMap()
        val count = payload[offset].toInt() and 0xFF
        if (count == 0 || payload.size < offset + 1 + count * 2) return emptyMap()

        val result = mutableMapOf<Int, Pair<Int?, Boolean>>()
        for (i in 0 until count) {
            val part = payload[offset + 1 + i * 2].toInt() and 0xFF
            val raw = payload[offset + 2 + i * 2].toInt() and 0xFF
            val level = raw and 0x7F
            val charging = (raw and 0x80) != 0
            // Level 0 means unknown per OPPO-PROTOCOL.md §13
            result[part] = (if (level in 1..100) level else null) to charging
        }
        return result
    }

    fun parseWearingList(payload: ByteArray): Map<Int, WearState> {
        if (payload.size < 3) return emptyMap()
        // Replies may include leading status byte 0x00 before count; pushes start directly with count.
        val candidates = listOf(0, 1)
        for (start in candidates) {
            if (start >= payload.size) continue
            if (start == 1 && payload[0].toInt() != 0) continue
            val count = payload[start].toInt() and 0xFF
            if (count in 1..3 && payload.size >= start + 1 + count * 2) {
                var valid = true
                val map = mutableMapOf<Int, WearState>()
                for (i in 0 until count) {
                    val part = payload[start + 1 + i * 2].toInt() and 0xFF
                    val state = payload[start + 2 + i * 2].toInt() and 0xFF
                    if (part !in 1..3) {
                        valid = false
                        break
                    }
                    map[part] = WearState.fromRaw(state)
                }
                if (valid) return map
            }
        }
        return emptyMap()
    }

    fun parseProductId(payload: ByteArray): String? {
        if (payload.size < 4 || payload[0].toInt() != 0) return null
        // 3 bytes LE: 14 44 06 -> "064414"
        val b0 = payload[1].toInt() and 0xFF
        val b1 = payload[2].toInt() and 0xFF
        val b2 = payload[3].toInt() and 0xFF
        return "%02X%02X%02X".format(b2, b1, b0)
    }

    fun parseFirmware(payload: ByteArray): String? {
        if (payload.size < 3 || payload[0].toInt() != 0) return null
        val text = String(payload, 2, payload.size - 2, StandardCharsets.UTF_8).trim()
        val parts = text.split(",")
        if (parts.size < 3) return text.ifEmpty { null }
        val versions = mutableListOf<String>()
        var i = 0
        while (i + 2 < parts.size) {
            val versionType = parts[i + 1].trim()
            val version = parts[i + 2].trim()
            if (versionType == "2") {
                versions.add(version)
            }
            i += 3
        }
        return if (versions.isNotEmpty()) versions.joinToString(".") else text
    }

    fun parseOfferedEvents(payload: ByteArray): List<Int> {
        if (payload.size < 2 || payload[0].toInt() != 0) return emptyList()
        val count = payload[1].toInt() and 0xFF
        val end = minOf(payload.size, 2 + count)
        return (2 until end).map { payload[it].toInt() and 0xFF }
    }

    fun parseCommandBitmap(payload: ByteArray): Set<Int> {
        if (payload.size < 2 || payload[0].toInt() != 0) return emptySet()
        val bits = mutableSetOf<Int>()
        for (byteIdx in 1 until payload.size) {
            val value = payload[byteIdx].toInt() and 0xFF
            for (bit in 0..7) {
                if ((value and (1 shl bit)) != 0) {
                    bits.add((byteIdx - 1) * 8 + bit)
                }
            }
        }
        return bits
    }

    sealed class AncMessage {
        data class CurrentMode(val mode: AncMode, val rawMask: Int) : AncMessage()
        data class HoldCycle(val kind: Int, val mask: Int) : AncMessage()
        data class SmartSubLevel(val subMode: AncMode?, val rawMask: Int) : AncMessage()
    }

    /**
     * Parses both 0x810C replies (prefix status 0x00) and 0x0204 push code 0x03 (prefix code 0x03).
     */
    fun parseAncPayload(payload: ByteArray, skipFirstByte: Boolean = true): AncMessage? {
        val offset = if (skipFirstByte) 1 else 0
        if (payload.size < offset + 3) return null
        val what = payload[offset].toInt() and 0xFF
        val arg = payload[offset + 1].toInt() and 0xFF
        val mask = readLeInt(payload, offset + 2, minOf(4, payload.size - (offset + 2)))
        return when {
            what == 0x01 && arg == 0x01 -> AncMessage.CurrentMode(AncMode.fromReportMask(mask), mask)
            what == 0x02 -> AncMessage.HoldCycle(arg, mask)
            what == 0x04 && arg == 0x01 -> AncMessage.SmartSubLevel(AncMode.fromSmartSubMask(mask), mask)
            else -> null
        }
    }

    fun parseFeatureMap(payload: ByteArray, hasStatusPrefix: Boolean): Map<Int, Boolean> {
        val offset = if (hasStatusPrefix) 1 else 0
        if (payload.size <= offset) return emptyMap()
        if (hasStatusPrefix && payload[0].toInt() != 0) return emptyMap()
        val count = payload[offset].toInt() and 0xFF
        val map = mutableMapOf<Int, Boolean>()
        var idx = offset + 1
        var read = 0
        while (read < count && idx + 1 < payload.size) {
            val id = payload[idx].toInt() and 0xFF
            val value = payload[idx + 1].toInt() and 0xFF
            if (id != 0x00) {
                map[id] = value != 0
            }
            idx += 2
            read++
        }
        return map
    }

    fun parseGestures(payload: ByteArray): List<GestureEntry> {
        if (payload.size < 2 || payload[0].toInt() != 0) return emptyList()
        val count = payload[1].toInt() and 0xFF
        val list = mutableListOf<GestureEntry>()
        var idx = 2
        repeat(count) {
            if (idx + 3 < payload.size) {
                list.add(
                    GestureEntry(
                        device = payload[idx].toInt() and 0xFF,
                        button = payload[idx + 1].toInt() and 0xFF,
                        action = payload[idx + 2].toInt() and 0xFF,
                        function = payload[idx + 3].toInt() and 0xFF
                    )
                )
            }
            idx += 4
        }
        return list
    }

    fun parseCurrentEq(payload: ByteArray, hasStatusPrefix: Boolean): Int? {
        val offset = if (hasStatusPrefix) 1 else 0
        if (payload.size <= offset) return null
        if (hasStatusPrefix && payload[0].toInt() != 0) return null
        return payload[offset].toInt() and 0xFF
    }

    /**
     * Parses 0x8122 (hasStatusPrefix = true) and 0x0506 push (hasStatusPrefix = false).
     * Entry: <selected 1> <min 1> <max 1> <id 1> <nameLen 1> <name> <bands 1> [<freq u16 LE> <gain s8>]...
     */
    fun parseCustomEqList(payload: ByteArray, hasStatusPrefix: Boolean): List<CustomEqPreset> {
        val offset = if (hasStatusPrefix) 1 else 0
        if (payload.size <= offset) return emptyList()
        if (hasStatusPrefix && payload[0].toInt() != 0) return emptyList()
        val count = payload[offset].toInt() and 0xFF
        val result = mutableListOf<CustomEqPreset>()
        var idx = offset + 1
        repeat(count) {
            if (idx + 5 > payload.size) return result
            val selected = (payload[idx].toInt() and 0xFF) != 0
            // idx + 1 = min (0xFA), idx + 2 = max (0x06)
            val id = payload[idx + 3].toInt() and 0xFF
            val nameLen = payload[idx + 4].toInt() and 0xFF
            idx += 5
            if (idx + nameLen + 1 > payload.size) return result
            val name = String(payload, idx, nameLen, StandardCharsets.UTF_8)
            idx += nameLen
            val bandCount = payload[idx].toInt() and 0xFF
            idx++
            val freqs = mutableListOf<Int>()
            val gains = mutableListOf<Int>()
            repeat(bandCount) {
                if (idx + 3 <= payload.size) {
                    freqs.add(u16Le(payload, idx))
                    gains.add(payload[idx + 2].toInt()) // signed s8
                }
                idx += 3
            }
            result.add(
                CustomEqPreset(
                    id = id,
                    name = name.ifBlank { "Personalizado $id" },
                    freqs = if (freqs.isNotEmpty()) freqs else NordBudsProtocol.CUSTOM_EQ_FREQS,
                    gains = if (gains.isNotEmpty()) gains else List(6) { 0 },
                    selected = selected
                )
            )
        }
        return result
    }

    /**
     * Parses 0x8124 (00 FB 05 <s8>) and 0x0508 push (FB 05 <s8>).
     */
    fun parseBassWaveLevel(payload: ByteArray, hasStatusPrefix: Boolean): Int? {
        val offset = if (hasStatusPrefix) 1 else 0
        if (payload.size < offset + 3) return null
        if (hasStatusPrefix && payload[0].toInt() != 0) return null
        return payload[offset + 2].toInt().coerceIn(-5, 5)
    }

    /**
     * Parses 0x8112 (hasStatusPrefix = true) and 0x0204 push 0x06 (hasStatusPrefix = true to skip 0x06).
     * Entry: <MAC 6B reversed> <len 1> <state 1> <flags 1> <nameLen 1> <name UTF-8>
     */
    fun parseDualDevices(payload: ByteArray, skipFirstByte: Boolean): List<DualConnectedDevice> {
        val offset = if (skipFirstByte) 1 else 0
        if (payload.size <= offset) return emptyList()
        val count = payload[offset].toInt() and 0xFF
        val result = mutableListOf<DualConnectedDevice>()
        var idx = offset + 1
        repeat(count) {
            if (idx + 10 > payload.size) return result
            val macBytes = payload.copyOfRange(idx, idx + 6).reversedArray()
            val mac = macBytes.joinToString(":") { "%02X".format(it.toInt() and 0xFF) }
            val entryLen = payload[idx + 6].toInt() and 0xFF
            val state = payload[idx + 7].toInt() and 0xFF
            val flags = payload[idx + 8].toInt() and 0xFF
            val nameLen = payload[idx + 9].toInt() and 0xFF
            val nameStart = idx + 10
            val nameEnd = minOf(payload.size, nameStart + nameLen)
            val name = if (nameEnd > nameStart) {
                String(payload, nameStart, nameEnd - nameStart, StandardCharsets.UTF_8)
            } else {
                mac
            }
            result.add(
                DualConnectedDevice(
                    mac = mac,
                    name = name.ifBlank { mac },
                    connected = state == 0x02,
                    isThisPhone = (flags and 0x01) != 0,
                    isMainAudio = (flags and 0x02) != 0,
                    isPlaying = (flags and 0x04) != 0
                )
            )
            val advance = maxOf(7 + entryLen, 10 + nameLen)
            idx += advance
        }
        return result
    }

    fun parseCodec(payload: ByteArray): AudioCodec {
        if (payload.isEmpty()) return AudioCodec.UNKNOWN
        // Nord Buds 3 Pro can send 0x8114 with status+codec (00 02) or just codec if PayLen quirk happened
        val code = when {
            payload.size >= 2 && payload[0].toInt() == 0 -> payload[1].toInt() and 0xFF
            payload.size == 1 -> payload[0].toInt() and 0xFF
            else -> 0
        }
        return AudioCodec.fromCode(code)
    }

    fun parseFitTestPush(payload: ByteArray): Pair<FitTestResult?, FitTestResult?> {
        // payload[0] = 0x04, followed by <dev> <result> pairs
        var left: FitTestResult? = null
        var right: FitTestResult? = null
        var idx = 1
        while (idx + 1 < payload.size) {
            val dev = payload[idx].toInt() and 0xFF
            val res = FitTestResult.fromCode(payload[idx + 1].toInt() and 0xFF)
            if (dev == 1) left = res
            if (dev == 2) right = res
            idx += 2
        }
        return left to right
    }

    private fun readLeInt(bytes: ByteArray, offset: Int, count: Int): Int {
        var acc = 0
        for (i in 0 until count) {
            if (offset + i >= bytes.size) break
            acc = acc or ((bytes[offset + i].toInt() and 0xFF) shl (8 * i))
        }
        return acc
    }
}
