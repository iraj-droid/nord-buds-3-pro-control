package com.jariones.nordbuds3pro.protocol

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpoProtocolTest {

    @Test
    fun encodeHandshakeMatchesCapturedWireFormat() {
        // Verified capture: AA 07 00 00 00 01 01 00 00
        val frame = NordBudsProtocol.buildHandshake(seq = 1)
        assertEquals("AA 07 00 00 00 01 01 00 00", frame.toHex())
    }

    @Test
    fun encodeAncOffMatchesCapturedWireFormat() {
        // Verified capture: AA 0A 00 00 04 04 06 03 00 01 01 01
        val frame = NordBudsProtocol.buildAncSet(seq = 6, mode = AncMode.OFF)
        assertEquals("AA 0A 00 00 04 04 06 03 00 01 01 01", frame.toHex())
    }

    @Test
    fun encodeAncSmartUsesBit7() {
        val frame = NordBudsProtocol.buildAncSet(seq = 2, mode = AncMode.ANC_SMART)
        assertEquals("AA 0A 00 00 04 04 02 03 00 01 01 80", frame.toHex())
    }

    @Test
    fun reassemblerHandlesFragmentedStreamAndNoise() {
        val raw = hexBytes("00 FF AA 0C 00 00 04 02 FF 05 00 03 01 01 08 00")
        val reassembler = OpoFrameReassembler()

        // Feed byte-by-byte to verify RFCOMM stream fragmentation handling
        val decoded = mutableListOf<OpoFrame>()
        for (b in raw) {
            decoded.addAll(reassembler.feed(byteArrayOf(b)))
        }
        assertEquals(1, decoded.size)
        assertEquals(0x0204, decoded[0].cmd)
        assertEquals(0xFF, decoded[0].seq)
        assertEquals("03 01 01 08 00", decoded[0].payload.toHex())

        val anc = NordBudsParsers.parseAncPayload(decoded[0].payload, skipFirstByte = true)
        assertEquals(NordBudsParsers.AncMessage.CurrentMode(AncMode.OFF, 0x0008), anc)
    }

    @Test
    fun reassemblerHandlesLeb128LargeFrame() {
        val bigPayload = ByteArray(150) { (it and 0xFF).toByte() }
        val encoded = OpoWireCodec.encode(cmd = 0x8122, seq = 0x10, payload = bigPayload)
        // TotalLen = 7 + 150 = 157 -> LEB128 = 0x9D 0x01
        assertEquals(0xAA.toByte(), encoded[0])
        assertEquals(0x9D.toByte(), encoded[1])
        assertEquals(0x01.toByte(), encoded[2])

        val frames = OpoFrameReassembler().feed(encoded)
        assertEquals(1, frames.size)
        assertEquals(0x8122, frames[0].cmd)
        assertEquals(0x10, frames[0].seq)
        assertArrayEquals(bigPayload, frames[0].payload)
    }

    @Test
    fun parseNordBuds3ProProductIdAndFirmware() {
        val productId = NordBudsParsers.parseProductId(hexBytes("00 14 44 06"))
        assertEquals("064414", productId)

        val fwBytes = byteArrayOf(0x00, 0x04) + "1,2,155,2,2,155,3,1,01,3,2,101".toByteArray()
        assertEquals("155.155.101", NordBudsParsers.parseFirmware(fwBytes))
    }

    @Test
    fun parseBatteryAndWearingStates() {
        // Left 90% charging (0x5A | 0x80 = 0xDA), Right 85% (0x55), Case 0 (unknown)
        val battery = NordBudsParsers.parseBatteryList(
            hexBytes("00 03 01 DA 02 55 03 00"),
            hasStatusPrefix = true
        )
        assertEquals(90 to true, battery[1])
        assertEquals(85 to false, battery[2])
        assertNull(battery[3]?.first)

        val wear = NordBudsParsers.parseWearingList(hexBytes("00 03 01 07 02 01 03 04"))
        assertEquals(WearState.IN_EAR, wear[1])
        assertEquals(WearState.OUT_OF_EAR, wear[2])
        assertEquals(WearState.IN_CASE_OPEN, wear[3])
    }

    @Test
    fun parseTimeReplyForNordBuds3ProKeepalive() {
        val reply = NordBudsProtocol.buildTimeReply(seq = 0x07, unixSeconds = 0x676E1234L)
        val frame = OpoFrameReassembler().feed(reply).single()
        assertEquals(0x8500, frame.cmd)
        assertEquals(0x07, frame.seq)
        assertEquals("00 34 12 6E 67", frame.payload.toHex())
    }

    @Test
    fun parseCustomEqAndBassWave() {
        val customPreset = CustomEqPreset(
            id = 6,
            name = "Rock",
            gains = listOf(4, 2, -1, 0, 3, 2),
            selected = true
        )
        val writeFrame = NordBudsProtocol.buildEqCustomWrite(seq = 5, action = 0x02, preset = customPreset)
        val decoded = OpoFrameReassembler().feed(writeFrame).single()
        assertEquals(0x0418, decoded.cmd)
        // Verify tag FA 06 (-6..+6)
        assertEquals(0xFA.toByte(), decoded.payload[1])
        assertEquals(0x06.toByte(), decoded.payload[2])

        // Verify BassWave negative level (-3 -> 0xFD)
        val bwFrame = NordBudsProtocol.buildBassWaveWrite(seq = 9, level = -3)
        val bwDecoded = OpoFrameReassembler().feed(bwFrame).single()
        assertEquals("FB 05 FD", bwDecoded.payload.toHex())
        assertEquals(-3, NordBudsParsers.parseBassWaveLevel(hexBytes("00 FB 05 FD"), hasStatusPrefix = true))
    }

    @Test
    fun parseNordBuds3ProBuiltInEqSlots() {
        assertEquals(3, BuiltInEqPreset.BALANCED.slot)
        assertEquals(4, BuiltInEqPreset.SERENADE.slot)
        assertEquals(5, BuiltInEqPreset.BASS.slot)
    }

    @Test
    fun parseDualDevicesAndCodecQuirk() {
        // Nord Buds 3 Pro 0x8114 short PayLen quirk (single byte AAC = 0x02)
        assertEquals(AudioCodec.AAC, NordBudsParsers.parseCodec(hexBytes("02")))
        assertEquals(AudioCodec.AAC, NordBudsParsers.parseCodec(hexBytes("00 02")))

        // Offered events 0x8200 on Nord Buds 3 Pro: 00 02 02 01
        val events = NordBudsParsers.parseOfferedEvents(hexBytes("00 02 02 01"))
        assertEquals(listOf(0x02, 0x01), events)

        // Fit test push: 04 01 01 02 06 (left good, right poor)
        val (left, right) = NordBudsParsers.parseFitTestPush(hexBytes("04 01 01 02 06"))
        assertEquals(FitTestResult.GOOD, left)
        assertEquals(FitTestResult.POOR, right)
        assertNotNull(left)
        assertTrue(NordBudsParsers.parseCommandBitmap(hexBytes("00 FF 01")).contains(8))
    }

    @Test
    fun truncateUtf8BytesNeverSplitsAccentedPortugueseCharacters() {
        val longName = "Graves & Acentuação Máxima"
        val truncated = NordBudsProtocol.truncateUtf8Bytes(longName, maxBytes = 20)
        assertTrue(truncated.size <= 20)
        val decoded = String(truncated, Charsets.UTF_8)
        assertTrue(longName.startsWith(decoded))
        assertTrue(!decoded.contains('\uFFFD'))
    }

    @Test
    fun reassemblerJoinsMultiSliceFrames() {
        // Inner body: Cmd=0x8105, Seq=0x03, PayLen=0x0006, Payload="155.01"
        val inner = byteArrayOf(
            0x05, 0x81.toByte(), 0x03, 0x06, 0x00,
            '1'.code.toByte(), '5'.code.toByte(), '5'.code.toByte(),
            '.'.code.toByte(), '0'.code.toByte(), '1'.code.toByte()
        )
        // Split across 3 slices: Slice 01 (Fsn 0), Slice 02 (Fsn 1), Slice 03 (Fsn 2)
        val s1 = byteArrayOf(0xAA.toByte(), (3 + 4).toByte(), 0x01, 0x00, 0x00) + inner.copyOfRange(0, 4)
        val s2 = byteArrayOf(0xAA.toByte(), (3 + 4).toByte(), 0x02, 0x00, 0x01) + inner.copyOfRange(4, 8)
        val s3 = byteArrayOf(0xAA.toByte(), (3 + 3).toByte(), 0x03, 0x00, 0x02) + inner.copyOfRange(8, 11)

        val reassembler = OpoFrameReassembler()
        assertTrue(reassembler.feed(s1).isEmpty())
        assertTrue(reassembler.feed(s2).isEmpty())
        val done = reassembler.feed(s3)
        assertEquals(1, done.size)
        assertEquals(0x8105, done[0].cmd)
        assertEquals(0x03, done[0].seq)
        assertEquals("155.01", String(done[0].payload, Charsets.UTF_8))
    }

    @Test
    fun encodeForgetDeviceCommandsMatchesMacOrdering() {
        val dev = DualConnectedDevice(
            mac = "AA:BB:CC:DD:EE:FF",
            name = "Notebook",
            connected = false,
            isThisPhone = false,
            isMainAudio = false,
            isPlaying = false
        )
        val written = dev.macBytesWrittenOrder()!!
        val listOrder = dev.macBytesListOrder()!!
        assertEquals("AA BB CC DD EE FF", written.toHex())
        assertEquals("FF EE DD CC BB AA", listOrder.toHex())

        val frame0429 = OpoFrameReassembler().feed(
            NordBudsProtocol.buildForgetDevice0429(seq = 4, macBytesWritten = written)
        ).single()
        assertEquals(0x0429, frame0429.cmd)
        assertEquals("03 AA BB CC DD EE FF", frame0429.payload.toHex())

        val frame040B = OpoFrameReassembler().feed(
            NordBudsProtocol.buildForgetDevice040B(seq = 5, macBytesListOrder = listOrder)
        ).single()
        assertEquals(0x040B, frame040B.cmd)
        assertEquals("01 FF EE DD CC BB AA 02", frame040B.payload.toHex())
    }

    private fun hexBytes(hex: String): ByteArray =
        hex.trim().split(Regex("\\s+")).map { it.toInt(16).toByte() }.toByteArray()
}
