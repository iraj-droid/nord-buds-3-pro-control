package com.jariones.nordbuds3pro.protocol

import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.UUID

/**
 * Verified OPOv1 protocol specification for OnePlus Nord Buds 3 Pro (Product ID: 064414).
 */
object NordBudsProtocol {

    val UUID_PRIMARY: UUID = UUID.fromString("0000079A-D102-11E1-9B23-00025B00A5A5")
    val UUID_SECONDARY: UUID = UUID.fromString("00001107-D102-11E1-9B23-00025B00A5A5")
    val UUID_SPP: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    const val MODEL_NAME = "OnePlus Nord Buds 3 Pro"
    const val PRODUCT_ID_HEX = "064414"

    // Command IDs — Queries (0x01xx)
    const val CMD_HANDSHAKE = 0x0100
    const val CMD_PRODUCT_ID = 0x0103
    const val CMD_FIRMWARE = 0x0105
    const val CMD_BATTERY = 0x0106
    const val CMD_GESTURES_READ = 0x0108
    const val CMD_WEARING = 0x0109
    const val CMD_ANC_READ = 0x010C
    const val CMD_FEATURES_READ = 0x010D
    const val CMD_EQ_CURRENT = 0x010F
    const val CMD_DUAL_DEVICES = 0x0112
    const val CMD_CODEC_CURRENT = 0x0114
    const val CMD_PERSONAL_ANC_CHECK = 0x011A
    const val CMD_EQ_CUSTOM_LIST = 0x0122
    const val CMD_BASSWAVE_READ = 0x0124

    // Subscriptions & Pushes (0x02xx)
    const val CMD_EVENTS_QUERY = 0x0200
    const val CMD_EVENT_SUB_ONE = 0x0201
    const val CMD_PUSH_EVENT = 0x0204
    const val CMD_EVENTS_SUB = 0x0205

    // Writes (0x04xx)
    const val CMD_FIND_EARBUDS = 0x0400
    const val CMD_GESTURES_WRITE = 0x0401
    const val CMD_FEATURE_WRITE = 0x0403
    const val CMD_ANC_WRITE = 0x0404
    const val CMD_FIT_TEST = 0x0405
    const val CMD_EQ_SELECT_BUILTIN = 0x0406
    const val CMD_DEVICE_ACTION_040B = 0x040B
    const val CMD_PERSONAL_ANC_ACTION = 0x0412
    const val CMD_PHONE_STATE = 0x0413
    const val CMD_EQ_CUSTOM_WRITE = 0x0418
    const val CMD_BASSWAVE_WRITE = 0x041B
    const val CMD_DEVICE_MANAGER_0429 = 0x0429

    // Requests & Pushes from Earbuds (0x05xx)
    const val CMD_BUDS_TIME_REQ = 0x0500
    const val CMD_BUDS_FEATURE_PUSH = 0x0503
    const val CMD_BUDS_EQ_PUSH = 0x0504
    const val CMD_BUDS_CUSTOM_EQ_PUSH = 0x0506
    const val CMD_BUDS_BASSWAVE_PUSH = 0x0508
    const val CMD_BUDS_APP_CHECK = 0x050C
    const val CMD_BUDS_CAPABILITIES_REQ = 0x051C
    const val CMD_BUDS_SPATIAL_REQ = 0x051D

    // Push Event Codes (payload[0] of 0x0204)
    const val EVENT_BATTERY = 0x01
    const val EVENT_WEARING = 0x02
    const val EVENT_ANC = 0x03
    const val EVENT_FIT_TEST = 0x04
    const val EVENT_GAME_MODE = 0x05
    const val EVENT_DUAL_DEVICES = 0x06
    const val EVENT_HEARING_TEST = 0x08
    const val EVENT_PERSONAL_ANC = 0x0B
    const val EVENT_GESTURE_FIRED = 0xF1
    const val EVENT_CONNECTED_INFO = 0xF2
    const val EVENT_DIAGNOSTIC_JSON = 0xF4

