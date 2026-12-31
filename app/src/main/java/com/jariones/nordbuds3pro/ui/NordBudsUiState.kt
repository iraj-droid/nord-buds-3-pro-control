package com.jariones.nordbuds3pro.ui

import com.jariones.nordbuds3pro.protocol.AncMode
import com.jariones.nordbuds3pro.protocol.AudioCodec
import com.jariones.nordbuds3pro.protocol.BuiltInEqPreset
import com.jariones.nordbuds3pro.protocol.CustomEqPreset
import com.jariones.nordbuds3pro.protocol.DualConnectedDevice
import com.jariones.nordbuds3pro.protocol.FitTestResult
import com.jariones.nordbuds3pro.protocol.GestureEntry
import com.jariones.nordbuds3pro.protocol.GestureFunction
import com.jariones.nordbuds3pro.protocol.NordBudsProtocol
import com.jariones.nordbuds3pro.protocol.PacketLogEntry
import com.jariones.nordbuds3pro.protocol.PartBattery
import com.jariones.nordbuds3pro.protocol.PersonalAncStatus
import com.jariones.nordbuds3pro.protocol.WearState

enum class ConnectionState(val labelPt: String) {
    DISCONNECTED("Desconectado"),
    CONNECTING("Conectando…"),
    CONNECTED("Conectado"),
    DEMO("Modo Demonstração")
}

enum class ThemePreference(val labelPt: String) {
    SYSTEM("Sistema"),
    LIGHT("Claro"),
    DARK("Escuro")
}

data class PairedBluetoothItem(
    val name: String,
    val address: String,
    val isLikelyNordBuds: Boolean
)

