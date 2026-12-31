package com.jariones.nordbuds3pro.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.jariones.nordbuds3pro.bluetooth.NordBudsBluetoothManager
import com.jariones.nordbuds3pro.data.NordBudsPreferences
import com.jariones.nordbuds3pro.protocol.AncMode
import com.jariones.nordbuds3pro.protocol.BuiltInEqPreset
import com.jariones.nordbuds3pro.protocol.CustomEqPreset
import com.jariones.nordbuds3pro.protocol.DualConnectedDevice
import com.jariones.nordbuds3pro.protocol.FitTestResult
import com.jariones.nordbuds3pro.protocol.GestureEntry
import com.jariones.nordbuds3pro.protocol.GestureFunction
import com.jariones.nordbuds3pro.protocol.NordBudsParsers
import com.jariones.nordbuds3pro.protocol.NordBudsProtocol
import com.jariones.nordbuds3pro.protocol.OpoFrame
import com.jariones.nordbuds3pro.protocol.PacketLogEntry
import com.jariones.nordbuds3pro.protocol.PartBattery
import com.jariones.nordbuds3pro.protocol.PersonalAncStatus
import com.jariones.nordbuds3pro.protocol.WearState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class NordBudsViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = NordBudsPreferences(application)

    private val _uiState = MutableStateFlow(
        NordBudsUiState(
            deviceName = prefs.lastDeviceName.ifBlank { "OnePlus Nord Buds 3 Pro de Jariones" },
            deviceAddress = prefs.lastDeviceAddress,
            ancMode = prefs.lastAncMode,
            themePreference = prefs.themePreference,
            dynamicColorEnabled = prefs.dynamicColorEnabled
        )
    )
    val uiState: StateFlow<NordBudsUiState> = _uiState.asStateFlow()

    private var initJob: Job? = null
    private var fitTimeoutJob: Job? = null
    private var personalAncTimeoutJob: Job? = null

    private val btManager = NordBudsBluetoothManager(
        context = application,
        onConnected = { name, addr ->
            prefs.lastDeviceName = name
            prefs.lastDeviceAddress = addr
            _uiState.update {
                it.copy(
                    connectionState = ConnectionState.CONNECTED,
                    isDemoMode = false,
                    deviceName = name,
                    deviceAddress = addr,
                    gesturesLoaded = false,
                    offeredEventCodes = emptyList(),
                    supportedBitmapBits = emptySet(),
                    statusMessage = "Conectado a $name"
                )
            }
            runInitSequence()
        },
        onDisconnected = { reason ->
            initJob?.cancel()
            fitTimeoutJob?.cancel()
            personalAncTimeoutJob?.cancel()
            _uiState.update { state ->
                if (state.isDemoMode) {
                    state
                } else {
                    clearLiveTelemetry(state).copy(
                        connectionState = ConnectionState.DISCONNECTED,
                        statusMessage = reason ?: state.statusMessage
                    )
                }
            }
        },
        onFrameReceived = { frame -> handleIncomingFrame(frame) },
        onPacketLogged = { dir, summary, hex -> appendLog(dir, summary, hex) }
    )

    private fun clearLiveTelemetry(state: NordBudsUiState): NordBudsUiState = state.copy(
        firmwareVersion = "—",
        supportedBitmapBits = emptySet(),
        offeredEventCodes = emptyList(),
        leftBud = PartBattery(),
        rightBud = PartBattery(),
        chargingCase = PartBattery(),
        dualDevices = emptyList(),
        deletingDualDevices = false,
        gesturesLoaded = false,
        findEarbudsRinging = false,
        fitTestRunning = false,
        personalAncStatus = PersonalAncStatus.IDLE
    )

    fun onPermissionStatusChanged(granted: Boolean) {
        val enabled = btManager.isBluetoothEnabled()
        val devices = if (granted && enabled) btManager.listPairedDevices() else emptyList()
        _uiState.update { state ->
            val saved = devices.firstOrNull { it.address.equals(prefs.lastDeviceAddress, ignoreCase = true) }
            val autoTarget = saved
                ?: devices.firstOrNull { it.name.contains("Nord Buds 3 Pro", ignoreCase = true) }
                ?: devices.firstOrNull { it.isLikelyNordBuds }

            state.copy(
                hasBluetoothPermission = granted,
                bluetoothEnabled = enabled,
                pairedDevices = devices,
                deviceName = autoTarget?.name ?: state.deviceName,
                deviceAddress = autoTarget?.address ?: state.deviceAddress
            )
        }
    }

    fun onBluetoothAdapterStateChanged(enabled: Boolean) {
        if (!enabled && !_uiState.value.isDemoMode) {
            btManager.disconnect(silent = true)
            _uiState.update {
                clearLiveTelemetry(it).copy(
                    bluetoothEnabled = false,
                    connectionState = ConnectionState.DISCONNECTED,
                    pairedDevices = emptyList(),
                    statusMessage = "Bluetooth desativado."
                )
            }
        } else {
            refreshPairedDevices()
        }
    }

    fun onAclDeviceConnected(address: String) {
        val state = _uiState.value
        if (state.isDemoMode || state.connectionState != ConnectionState.DISCONNECTED) return
        val knownTarget = state.deviceAddress.equals(address, ignoreCase = true) ||
            state.pairedDevices.any { it.address.equals(address, ignoreCase = true) && it.isLikelyNordBuds }
        if (knownTarget && state.hasBluetoothPermission) {
            refreshPairedDevices()
            val item = _uiState.value.pairedDevices.firstOrNull { it.address.equals(address, ignoreCase = true) }
            if (item != null) connectToDevice(item)
        }
    }

    fun onAclDeviceDisconnected(address: String) {
        val state = _uiState.value
        if (!state.isDemoMode && state.deviceAddress.equals(address, ignoreCase = true)) {
            btManager.disconnect(silent = true)
            _uiState.update {
                clearLiveTelemetry(it).copy(
                    connectionState = ConnectionState.DISCONNECTED,
                    statusMessage = "Fones desconectados do aparelho."
                )
            }
        }
    }

    fun refreshPairedDevices() {
        val granted = _uiState.value.hasBluetoothPermission
        val enabled = btManager.isBluetoothEnabled()
        val devices = if (granted && enabled) btManager.listPairedDevices() else emptyList()
        _uiState.update { it.copy(bluetoothEnabled = enabled, pairedDevices = devices) }
    }

    fun connectToDevice(item: PairedBluetoothItem) {
        prefs.lastDeviceAddress = item.address
        prefs.lastDeviceName = item.name
        _uiState.update {
            clearLiveTelemetry(it).copy(
                isDemoMode = false,
                connectionState = ConnectionState.CONNECTING,
                deviceName = item.name,
                deviceAddress = item.address,
                statusMessage = "Conectando a ${item.name}…"
            )
        }
        btManager.connect(item.address)
    }

    fun autoConnectOrHint() {
        val state = _uiState.value
        if (!state.hasBluetoothPermission) {
            setStatus("Conceda permissão de Bluetooth para conectar aos fones.")
            return
        }
        refreshPairedDevices()
        val updated = _uiState.value.pairedDevices
        val best = updated.firstOrNull { it.address == state.deviceAddress }
            ?: updated.firstOrNull { it.name.contains("Nord Buds 3 Pro", ignoreCase = true) }
            ?: updated.firstOrNull { it.isLikelyNordBuds }

        if (best != null) {
            connectToDevice(best)
        } else {
            setStatus("Nenhum OnePlus Nord Buds 3 Pro pareado encontrado. Pareie no Bluetooth ou ative o Modo Demonstração.")
        }
    }

    fun disconnect() {
        initJob?.cancel()
        fitTimeoutJob?.cancel()
        personalAncTimeoutJob?.cancel()
        btManager.disconnect()
        _uiState.update {
            clearLiveTelemetry(it).copy(
                connectionState = ConnectionState.DISCONNECTED,
                isDemoMode = false,
                statusMessage = "Desconectado"
            )
        }
    }

    fun toggleDemoMode(enable: Boolean) {
        if (enable) {
            btManager.disconnect(silent = true)
            initJob?.cancel()
            val prevTheme = _uiState.value.themePreference
            val prevDyn = _uiState.value.dynamicColorEnabled
            val prevPerm = _uiState.value.hasBluetoothPermission
            val prevPaired = _uiState.value.pairedDevices
            _uiState.value = NordBudsUiState.demoState().copy(
                themePreference = prevTheme,
                dynamicColorEnabled = prevDyn,
                hasBluetoothPermission = prevPerm,
                pairedDevices = prevPaired,
                gesturesLoaded = true,
                statusMessage = "Modo Demonstração ativo — todas as opções liberadas para teste"
            )
        } else {
            _uiState.update {
                clearLiveTelemetry(it).copy(
                    isDemoMode = false,
                    connectionState = ConnectionState.DISCONNECTED,
                    statusMessage = "Modo Demonstração desativado"
                )
            }
        }
    }

    private fun runInitSequence() {
        initJob?.cancel()
        initJob = viewModelScope.launch {
            delay(300)
            sendStep(NordBudsProtocol.buildHandshake(btManager.nextSeq()), "Handshake")
            sendStep(NordBudsProtocol.buildProductIdQuery(btManager.nextSeq()), "Product ID")
            sendStep(NordBudsProtocol.buildEventsQuery(btManager.nextSeq()), "Offered Events")

            // Poll briefly for 0x8200 reply before subscribing
            var waited = 0
            while (_uiState.value.offeredEventCodes.isEmpty() && waited < 600) {
                delay(50)
                waited += 50
            }

            val offered = _uiState.value.offeredEventCodes
            val desired = listOf(
                NordBudsProtocol.EVENT_BATTERY,
                NordBudsProtocol.EVENT_WEARING,
                NordBudsProtocol.EVENT_ANC,
                NordBudsProtocol.EVENT_FIT_TEST,
                NordBudsProtocol.EVENT_HEARING_TEST,
                NordBudsProtocol.EVENT_PERSONAL_ANC
            )
            val toSubscribe = if (offered.isNotEmpty()) {
                desired.filter { it in offered }
            } else {
                listOf(NordBudsProtocol.EVENT_BATTERY, NordBudsProtocol.EVENT_WEARING)
            }
            val bitmap = _uiState.value.supportedBitmapBits
            val supportsBatchSub = bitmap.isEmpty() || (22 in bitmap)
            if (toSubscribe.isNotEmpty()) {
                if (supportsBatchSub) {
                    sendStep(
                        NordBudsProtocol.buildSubscribeEvents(btManager.nextSeq(), toSubscribe),
                        "Subscribe ${toSubscribe.joinToString { "%02X".format(it) }}"
                    )
                } else {
                    for (code in toSubscribe) {
                        sendStep(
                            NordBudsProtocol.buildSubscribeSingleEvent(btManager.nextSeq(), code),
                            "Subscribe 0x%02X".format(code)
                        )
                    }
                }
            }

            sendStep(NordBudsProtocol.buildFeaturesQuery(), "Features Query")
            sendStep(NordBudsProtocol.buildAncCurrentQuery(btManager.nextSeq()), "ANC Mode")
            sendStep(NordBudsProtocol.buildAncSmartLevelQuery(btManager.nextSeq()), "Smart ANC Level")
            sendStep(NordBudsProtocol.buildAncHoldCycleQuery(btManager.nextSeq()), "ANC Hold Cycle")
            sendStep(NordBudsProtocol.buildBatteryQuery(), "Battery Query")
            sendStep(NordBudsProtocol.buildWearingQuery(), "Wear State Query")
            sendStep(NordBudsProtocol.buildGesturesQuery(btManager.nextSeq()), "Gestures Query")
            sendStep(NordBudsProtocol.buildEqCurrentQuery(btManager.nextSeq()), "Current EQ")
            sendStep(NordBudsProtocol.buildEqCustomListQuery(btManager.nextSeq()), "Custom EQ List")
            sendStep(NordBudsProtocol.buildBassWaveQuery(btManager.nextSeq()), "BassWave Level")
            sendStep(NordBudsProtocol.buildDualDevicesQuery(btManager.nextSeq()), "Dual Devices")
            sendStep(NordBudsProtocol.buildCodecQuery(btManager.nextSeq()), "Active Codec")
            sendStep(NordBudsProtocol.buildPersonalAncCheck(btManager.nextSeq()), "Personal ANC Check")
            sendStep(NordBudsProtocol.buildFirmwareQuery(btManager.nextSeq()), "Firmware Version")
        }
    }

    private suspend fun sendStep(frame: ByteArray, label: String) {
        btManager.sendRaw(frame, label)
        delay(170)
    }

    fun refreshAllTelemetry() {
        if (_uiState.value.isDemoMode) {
            setStatus("Telemetria simulada atualizada.")
            return
        }
        if (_uiState.value.connectionState != ConnectionState.CONNECTED) return
        runInitSequence()
    }

    // --- ANC Actions ---

    fun setAncMode(mode: AncMode) {
        val state = _uiState.value
        if (state.isDemoMode) {
            _uiState.update {
                it.copy(
                    ancMode = mode,
                    smartActiveLevel = if (mode == AncMode.ANC_SMART) AncMode.ANC_MEDIUM else it.smartActiveLevel
                )
            }
            appendLog("TX", "ANC Set (${mode.labelPt})", "SIMULATED 0x0404")
            return
        }
        if (state.connectionState != ConnectionState.CONNECTED) return
        _uiState.update { it.copy(ancMode = mode) }
        viewModelScope.launch {
            btManager.sendRaw(NordBudsProtocol.buildAncSet(btManager.nextSeq(), mode), "Set ANC: ${mode.shortLabelPt}")
            delay(180)
            btManager.sendRaw(NordBudsProtocol.buildAncCurrentQuery(btManager.nextSeq()), "Confirm ANC")
            if (mode == AncMode.ANC_SMART) {
                delay(180)
                btManager.sendRaw(NordBudsProtocol.buildAncSmartLevelQuery(btManager.nextSeq()), "Confirm Smart Level")
            }
        }
    }

    fun toggleAncHoldCycleBit(bit: Int) {
        val current = _uiState.value.ancHoldCycleMask
        val toggled = current xor bit
        // OnePlus models require at least 2 modes in the hold cycle
        if (Integer.bitCount(toggled and 0x07) < 2) {
            setStatus("Mantenha pelo menos 2 modos selecionados para alternar ao segurar.")
            return
        }
        val nextMask = toggled and 0x07
        _uiState.update { it.copy(ancHoldCycleMask = nextMask) }
        if (_uiState.value.isDemoMode) {
            appendLog("TX", "ANC Hold Cycle mask=0x%02X".format(nextMask), "SIMULATED 0x0404 02 01")
            return
        }
        viewModelScope.launch {
            btManager.sendRaw(
                NordBudsProtocol.buildAncHoldCycleWrite(btManager.nextSeq(), nextMask),
                "ANC Hold Cycle (0x%02X)".format(nextMask)
            )
            delay(180)
            btManager.sendRaw(NordBudsProtocol.buildAncHoldCycleQuery(btManager.nextSeq()), "Confirm Hold Cycle")
        }
    }

    // --- Feature Switch Actions ---

    fun setWearDetection(enabled: Boolean) =
        writeFeature(NordBudsProtocol.FEAT_WEAR_DETECTION, enabled, "Detecção Intra-Auricular") {
            it.copy(wearDetectionEnabled = enabled)
        }

    fun setGameMode(enabled: Boolean) =
        writeFeature(NordBudsProtocol.FEAT_GAME_MODE, enabled, "Modo Jogo 47ms") {
            it.copy(gameModeEnabled = enabled)
        }

    fun setGoldenSound(enabled: Boolean) =
        writeFeature(NordBudsProtocol.FEAT_GOLDEN_SOUND, enabled, "Golden Sound") {
            it.copy(goldenSoundEnabled = enabled)
        }

    fun setSpatial3d(enabled: Boolean) {
        if (_uiState.value.isDemoMode) {
            _uiState.update {
                it.copy(
                    spatial3dEnabled = enabled,
                    hiResEnabled = if (enabled) false else it.hiResEnabled
                )
            }
            appendLog("TX", "3D Audio = $enabled", "SIMULATED 0x0403 1B")
            return
        }
        if (_uiState.value.connectionState != ConnectionState.CONNECTED) return
        viewModelScope.launch {
            if (enabled && _uiState.value.hiResEnabled) {
                btManager.sendRaw(
                    NordBudsProtocol.buildFeatureWrite(btManager.nextSeq(), NordBudsProtocol.FEAT_HIRES_AUDIO, false),
                    "Disable Hi-Res for 3D"
                )
                delay(150)
            }
            btManager.sendRaw(
                NordBudsProtocol.buildFeatureWrite(btManager.nextSeq(), NordBudsProtocol.FEAT_SPATIAL_3D, enabled),
                "3D Audio ($enabled)"
            )
            delay(200)
            btManager.sendRaw(NordBudsProtocol.buildFeaturesQuery(), "Confirm Features")
        }
    }

    fun setHiResAudio(enabled: Boolean) {
        if (_uiState.value.isDemoMode) {
            _uiState.update {
                it.copy(
                    hiResEnabled = enabled,
                    spatial3dEnabled = if (enabled) false else it.spatial3dEnabled
                )
            }
            appendLog("TX", "Hi-Res = $enabled", "SIMULATED 0x0403 18")
            return
        }
        if (_uiState.value.connectionState != ConnectionState.CONNECTED) return
        viewModelScope.launch {
            if (enabled && _uiState.value.spatial3dEnabled) {
                btManager.sendRaw(
                    NordBudsProtocol.buildFeatureWrite(btManager.nextSeq(), NordBudsProtocol.FEAT_SPATIAL_3D, false),
                    "Disable 3D for Hi-Res"
                )
                delay(150)
            }
            btManager.sendRaw(
                NordBudsProtocol.buildFeatureWrite(btManager.nextSeq(), NordBudsProtocol.FEAT_HIRES_AUDIO, enabled),
                "Hi-Res Audio ($enabled)"
            )
            delay(200)
            btManager.sendRaw(NordBudsProtocol.buildFeaturesQuery(), "Confirm Features")
        }
    }

    fun setDualConnection(enabled: Boolean) {
        _uiState.update { it.copy(dualConnectionEnabled = enabled) }
        if (_uiState.value.isDemoMode) {
            appendLog("TX", "Dual Connection = $enabled", "SIMULATED 0x0403 11 + 0x0413")
            return
        }
        if (_uiState.value.connectionState != ConnectionState.CONNECTED) return
        viewModelScope.launch {
            btManager.sendRaw(
                NordBudsProtocol.buildFeatureWrite(btManager.nextSeq(), NordBudsProtocol.FEAT_DUAL_CONNECTION, enabled),
                "Dual Connection ($enabled)"
            )
            delay(150)
            btManager.sendRaw(
                NordBudsProtocol.buildDualAutoSwitchState(btManager.nextSeq(), enabled),
                "Dual Auto-Switch State"
            )
            delay(200)
            btManager.sendRaw(NordBudsProtocol.buildFeaturesQuery(), "Confirm Features")
            delay(150)
            btManager.sendRaw(NordBudsProtocol.buildDualDevicesQuery(btManager.nextSeq()), "Refresh Dual Devices")
        }
    }

    fun refreshDualDevices() {
        if (_uiState.value.isDemoMode) {
            setStatus("Lista de dispositivos simulada atualizada.")
            return
        }
        if (_uiState.value.connectionState != ConnectionState.CONNECTED) return
        viewModelScope.launch {
            btManager.sendRaw(NordBudsProtocol.buildDualDevicesQuery(btManager.nextSeq()), "Refresh Dual Devices")
        }
    }

    fun forgetDualDevices(targets: List<DualConnectedDevice>) {
        val removable = targets.filter { !it.isThisPhone }
        if (removable.isEmpty()) {
            setStatus("Não é possível apagar o aparelho atual conectado.")
            return
        }

        if (_uiState.value.isDemoMode) {
            val removeMacs = removable.map { it.mac.uppercase() }.toSet()
            _uiState.update { state ->
                state.copy(
                    dualDevices = state.dualDevices.filterNot { it.mac.uppercase() in removeMacs }
                )
            }
            removable.forEach { dev ->
                appendLog("TX", "Forget Device: ${dev.name} (${dev.mac})", "SIMULATED 0x0429 / 0x040B")
            }
            val msg = if (removable.size == 1) {
                "\"${removable.first().name}\" removido do registro."
            } else {
                "${removable.size} dispositivos removidos do registro."
            }
            setStatus(msg)
            return
        }

        if (_uiState.value.connectionState != ConnectionState.CONNECTED) return
        if (_uiState.value.deletingDualDevices) return

        viewModelScope.launch {
            _uiState.update { it.copy(deletingDualDevices = true) }
            try {
                val hasBit59 = 59 in _uiState.value.supportedBitmapBits
                val targetMacs = removable.map { it.mac.uppercase() }.toSet()

                suspend fun sendForgetPass(devices: List<DualConnectedDevice>, use0429: Boolean) {
                    for (dev in devices) {
                        val frame = if (use0429) {
                            val mac = dev.macBytesWrittenOrder() ?: continue
                            NordBudsProtocol.buildForgetDevice0429(btManager.nextSeq(), mac)
                        } else {
                            val mac = dev.macBytesListOrder() ?: continue
                            NordBudsProtocol.buildForgetDevice040B(btManager.nextSeq(), mac)
                        }
                        val cmdLabel = if (use0429) "0x0429" else "0x040B"
                        btManager.sendRaw(frame, "Forget ($cmdLabel): ${dev.name}")
                        delay(260)
                    }
                    btManager.sendRaw(
                        NordBudsProtocol.buildDualDevicesQuery(btManager.nextSeq()),
                        "Verify Dual Devices"
                    )
                    delay(450)
                }

                // Pass 1: use preferred command based on handshake bitmap bit 59
                sendForgetPass(removable, use0429 = hasBit59)

                // Check which targets are still present on the earbuds after read-back
                var stillPresent = _uiState.value.dualDevices.filter { it.mac.uppercase() in targetMacs }
                if (stillPresent.isNotEmpty()) {
                    // Pass 2: automatically try the alternate OPOv1 unpair command
                    sendForgetPass(stillPresent, use0429 = !hasBit59)
                    stillPresent = _uiState.value.dualDevices.filter { it.mac.uppercase() in targetMacs }
                }

                val removedCount = removable.size - stillPresent.size
                val feedback = when {
                    stillPresent.isEmpty() && removedCount == 1 ->
                        "\"${removable.first().name}\" apagado do registro dos fones."
                    stillPresent.isEmpty() ->
                        "$removedCount dispositivos apagados do registro dos fones."
                    removedCount > 0 ->
                        "$removedCount removido(s), mas ${stillPresent.size} permaneceu(ram) no fone."
                    else ->
                        "O firmware do fone não aceitou apagar remotamente via Bluetooth (confira o log OPOv1 ou faça reset pelo botão do estojo)."
                }
                setStatus(feedback)
            } finally {
                _uiState.update { it.copy(deletingDualDevices = false) }
            }
        }
    }

    fun setPersonalAncEnabled(enabled: Boolean) {
        if (_uiState.value.isDemoMode) {
            _uiState.update {
                it.copy(
                    personalAncEnabled = enabled,
                    personalAncStatus = if (enabled) PersonalAncStatus.APPLIED else PersonalAncStatus.IDLE
                )
            }
            return
        }
        if (_uiState.value.connectionState != ConnectionState.CONNECTED) return
        viewModelScope.launch {
            if (!enabled) {
                btManager.sendRaw(
                    NordBudsProtocol.buildFeatureWrite(btManager.nextSeq(), NordBudsProtocol.FEAT_PERSONAL_ANC, false),
                    "Personal ANC Off"
                )
            } else if (_uiState.value.personalAncHasStored) {
                btManager.sendRaw(
                    NordBudsProtocol.buildPersonalAncAction(btManager.nextSeq(), 0x02),
                    "Apply Stored Personal ANC"
                )
            } else {
                startPersonalAncCalibration()
                return@launch
            }
            delay(200)
            btManager.sendRaw(NordBudsProtocol.buildFeaturesQuery(), "Confirm Personal ANC")
        }
    }

    fun startPersonalAncCalibration() {
        _uiState.update { it.copy(personalAncStatus = PersonalAncStatus.TESTING) }
        if (_uiState.value.isDemoMode) {
            personalAncTimeoutJob?.cancel()
            personalAncTimeoutJob = viewModelScope.launch {
                delay(2400)
                _uiState.update {
                    it.copy(
                        personalAncEnabled = true,
                        personalAncHasStored = true,
                        personalAncStatus = PersonalAncStatus.APPLIED
                    )
                }
            }
            return
        }
        if (_uiState.value.connectionState != ConnectionState.CONNECTED) return
        viewModelScope.launch {
            btManager.sendRaw(
                NordBudsProtocol.buildPersonalAncAction(btManager.nextSeq(), 0x01),
                "Start Personal ANC Calibration"
            )
        }
        personalAncTimeoutJob?.cancel()
        personalAncTimeoutJob = viewModelScope.launch {
            delay(15_000)
            if (_uiState.value.personalAncStatus == PersonalAncStatus.TESTING) {
                btManager.sendRaw(
                    NordBudsProtocol.buildPersonalAncAction(btManager.nextSeq(), 0x03),
                    "Cancel Personal ANC Timeout"
                )
                _uiState.update {
                    it.copy(
                        personalAncStatus = PersonalAncStatus.IDLE,
                        statusMessage = "Tempo esgotado na calibração do ANC Personalizado."
                    )
                }
            }
        }
    }

    private fun writeFeature(
        featureId: Int,
        enabled: Boolean,
        label: String,
        optimistic: (NordBudsUiState) -> NordBudsUiState
    ) {
        _uiState.update(optimistic)
        if (_uiState.value.isDemoMode) {
            appendLog("TX", "$label = $enabled", "SIMULATED 0x0403 %02X".format(featureId))
            return
        }
        if (_uiState.value.connectionState != ConnectionState.CONNECTED) return
        viewModelScope.launch {
            btManager.sendRaw(
                NordBudsProtocol.buildFeatureWrite(btManager.nextSeq(), featureId, enabled),
                "$label ($enabled)"
            )
            delay(if (featureId == NordBudsProtocol.FEAT_GAME_MODE) 1100 else 200)
            btManager.sendRaw(NordBudsProtocol.buildFeaturesQuery(), "Confirm $label")
        }
    }

    // --- Sound Master EQ, Custom EQ & BassWave Actions ---

    fun selectBuiltInEq(preset: BuiltInEqPreset) {
        _uiState.update { state ->
            state.copy(
                currentEqId = preset.slot,
                customPresets = state.customPresets.map { it.copy(selected = false) }
            )
        }
        if (_uiState.value.isDemoMode) {
            appendLog("TX", "EQ Preset: ${preset.labelPt} (slot ${preset.slot})", "SIMULATED 0x0406")
            return
        }
        if (_uiState.value.connectionState != ConnectionState.CONNECTED) return
        viewModelScope.launch {
            btManager.sendRaw(
                NordBudsProtocol.buildEqSelectBuiltIn(btManager.nextSeq(), preset),
                "EQ: ${preset.labelPt}"
            )
            delay(180)
            btManager.sendRaw(NordBudsProtocol.buildEqCurrentQuery(btManager.nextSeq()), "Confirm EQ")
        }
    }

    fun selectCustomEq(preset: CustomEqPreset) {
        saveCustomEq(preset)
    }

    fun createCustomEq(name: String, gains: List<Int>) {
        val cleanName = name.trim().ifEmpty { "Personalizado ${_uiState.value.customPresets.size + 1}" }
        val normalizedGains = List(6) { idx -> gains.getOrElse(idx) { 0 }.coerceIn(-6, 6) }
        val newPreset = CustomEqPreset(
            id = 0,
            name = cleanName,
            freqs = NordBudsProtocol.CUSTOM_EQ_FREQS,
            gains = normalizedGains,
            selected = true
        )
        if (_uiState.value.isDemoMode) {
            val nextId = (_uiState.value.customPresets.maxOfOrNull { it.id } ?: 5) + 1
            val created = newPreset.copy(id = nextId)
            _uiState.update { state ->
                state.copy(
                    currentEqId = nextId,
                    customPresets = state.customPresets.map { it.copy(selected = false) } + created
                )
            }
            appendLog("TX", "Create Custom EQ: $cleanName", "SIMULATED 0x0418 01")
            return
        }
        if (_uiState.value.connectionState != ConnectionState.CONNECTED) return
        viewModelScope.launch {
            btManager.sendRaw(
                NordBudsProtocol.buildEqCustomWrite(btManager.nextSeq(), 0x01, newPreset),
                "Create EQ: $cleanName"
            )
            delay(250)
            btManager.sendRaw(NordBudsProtocol.buildEqCustomListQuery(btManager.nextSeq()), "Refresh Custom EQ")
            delay(150)
            btManager.sendRaw(NordBudsProtocol.buildEqCurrentQuery(btManager.nextSeq()), "Confirm EQ")
        }
    }

    fun saveCustomEq(preset: CustomEqPreset) {
        _uiState.update { state ->
            state.copy(
                currentEqId = preset.id,
                customPresets = state.customPresets.map {
                    if (it.id == preset.id) preset.copy(selected = true) else it.copy(selected = false)
                }
            )
        }
        if (_uiState.value.isDemoMode) {
            appendLog("TX", "Save Custom EQ: ${preset.name}", "SIMULATED 0x0418 02")
            return
        }
        if (_uiState.value.connectionState != ConnectionState.CONNECTED) return
        viewModelScope.launch {
            btManager.sendRaw(
                NordBudsProtocol.buildEqCustomWrite(btManager.nextSeq(), 0x02, preset),
                "Save EQ: ${preset.name}"
            )
            delay(200)
            btManager.sendRaw(NordBudsProtocol.buildEqCustomListQuery(btManager.nextSeq()), "Refresh Custom EQ")
            delay(150)
            btManager.sendRaw(NordBudsProtocol.buildEqCurrentQuery(btManager.nextSeq()), "Confirm EQ")
        }
    }

    fun deleteCustomEq(preset: CustomEqPreset) {
        if (_uiState.value.isDemoMode) {
            _uiState.update { state ->
                val remaining = state.customPresets.filterNot { it.id == preset.id }
                val newCurrent = if (state.currentEqId == preset.id) BuiltInEqPreset.BALANCED.slot else state.currentEqId
                state.copy(currentEqId = newCurrent, customPresets = remaining)
            }
            appendLog("TX", "Delete Custom EQ: ${preset.name}", "SIMULATED 0x0418 03")
            return
        }
        if (_uiState.value.connectionState != ConnectionState.CONNECTED) return
        viewModelScope.launch {
            btManager.sendRaw(
                NordBudsProtocol.buildEqCustomWrite(btManager.nextSeq(), 0x03, preset),
                "Delete EQ: ${preset.name}"
            )
            delay(250)
            btManager.sendRaw(NordBudsProtocol.buildEqCustomListQuery(btManager.nextSeq()), "Refresh Custom EQ")
            delay(150)
            btManager.sendRaw(NordBudsProtocol.buildEqCurrentQuery(btManager.nextSeq()), "Confirm EQ")
        }
    }

    fun setBassWaveEnabled(enabled: Boolean) =
        writeFeature(NordBudsProtocol.FEAT_BASSWAVE, enabled, "BassWave™") {
            it.copy(bassWaveEnabled = enabled)
        }

    fun setBassWaveLevel(level: Int) {
        val clamped = level.coerceIn(-5, 5)
        val wasEnabled = _uiState.value.bassWaveEnabled
        _uiState.update { it.copy(bassWaveLevel = clamped, bassWaveEnabled = true) }
        if (_uiState.value.isDemoMode) {
            appendLog("TX", "BassWave Level = $clamped", "SIMULATED 0x041B")
            return
        }
        if (_uiState.value.connectionState != ConnectionState.CONNECTED) return
        viewModelScope.launch {
            if (!wasEnabled) {
                btManager.sendRaw(
                    NordBudsProtocol.buildFeatureWrite(btManager.nextSeq(), NordBudsProtocol.FEAT_BASSWAVE, true),
                    "Enable BassWave"
                )
                delay(120)
            }
            btManager.sendRaw(
                NordBudsProtocol.buildBassWaveWrite(btManager.nextSeq(), clamped),
                "BassWave Level ($clamped)"
            )
            delay(180)
            btManager.sendRaw(NordBudsProtocol.buildBassWaveQuery(btManager.nextSeq()), "Confirm BassWave")
        }
    }

    // --- Gesture Actions ---

    fun updateGesture(device: Int, button: Int, action: Int, function: GestureFunction) {
        val state = _uiState.value
        if (!state.canEditGestures) {
            setStatus("Aguarde o carregamento dos gestos atuais dos fones…")
            return
        }
        val current = state.gestureTable.toMutableList()
        var matched = false
        for (i in current.indices) {
            val e = current[i]
            if (e.device == device && e.button == button && e.action == action) {
                current[i] = e.copy(function = function.code)
                matched = true
            }
        }
        if (!matched) {
            current.add(GestureEntry(device, button, action, function.code))
        }
        _uiState.update { it.copy(gestureTable = current) }

        if (_uiState.value.isDemoMode) {
            appendLog("TX", "Gesture (dev=$device act=$action -> ${function.labelPt})", "SIMULATED 0x0401")
            return
        }
        if (_uiState.value.connectionState != ConnectionState.CONNECTED) return
        viewModelScope.launch {
            val payloadList = if (button == 0x06) {
                listOf(GestureEntry(device, button, action, function.code))
            } else {
                current
            }
            btManager.sendRaw(
                NordBudsProtocol.buildGesturesWrite(btManager.nextSeq(), payloadList),
                "Gesture Write (${function.labelPt})"
            )
            delay(250)
            btManager.sendRaw(NordBudsProtocol.buildGesturesQuery(btManager.nextSeq()), "Confirm Gestures")
        }
    }

    // --- Tools Actions ---

    fun toggleFindEarbuds() {
        val next = !_uiState.value.findEarbudsRinging
        _uiState.update { it.copy(findEarbudsRinging = next) }
        if (_uiState.value.isDemoMode) {
            appendLog("TX", "Find My Earbuds = $next", "SIMULATED 0x0400")
            return
        }
        if (_uiState.value.connectionState != ConnectionState.CONNECTED) return
        viewModelScope.launch {
            btManager.sendRaw(
                NordBudsProtocol.buildFindEarbuds(btManager.nextSeq(), next),
                if (next) "Find Earbuds Start" else "Find Earbuds Stop"
            )
        }
    }

    fun startFitTest() {
        _uiState.update {
            it.copy(
                fitTestRunning = true,
                leftFitResult = FitTestResult.TESTING,
                rightFitResult = FitTestResult.TESTING
            )
        }
        if (_uiState.value.isDemoMode) {
            fitTimeoutJob?.cancel()
            fitTimeoutJob = viewModelScope.launch {
                delay(2200)
                _uiState.update {
                    it.copy(
                        fitTestRunning = false,
                        leftFitResult = FitTestResult.GOOD,
                        rightFitResult = FitTestResult.GOOD
                    )
                }
            }
            return
        }
        if (_uiState.value.connectionState != ConnectionState.CONNECTED) return
        viewModelScope.launch {
            btManager.sendRaw(NordBudsProtocol.buildFitTest(btManager.nextSeq(), true), "Start Fit Test")
        }
        fitTimeoutJob?.cancel()
        fitTimeoutJob = viewModelScope.launch {
            delay(15_000)
            if (_uiState.value.fitTestRunning) {
                stopFitTest()
                setStatus("Teste de ajuste expirou. Verifique se ambos os fones estão nos ouvidos.")
            }
        }
    }

    fun stopFitTest() {
        fitTimeoutJob?.cancel()
        _uiState.update { it.copy(fitTestRunning = false) }
        if (!_uiState.value.isDemoMode && _uiState.value.connectionState == ConnectionState.CONNECTED) {
            viewModelScope.launch {
                btManager.sendRaw(NordBudsProtocol.buildFitTest(btManager.nextSeq(), false), "Stop Fit Test")
            }
        }
    }

    // --- UI Preferences ---

    fun setThemePreference(pref: ThemePreference) {
        prefs.themePreference = pref
        _uiState.update { it.copy(themePreference = pref) }
    }

    fun setDynamicColorEnabled(enabled: Boolean) {
        prefs.dynamicColorEnabled = enabled
        _uiState.update { it.copy(dynamicColorEnabled = enabled) }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun clearPacketLog() {
        _uiState.update { it.copy(packetLog = emptyList()) }
    }

    private fun setStatus(msg: String) {
        _uiState.update { it.copy(statusMessage = msg) }
    }

    private fun appendLog(direction: String, summary: String, hex: String) {
        val entry = PacketLogEntry(
            timestampMs = System.currentTimeMillis(),
            direction = direction,
            summary = summary,
            hex = hex
        )
        _uiState.update { state ->
            val updated = (listOf(entry) + state.packetLog).take(120)
            state.copy(packetLog = updated)
        }
    }

    // --- Incoming OPOv1 Frame Dispatcher ---

    private fun handleIncomingFrame(frame: OpoFrame) {
        val payload = frame.payload
        when (frame.cmd) {
            NordBudsProtocol.CMD_HANDSHAKE or 0x8000 -> {
                val bits = NordBudsParsers.parseCommandBitmap(payload)
                if (bits.isNotEmpty()) {
                    _uiState.update { it.copy(supportedBitmapBits = bits) }
                }
            }

            NordBudsProtocol.CMD_PRODUCT_ID or 0x8000 -> {
                NordBudsParsers.parseProductId(payload)?.let { pid ->
                    _uiState.update { it.copy(productId = pid) }
                }
            }

            NordBudsProtocol.CMD_FIRMWARE or 0x8000 -> {
                NordBudsParsers.parseFirmware(payload)?.let { fw ->
                    _uiState.update { it.copy(firmwareVersion = fw) }
                }
            }

            NordBudsProtocol.CMD_EVENTS_QUERY or 0x8000 -> {
                val codes = NordBudsParsers.parseOfferedEvents(payload)
                _uiState.update { it.copy(offeredEventCodes = codes) }
            }

            NordBudsProtocol.CMD_BATTERY or 0x8000 -> {
                applyBatteryUpdate(NordBudsParsers.parseBatteryList(payload, hasStatusPrefix = true))
            }

            NordBudsProtocol.CMD_WEARING or 0x8000 -> {
                applyWearUpdate(NordBudsParsers.parseWearingList(payload))
            }

            NordBudsProtocol.CMD_ANC_READ or 0x8000 -> {
                NordBudsParsers.parseAncPayload(payload, skipFirstByte = true)?.let { applyAncMessage(it) }
            }

            NordBudsProtocol.CMD_ANC_WRITE or 0x8000 -> {
                val status = payload.firstOrNull()?.toInt()?.and(0xFF) ?: 0
                if (status == 0x0E) {
                    setStatus("Coloque pelo menos um fone no ouvido para alterar o controle de ruído.")
                }
            }

            NordBudsProtocol.CMD_FEATURE_WRITE or 0x8000 -> {
                val status = payload.firstOrNull()?.toInt()?.and(0xFF) ?: 0
                when (status) {
                    0x01 -> setStatus("Este recurso não é suportado por este firmware dos fones.")
                    0x02 -> setStatus("Os fones recusaram a alteração neste momento.")
                }
            }

            NordBudsProtocol.CMD_FEATURES_READ or 0x8000 -> {
                applyFeaturesUpdate(NordBudsParsers.parseFeatureMap(payload, hasStatusPrefix = true))
            }

            NordBudsProtocol.CMD_BUDS_FEATURE_PUSH -> {
                applyFeaturesUpdate(NordBudsParsers.parseFeatureMap(payload, hasStatusPrefix = false))
            }

            NordBudsProtocol.CMD_GESTURES_READ or 0x8000 -> {
                val entries = NordBudsParsers.parseGestures(payload)
                if (entries.isNotEmpty()) {
                    _uiState.update { it.copy(gestureTable = entries, gesturesLoaded = true) }
                }
            }

            NordBudsProtocol.CMD_EQ_CURRENT or 0x8000 -> {
                NordBudsParsers.parseCurrentEq(payload, hasStatusPrefix = true)?.let { eqId ->
                    _uiState.update { state ->
                        state.copy(
                            currentEqId = eqId,
                            customPresets = state.customPresets.map { it.copy(selected = it.id == eqId) }
                        )
                    }
                }
            }

            NordBudsProtocol.CMD_BUDS_EQ_PUSH -> {
                NordBudsParsers.parseCurrentEq(payload, hasStatusPrefix = false)?.let { eqId ->
                    _uiState.update { state ->
                        state.copy(
                            currentEqId = eqId,
                            customPresets = state.customPresets.map { it.copy(selected = it.id == eqId) }
                        )
                    }
                }
            }

            NordBudsProtocol.CMD_EQ_CUSTOM_LIST or 0x8000 -> {
                val presets = NordBudsParsers.parseCustomEqList(payload, hasStatusPrefix = true)
                _uiState.update { it.copy(customPresets = presets) }
            }

            NordBudsProtocol.CMD_BUDS_CUSTOM_EQ_PUSH -> {
                val presets = NordBudsParsers.parseCustomEqList(payload, hasStatusPrefix = false)
                _uiState.update { it.copy(customPresets = presets) }
            }

            NordBudsProtocol.CMD_BASSWAVE_READ or 0x8000 -> {
                NordBudsParsers.parseBassWaveLevel(payload, hasStatusPrefix = true)?.let { lvl ->
                    _uiState.update { it.copy(bassWaveLevel = lvl) }
                }
            }

            NordBudsProtocol.CMD_BUDS_BASSWAVE_PUSH -> {
                NordBudsParsers.parseBassWaveLevel(payload, hasStatusPrefix = false)?.let { lvl ->
                    _uiState.update { it.copy(bassWaveLevel = lvl) }
                }
            }

            NordBudsProtocol.CMD_DUAL_DEVICES or 0x8000 -> {
                val devices = NordBudsParsers.parseDualDevices(payload, skipFirstByte = true)
                _uiState.update { it.copy(dualDevices = devices) }
            }

            NordBudsProtocol.CMD_CODEC_CURRENT or 0x8000 -> {
                val codec = NordBudsParsers.parseCodec(payload)
                _uiState.update { it.copy(activeCodec = codec) }
            }

            NordBudsProtocol.CMD_PERSONAL_ANC_CHECK or 0x8000 -> {
                if (payload.size >= 2 && payload[0].toInt() == 0) {
                    _uiState.update { it.copy(personalAncHasStored = payload[1].toInt() != 0) }
                }
            }

            NordBudsProtocol.CMD_PERSONAL_ANC_ACTION or 0x8000 -> {
                val status = payload.firstOrNull()?.toInt()?.and(0xFF) ?: 0
                if (status == 0x0F) {
                    _uiState.update { it.copy(personalAncStatus = PersonalAncStatus.DEVICE_BUSY) }
                }
            }

            NordBudsProtocol.CMD_PUSH_EVENT -> handlePushEvent(payload)
        }
    }

    private fun handlePushEvent(payload: ByteArray) {
        if (payload.isEmpty()) return
        when (payload[0].toInt() and 0xFF) {
            NordBudsProtocol.EVENT_BATTERY -> {
                val sub = payload.copyOfRange(1, payload.size)
                applyBatteryUpdate(NordBudsParsers.parseBatteryList(sub, hasStatusPrefix = false))
            }

            NordBudsProtocol.EVENT_WEARING -> {
                val sub = payload.copyOfRange(1, payload.size)
                applyWearUpdate(NordBudsParsers.parseWearingList(sub))
            }

            NordBudsProtocol.EVENT_ANC -> {
                NordBudsParsers.parseAncPayload(payload, skipFirstByte = true)?.let { applyAncMessage(it) }
            }

            NordBudsProtocol.EVENT_FIT_TEST -> {
                fitTimeoutJob?.cancel()
                val (left, right) = NordBudsParsers.parseFitTestPush(payload)
                _uiState.update {
                    it.copy(
                        fitTestRunning = false,
                        leftFitResult = left ?: it.leftFitResult,
                        rightFitResult = right ?: it.rightFitResult
                    )
                }
            }

            NordBudsProtocol.EVENT_GAME_MODE -> {
                if (payload.size >= 2) {
                    val on = (payload[1].toInt() and 0xFF) != 0
                    _uiState.update { it.copy(gameModeEnabled = on) }
                }
            }

            NordBudsProtocol.EVENT_DUAL_DEVICES -> {
                val devices = NordBudsParsers.parseDualDevices(payload, skipFirstByte = true)
                _uiState.update { it.copy(dualDevices = devices) }
            }

            NordBudsProtocol.EVENT_PERSONAL_ANC -> {
                personalAncTimeoutJob?.cancel()
                if (payload.size >= 2) {
                    val code = payload[1].toInt() and 0xFF
                    val parsed = PersonalAncStatus.fromPushCode(code)
                    _uiState.update {
                        it.copy(
                            personalAncStatus = parsed,
                            personalAncEnabled = code == 0,
                            personalAncHasStored = if (code == 0) true else it.personalAncHasStored
                        )
                    }
                }
            }
        }
    }

    private fun applyBatteryUpdate(parsed: Map<Int, Pair<Int?, Boolean>>) {
        if (parsed.isEmpty()) return
        _uiState.update { state ->
            state.copy(
                leftBud = parsed[1]?.let { (lvl, chg) ->
                    state.leftBud.copy(level = lvl ?: state.leftBud.level, charging = chg)
                } ?: state.leftBud,
                rightBud = parsed[2]?.let { (lvl, chg) ->
                    state.rightBud.copy(level = lvl ?: state.rightBud.level, charging = chg)
                } ?: state.rightBud,
                chargingCase = parsed[3]?.let { (lvl, chg) ->
                    state.chargingCase.copy(level = lvl ?: state.chargingCase.level, charging = chg)
                } ?: state.chargingCase
            )
        }
    }

    private fun applyWearUpdate(parsed: Map<Int, WearState>) {
        if (parsed.isEmpty()) return
        _uiState.update { state ->
            state.copy(
                leftBud = parsed[1]?.let { state.leftBud.copy(wearState = it) } ?: state.leftBud,
                rightBud = parsed[2]?.let { state.rightBud.copy(wearState = it) } ?: state.rightBud,
                chargingCase = parsed[3]?.let { state.chargingCase.copy(wearState = it) } ?: state.chargingCase
            )
        }
    }

    private fun applyAncMessage(msg: NordBudsParsers.AncMessage) {
        when (msg) {
            is NordBudsParsers.AncMessage.CurrentMode -> {
                prefs.lastAncMode = msg.mode
                _uiState.update { it.copy(ancMode = msg.mode) }
            }
            is NordBudsParsers.AncMessage.HoldCycle -> {
                _uiState.update { it.copy(ancHoldCycleMask = msg.mask and 0x07) }
            }
            is NordBudsParsers.AncMessage.SmartSubLevel -> {
                _uiState.update { it.copy(smartActiveLevel = msg.subMode) }
            }
        }
    }

    private fun applyFeaturesUpdate(features: Map<Int, Boolean>) {
        if (features.isEmpty()) return
        _uiState.update { state ->
            state.copy(
                wearDetectionEnabled = features[NordBudsProtocol.FEAT_WEAR_DETECTION] ?: state.wearDetectionEnabled,
                gameModeEnabled = features[NordBudsProtocol.FEAT_GAME_MODE] ?: state.gameModeEnabled,
                goldenSoundEnabled = features[NordBudsProtocol.FEAT_GOLDEN_SOUND] ?: state.goldenSoundEnabled,
                personalAncEnabled = features[NordBudsProtocol.FEAT_PERSONAL_ANC] ?: state.personalAncEnabled,
                dualConnectionEnabled = features[NordBudsProtocol.FEAT_DUAL_CONNECTION] ?: state.dualConnectionEnabled,
                hiResEnabled = features[NordBudsProtocol.FEAT_HIRES_AUDIO] ?: state.hiResEnabled,
                spatial3dEnabled = features[NordBudsProtocol.FEAT_SPATIAL_3D] ?: state.spatial3dEnabled,
                bassWaveEnabled = features[NordBudsProtocol.FEAT_BASSWAVE] ?: state.bassWaveEnabled
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        btManager.close()
    }
}