    // Feature Switch IDs (Nord Buds 3 Pro verified statusQuery: 05 04 0B 0C 11 18 06 1B 1D)
    const val FEAT_WEAR_DETECTION = 0x04
    const val FEAT_RESERVED_05 = 0x05
    const val FEAT_GAME_MODE = 0x06
    const val FEAT_GOLDEN_SOUND = 0x0B
    const val FEAT_PERSONAL_ANC = 0x0C
    const val FEAT_DUAL_CONNECTION = 0x11
    const val FEAT_HIRES_AUDIO = 0x18
    const val FEAT_SPATIAL_3D = 0x1B
    const val FEAT_BASSWAVE = 0x1D

    val STATUS_QUERY_IDS = byteArrayOf(
        FEAT_RESERVED_05.toByte(),
        FEAT_WEAR_DETECTION.toByte(),
        FEAT_GOLDEN_SOUND.toByte(),
        FEAT_PERSONAL_ANC.toByte(),
        FEAT_DUAL_CONNECTION.toByte(),
        FEAT_HIRES_AUDIO.toByte(),
        FEAT_GAME_MODE.toByte(),
        FEAT_SPATIAL_3D.toByte(),
        FEAT_BASSWAVE.toByte()
    )

    // Special Sequences
    const val SEQ_STATUS = 0x00
    const val SEQ_BATTERY = 0xF0
    const val SEQ_WEARING = 0xF2

    // Default 6-band Custom EQ frequencies (Hz) for Nord Buds 3 Pro
    val CUSTOM_EQ_FREQS = listOf(62, 250, 1000, 4000, 8000, 16000)
    const val CUSTOM_EQ_LIMIT = 3

    // --- Frame Builders ---

    fun buildHandshake(seq: Int): ByteArray = OpoWireCodec.encode(CMD_HANDSHAKE, seq)

    fun buildProductIdQuery(seq: Int): ByteArray = OpoWireCodec.encode(CMD_PRODUCT_ID, seq)

    fun buildFirmwareQuery(seq: Int): ByteArray = OpoWireCodec.encode(CMD_FIRMWARE, seq)

    fun buildEventsQuery(seq: Int): ByteArray = OpoWireCodec.encode(CMD_EVENTS_QUERY, seq)

    fun buildSubscribeEvents(seq: Int, eventCodes: List<Int>): ByteArray {
        val payload = ByteArray(1 + eventCodes.size)
        payload[0] = eventCodes.size.toByte()
        eventCodes.forEachIndexed { idx, code -> payload[1 + idx] = code.toByte() }
        return OpoWireCodec.encode(CMD_EVENTS_SUB, seq, payload)
    }

    fun buildSubscribeSingleEvent(seq: Int, eventCode: Int): ByteArray =
        OpoWireCodec.encode(CMD_EVENT_SUB_ONE, seq, byteArrayOf(eventCode.toByte()))

    /**
     * CRITICAL for OnePlus Nord Buds 3 Pro (064414):
     * Must reply to 0x0500 time request immediately, otherwise buds reset the RFCOMM link after 3-5s.
     */
    fun buildTimeReply(seq: Int, unixSeconds: Long = System.currentTimeMillis() / 1000L): ByteArray {
        val ts = u32Le(unixSeconds)
        val payload = byteArrayOf(0x00, ts[0], ts[1], ts[2], ts[3])
        return OpoWireCodec.encode(CMD_BUDS_TIME_REQ or 0x8000, seq, payload)
    }

    fun buildAppCheckReply(seq: Int): ByteArray =
        OpoWireCodec.encode(CMD_BUDS_APP_CHECK or 0x8000, seq, byteArrayOf(0x00, 0x01, 0x00))

    fun buildCapabilitiesReply(seq: Int): ByteArray =
        OpoWireCodec.encode(CMD_BUDS_CAPABILITIES_REQ or 0x8000, seq, byteArrayOf(0x00, 0x00, 0x00))

    fun buildSpatialModeReply(seq: Int): ByteArray =
        OpoWireCodec.encode(CMD_BUDS_SPATIAL_REQ or 0x8000, seq, byteArrayOf(0x01))

    fun buildPushAckF2(seq: Int): ByteArray =
        OpoWireCodec.encode(CMD_PUSH_EVENT or 0x8000, seq, byteArrayOf(0x00, EVENT_CONNECTED_INFO.toByte()))