data class NordBudsUiState(
    val connectionState: ConnectionState = ConnectionState.DISCONNECTED,
    val deviceName: String = "OnePlus Nord Buds 3 Pro de Jariones",
    val deviceAddress: String = "",
    val hasBluetoothPermission: Boolean = false,
    val bluetoothEnabled: Boolean = true,
    val pairedDevices: List<PairedBluetoothItem> = emptyList(),
    val isDemoMode: Boolean = false,

    // Hardware identity & live analysis
    val productId: String = NordBudsProtocol.PRODUCT_ID_HEX,
    val firmwareVersion: String = "—",
    val activeCodec: AudioCodec = AudioCodec.AAC,
    val supportedBitmapBits: Set<Int> = emptySet(),
    val offeredEventCodes: List<Int> = emptyList(),

    // Battery & wear telemetry
    val leftBud: PartBattery = PartBattery(),
    val rightBud: PartBattery = PartBattery(),
    val chargingCase: PartBattery = PartBattery(),

    // Noise Control (ANC up to 49 dB)
    val ancMode: AncMode = AncMode.ANC_SMART,
    val smartActiveLevel: AncMode? = AncMode.ANC_MEDIUM,
    val ancHoldCycleMask: Int = 0x07, // Off (1) | ANC (2) | Transparency (4)
    val personalAncEnabled: Boolean = false,
    val personalAncHasStored: Boolean = false,
    val personalAncStatus: PersonalAncStatus = PersonalAncStatus.IDLE,

    // Sound Master EQ, Custom EQ & BassWave
    val currentEqId: Int = BuiltInEqPreset.BALANCED.slot,
    val customPresets: List<CustomEqPreset> = emptyList(),
    val bassWaveEnabled: Boolean = true,
    val bassWaveLevel: Int = 2, // -5..+5
    val goldenSoundEnabled: Boolean = false,

    // Feature Switches
    val wearDetectionEnabled: Boolean = true,
    val gameModeEnabled: Boolean = false,
    val dualConnectionEnabled: Boolean = true,
    val dualDevices: List<DualConnectedDevice> = emptyList(),
    val deletingDualDevices: Boolean = false,
    val spatial3dEnabled: Boolean = false,
    val hiResEnabled: Boolean = false,

    // Gestures (raw table preserved for full-table writes)
    val gestureTable: List<GestureEntry> = defaultNordBudsGestures(),
    val gesturesLoaded: Boolean = false,

    // Tools
    val findEarbudsRinging: Boolean = false,
    val fitTestRunning: Boolean = false,
    val leftFitResult: FitTestResult = FitTestResult.IDLE,
    val rightFitResult: FitTestResult = FitTestResult.IDLE,

    // Theme & UI feedback
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val dynamicColorEnabled: Boolean = true,
    val statusMessage: String? = null,
    val packetLog: List<PacketLogEntry> = emptyList()
) {
    val isInteractive: Boolean
        get() = connectionState == ConnectionState.CONNECTED || connectionState == ConnectionState.DEMO

    val canEditGestures: Boolean
        get() = isInteractive && (isDemoMode || gesturesLoaded)

    val anyBudInEar: Boolean
        get() = leftBud.wearState == WearState.IN_EAR || rightBud.wearState == WearState.IN_EAR

    fun gestureFor(device: Int, button: Int, action: Int): GestureFunction {
        val entry = gestureTable.firstOrNull {
            it.device == device && it.button == button && it.action == action
        }
        return GestureFunction.fromCode(entry?.function ?: 0x00)
    }

    companion object {
        fun defaultNordBudsGestures(): List<GestureEntry> = listOf(
            // Left earbud main controls (dev 01, btn 01)
            GestureEntry(0x01, 0x01, 0x01, GestureFunction.PLAY_PAUSE.code),
            GestureEntry(0x01, 0x01, 0x02, GestureFunction.PREVIOUS_TRACK.code),
            GestureEntry(0x01, 0x01, 0x03, GestureFunction.VOICE_ASSISTANT.code),
            GestureEntry(0x01, 0x01, 0x04, GestureFunction.ANC_CYCLE.code),
            GestureEntry(0x01, 0x01, 0x06, GestureFunction.VOLUME_DOWN.code),
            // Right earbud main controls (dev 02, btn 01)
            GestureEntry(0x02, 0x01, 0x01, GestureFunction.PLAY_PAUSE.code),
            GestureEntry(0x02, 0x01, 0x02, GestureFunction.NEXT_TRACK.code),
            GestureEntry(0x02, 0x01, 0x03, GestureFunction.GAME_MODE.code),
            GestureEntry(0x02, 0x01, 0x04, GestureFunction.ANC_CYCLE.code),
            GestureEntry(0x02, 0x01, 0x06, GestureFunction.VOLUME_UP.code),
            // Call controls (dev 04, btn 06)
            GestureEntry(0x04, 0x06, 0x02, GestureFunction.ANSWER_END_CALL.code),
            GestureEntry(0x04, 0x06, 0x06, GestureFunction.DECLINE_CALL.code)
        )

        fun demoState(): NordBudsUiState = NordBudsUiState(
            connectionState = ConnectionState.DEMO,
            deviceName = "OnePlus Nord Buds 3 Pro de Jariones",
            deviceAddress = "AA:BB:CC:06:44:14",
            isDemoMode = true,
            productId = "064414",
            firmwareVersion = "155.155.101",
            activeCodec = AudioCodec.AAC,
            supportedBitmapBits = setOf(0, 1, 3, 4, 5, 7, 8, 9, 10, 17, 19, 22, 26, 29, 34, 38, 43),
            offeredEventCodes = listOf(0x01, 0x02),
            leftBud = PartBattery(level = 90, charging = false, wearState = WearState.IN_EAR),
            rightBud = PartBattery(level = 85, charging = false, wearState = WearState.IN_EAR),
            chargingCase = PartBattery(level = 70, charging = false, wearState = WearState.IN_CASE_OPEN),
            ancMode = AncMode.ANC_SMART,
            smartActiveLevel = AncMode.ANC_MEDIUM,
            ancHoldCycleMask = 0x07,
            personalAncEnabled = false,
            personalAncHasStored = true,
            currentEqId = BuiltInEqPreset.BALANCED.slot,
            customPresets = listOf(
                CustomEqPreset(
                    id = 6,
                    name = "Rock & Graves",
                    gains = listOf(3, 2, 0, 1, 3, 2),
                    selected = false
                )
            ),
            bassWaveEnabled = true,
            bassWaveLevel = 2,
            goldenSoundEnabled = false,
            wearDetectionEnabled = true,
            gameModeEnabled = false,
            dualConnectionEnabled = true,
            dualDevices = listOf(
                DualConnectedDevice(
                    mac = "7A:41:2B:91:0C:11",
                    name = "OPPO Find X9 Pro",
                    connected = true,
                    isThisPhone = true,
                    isMainAudio = true,
                    isPlaying = true
                ),
                DualConnectedDevice(
                    mac = "44:8A:5B:12:9F:30",
                    name = "Notebook",
                    connected = true,
                    isThisPhone = false,
                    isMainAudio = false,
                    isPlaying = false
                ),
                DualConnectedDevice(
                    mac = "1C:69:7A:04:E2:88",
                    name = "Tablet Antigo",
                    connected = false,
                    isThisPhone = false,
                    isMainAudio = false,
                    isPlaying = false
                )
            ),
            packetLog = listOf(
                PacketLogEntry(
                    timestampMs = System.currentTimeMillis() - 4000,
                    direction = "TX",
                    summary = "Handshake / Bitmap",
                    hex = "AA 07 00 00 00 01 01 00 00"
                ),
                PacketLogEntry(
                    timestampMs = System.currentTimeMillis() - 3700,
                    direction = "RX",
                    summary = "RESP Product ID (064414)",
                    hex = "AA 0B 00 00 03 81 02 04 00 00 14 44 06"
                ),
                PacketLogEntry(
                    timestampMs = System.currentTimeMillis() - 3200,
                    direction = "RX",
                    summary = "Time Sync (respondido em 4ms)",
                    hex = "AA 0B 00 00 00 05 01 04 00 00 00 00 00"
                ),
                PacketLogEntry(
                    timestampMs = System.currentTimeMillis() - 2800,
                    direction = "RX",
                    summary = "RESP Battery (E:90% D:85% Estojo:70%)",
                    hex = "AA 0F 00 00 06 81 F0 08 00 00 03 01 5A 02 55 03 46"
                )
            )
        )
    }
}