    fun buildPushAckF4(seq: Int, jsonBody: String = ""): ByteArray {
        val payload = if (jsonBody.isEmpty()) {
            byteArrayOf(0x00, EVENT_DIAGNOSTIC_JSON.toByte())
        } else {
            byteArrayOf(0x00, EVENT_DIAGNOSTIC_JSON.toByte()) + jsonBody.toByteArray(StandardCharsets.UTF_8)
        }
        return OpoWireCodec.encode(CMD_PUSH_EVENT or 0x8000, seq, payload)
    }

    fun buildBatteryQuery(): ByteArray = OpoWireCodec.encode(CMD_BATTERY, SEQ_BATTERY)

    fun buildWearingQuery(): ByteArray = OpoWireCodec.encode(CMD_WEARING, SEQ_WEARING)

    fun buildFeaturesQuery(ids: ByteArray = STATUS_QUERY_IDS, seq: Int = SEQ_STATUS): ByteArray {
        val payload = ByteArray(1 + ids.size)
        payload[0] = ids.size.toByte()
        ids.copyInto(payload, destinationOffset = 1)
        return OpoWireCodec.encode(CMD_FEATURES_READ, seq, payload)
    }

    fun buildFeatureWrite(seq: Int, featureId: Int, enabled: Boolean): ByteArray =
        OpoWireCodec.encode(
            CMD_FEATURE_WRITE,
            seq,
            byteArrayOf(featureId.toByte(), if (enabled) 0x01 else 0x00)
        )

    /**
     * Follow-up phone state frame after toggling dual connection (0x11):
     * 08 00 00 after enabling dual connection, 08 00 01 after disabling.
     */
    fun buildDualAutoSwitchState(seq: Int, dualEnabled: Boolean): ByteArray =
        OpoWireCodec.encode(
            CMD_PHONE_STATE,
            seq,
            byteArrayOf(0x08, 0x00, if (dualEnabled) 0x00 else 0x01)
        )

    // --- ANC ---

    fun buildAncCurrentQuery(seq: Int): ByteArray =
        OpoWireCodec.encode(CMD_ANC_READ, seq, byteArrayOf(0x01, 0x01))

    fun buildAncHoldCycleQuery(seq: Int): ByteArray =
        OpoWireCodec.encode(CMD_ANC_READ, seq, byteArrayOf(0x02, 0x01))

    fun buildAncSmartLevelQuery(seq: Int): ByteArray =
        OpoWireCodec.encode(CMD_ANC_READ, seq, byteArrayOf(0x04, 0x01))

    fun buildAncSet(seq: Int, mode: AncMode): ByteArray {
        val maskBytes = minimalMaskLe(mode.setBitMask)
        val payload = ByteArray(2 + maskBytes.size)
        payload[0] = 0x01
        payload[1] = 0x01
        maskBytes.copyInto(payload, 2)
        return OpoWireCodec.encode(CMD_ANC_WRITE, seq, payload)
    }

    fun buildAncHoldCycleWrite(seq: Int, cycleMask: Int): ByteArray {
        val safeMask = cycleMask and 0x07
        val maskBytes = minimalMaskLe(if (safeMask == 0) 0x07 else safeMask)
        val payload = ByteArray(2 + maskBytes.size)
        payload[0] = 0x02
        payload[1] = 0x01
        maskBytes.copyInto(payload, 2)
        return OpoWireCodec.encode(CMD_ANC_WRITE, seq, payload)
    }

    // --- EQ & BassWave ---

    fun buildEqCurrentQuery(seq: Int): ByteArray = OpoWireCodec.encode(CMD_EQ_CURRENT, seq)

    fun buildEqSelectBuiltIn(seq: Int, preset: BuiltInEqPreset): ByteArray =
        OpoWireCodec.encode(CMD_EQ_SELECT_BUILTIN, seq, byteArrayOf(preset.slot.toByte()))

    fun buildEqCustomListQuery(seq: Int): ByteArray = OpoWireCodec.encode(CMD_EQ_CUSTOM_LIST, seq)

    /**
     * 0x0418 <action> <min FA> <max 06> <id> <nameLen> <name UTF-8> <bandCount> [<freq u16 LE> <gain s8>]...
     * action: 0x01 = create (id=0), 0x02 = save & select, 0x03 = delete
     */
    fun buildEqCustomWrite(seq: Int, action: Int, preset: CustomEqPreset): ByteArray {
        val nameBytes = truncateUtf8Bytes(preset.name, maxBytes = 20)
        val out = ByteArrayOutputStream()
        out.write(action and 0xFF)
        out.write(0xFA) // min gain -6 dB
        out.write(0x06) // max gain +6 dB
        out.write(if (action == 0x01) 0x00 else (preset.id and 0xFF))
        out.write(nameBytes.size and 0xFF)
        out.write(nameBytes)
        out.write(preset.freqs.size and 0xFF)
        preset.freqs.forEachIndexed { idx, freq ->
            val gain = preset.gains.getOrElse(idx) { 0 }.coerceIn(-6, 6)
            out.write(freq and 0xFF)
            out.write((freq ushr 8) and 0xFF)
            out.write(gain and 0xFF)
        }
        return OpoWireCodec.encode(CMD_EQ_CUSTOM_WRITE, seq, out.toByteArray())
    }

    fun buildBassWaveQuery(seq: Int): ByteArray = OpoWireCodec.encode(CMD_BASSWAVE_READ, seq)

    fun buildBassWaveWrite(seq: Int, level: Int): ByteArray {
        val clamped = level.coerceIn(-5, 5)
        return OpoWireCodec.encode(
            CMD_BASSWAVE_WRITE,
            seq,
            byteArrayOf(0xFB.toByte(), 0x05, clamped.toByte())
        )
    }

    // --- Gestures ---

    fun buildGesturesQuery(seq: Int): ByteArray = OpoWireCodec.encode(CMD_GESTURES_READ, seq)

    fun buildGesturesWrite(seq: Int, entries: List<GestureEntry>): ByteArray {
        val payload = ByteArray(1 + entries.size * 4)
        payload[0] = entries.size.toByte()
        entries.forEachIndexed { idx, e ->
            val base = 1 + idx * 4
            payload[base] = e.device.toByte()
            payload[base + 1] = e.button.toByte()
            payload[base + 2] = e.action.toByte()
            payload[base + 3] = e.function.toByte()
        }
        return OpoWireCodec.encode(CMD_GESTURES_WRITE, seq, payload)
    }

    // --- Dual Connection, Codec, Find, Fit Test, Personalised ANC ---

    fun buildDualDevicesQuery(seq: Int): ByteArray = OpoWireCodec.encode(CMD_DUAL_DEVICES, seq)

    /**
     * Device manager unpair (0x0429): payload 03 <MAC 6B written order>.
     */
    fun buildForgetDevice0429(seq: Int, macBytesWritten: ByteArray): ByteArray {
        require(macBytesWritten.size == 6) { "MAC must be 6 bytes" }
        val payload = ByteArray(7)
        payload[0] = 0x03
        macBytesWritten.copyInto(payload, destinationOffset = 1)
        return OpoWireCodec.encode(CMD_DEVICE_MANAGER_0429, seq, payload)
    }

    /**
     * Device action forget (0x040B): payload 01 <MAC 6B list order> 02.
     */
    fun buildForgetDevice040B(seq: Int, macBytesListOrder: ByteArray): ByteArray {
        require(macBytesListOrder.size == 6) { "MAC must be 6 bytes" }
        val payload = ByteArray(8)
        payload[0] = 0x01
        macBytesListOrder.copyInto(payload, destinationOffset = 1)
        payload[7] = 0x02
        return OpoWireCodec.encode(CMD_DEVICE_ACTION_040B, seq, payload)
    }

    fun buildCodecQuery(seq: Int): ByteArray = OpoWireCodec.encode(CMD_CODEC_CURRENT, seq)

    fun buildFindEarbuds(seq: Int, ringing: Boolean): ByteArray =
        OpoWireCodec.encode(CMD_FIND_EARBUDS, seq, byteArrayOf(if (ringing) 0x01 else 0x00))

    fun buildFitTest(seq: Int, start: Boolean): ByteArray =
        OpoWireCodec.encode(CMD_FIT_TEST, seq, byteArrayOf(if (start) 0x01 else 0x00))

    fun buildPersonalAncCheck(seq: Int): ByteArray =
        OpoWireCodec.encode(CMD_PERSONAL_ANC_CHECK, seq)

    /**
     * action: 0x01 = start test, 0x02 = apply stored result, 0x03 = cancel test
     */
    fun buildPersonalAncAction(seq: Int, action: Int): ByteArray =
        OpoWireCodec.encode(CMD_PERSONAL_ANC_ACTION, seq, byteArrayOf(action.toByte()))

    fun describeCommand(cmd: Int): String {
        val base = cmd and 0x7FFF
        val prefix = if ((cmd and 0x8000) != 0) "RESP " else ""
        val name = when (base) {
            CMD_HANDSHAKE -> "Handshake / Bitmap"
            CMD_PRODUCT_ID -> "Product ID"
            CMD_FIRMWARE -> "Firmware"
            CMD_BATTERY -> "Battery"
            CMD_GESTURES_READ -> "Gestures Read"
            CMD_WEARING -> "Wear State"
            CMD_ANC_READ -> "ANC Read"
            CMD_FEATURES_READ -> "Features Read"
            CMD_EQ_CURRENT -> "Current EQ"
            CMD_DUAL_DEVICES -> "Dual Devices"
            CMD_CODEC_CURRENT -> "Active Codec"
            CMD_PERSONAL_ANC_CHECK -> "Personal ANC Check"
            CMD_EQ_CUSTOM_LIST -> "Custom EQ List"
            CMD_BASSWAVE_READ -> "BassWave Read"
            CMD_EVENTS_QUERY -> "Offered Events"
            CMD_EVENT_SUB_ONE -> "Subscribe Event"
            CMD_PUSH_EVENT -> "Push Event"
            CMD_EVENTS_SUB -> "Subscribe Events"
            CMD_FIND_EARBUDS -> "Find Earbuds"
            CMD_GESTURES_WRITE -> "Gestures Write"
            CMD_FEATURE_WRITE -> "Feature Write"
            CMD_ANC_WRITE -> "ANC Write"
            CMD_FIT_TEST -> "Fit Test"
            CMD_EQ_SELECT_BUILTIN -> "EQ Select"
            CMD_DEVICE_ACTION_040B -> "Device Action (Forget)"
            CMD_PERSONAL_ANC_ACTION -> "Personal ANC Action"
            CMD_PHONE_STATE -> "Phone State"
            CMD_EQ_CUSTOM_WRITE -> "Custom EQ Write"
            CMD_BASSWAVE_WRITE -> "BassWave Write"
            CMD_DEVICE_MANAGER_0429 -> "Device Manager (Unpair)"
            CMD_BUDS_TIME_REQ -> "Time Sync"
            CMD_BUDS_FEATURE_PUSH -> "Feature Push"
            CMD_BUDS_EQ_PUSH -> "EQ Push"
            CMD_BUDS_CUSTOM_EQ_PUSH -> "Custom EQ Push"
            CMD_BUDS_BASSWAVE_PUSH -> "BassWave Push"
            CMD_BUDS_APP_CHECK -> "App Check"
            CMD_BUDS_CAPABILITIES_REQ -> "Host Capabilities"
            CMD_BUDS_SPATIAL_REQ -> "Spatial Req"
            else -> "Cmd 0x%04X".format(base)
        }
        return "$prefix$name"
    }

    fun truncateUtf8Bytes(text: String, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream(minOf(maxBytes, text.length * 2))
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val charBytes = String(Character.toChars(cp)).toByteArray(StandardCharsets.UTF_8)
            if (out.size() + charBytes.size > maxBytes) break
            out.write(charBytes)
            i += Character.charCount(cp)
        }
        return out.toByteArray()
    }

    private fun minimalMaskLe(mask: Int): ByteArray {
        if (mask <= 0xFF) return byteArrayOf(mask.toByte())
        if (mask <= 0xFFFF) return byteArrayOf((mask and 0xFF).toByte(), ((mask ushr 8) and 0xFF).toByte())
        return byteArrayOf(
            (mask and 0xFF).toByte(),
            ((mask ushr 8) and 0xFF).toByte(),
            ((mask ushr 16) and 0xFF).toByte()
        )
    }
}
