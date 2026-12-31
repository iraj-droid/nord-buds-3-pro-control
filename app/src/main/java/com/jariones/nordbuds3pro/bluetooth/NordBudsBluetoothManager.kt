package com.jariones.nordbuds3pro.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import com.jariones.nordbuds3pro.protocol.NordBudsProtocol
import com.jariones.nordbuds3pro.protocol.OpoFrame
import com.jariones.nordbuds3pro.protocol.OpoFrameReassembler
import com.jariones.nordbuds3pro.protocol.toHex
import com.jariones.nordbuds3pro.ui.PairedBluetoothItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

/**
 * Classic Bluetooth RFCOMM/SPP transport implementing the OPOv1 link lifecycle
 * for OnePlus Nord Buds 3 Pro (064414).
 */
class NordBudsBluetoothManager(
    context: Context,
    private val onConnected: (deviceName: String, address: String) -> Unit,
    private val onDisconnected: (reason: String?) -> Unit,
    private val onFrameReceived: (OpoFrame) -> Unit,
    private val onPacketLogged: (direction: String, summary: String, hex: String) -> Unit
) {
    private val appContext = context.applicationContext
    private val bluetoothManager =
        appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter? get() = bluetoothManager?.adapter

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeMutex = Mutex()
    private val seqCounter = AtomicInteger(1)

    @Volatile
    private var socket: BluetoothSocket? = null

    @Volatile
    private var pendingSocket: BluetoothSocket? = null

    private var readerJob: Job? = null
    private var connectJob: Job? = null

    fun isBluetoothEnabled(): Boolean = adapter?.isEnabled == true

    fun isConnected(): Boolean = socket?.isConnected == true

    fun nextSeq(): Int {
        while (true) {
            val cur = seqCounter.get()
            val next = if (cur >= 0xBF) 1 else cur + 1
            if (seqCounter.compareAndSet(cur, next)) return cur
        }
    }

    @SuppressLint("MissingPermission")
    fun listPairedDevices(): List<PairedBluetoothItem> {
        val btAdapter = adapter ?: return emptyList()
        if (!btAdapter.isEnabled) return emptyList()
        val bonded = try {
            btAdapter.bondedDevices.orEmpty()
        } catch (_: SecurityException) {
            emptySet()
        }

        return bonded.map { dev ->
            val name = dev.name ?: dev.address
            val lower = name.lowercase()
            val likely = lower.contains("nord buds 3") ||
                lower.contains("oneplus") ||
                lower.contains("buds") ||
                lower.contains("enco") ||
                lower.contains("oppo")
            PairedBluetoothItem(
                name = name,
                address = dev.address,
                isLikelyNordBuds = likely
            )
        }.sortedWith(
            compareByDescending<PairedBluetoothItem> { it.name.lowercase().contains("nord buds 3 pro") }
                .thenByDescending { it.isLikelyNordBuds }
                .thenBy { it.name.lowercase() }
        )
    }

    @SuppressLint("MissingPermission")
    fun connect(address: String) {
        disconnect(silent = true)
        connectJob = scope.launch {
            val btAdapter = adapter
            if (btAdapter == null || !btAdapter.isEnabled) {
                onDisconnected("Bluetooth desativado neste aparelho.")
                return@launch
            }
            val device = try {
                btAdapter.getRemoteDevice(address)
            } catch (_: IllegalArgumentException) {
                onDisconnected("Endereço Bluetooth inválido.")
                return@launch
            }

            try {
                btAdapter.cancelDiscovery()
            } catch (_: SecurityException) {
                // Ignore if BLUETOOTH_SCAN not granted
            }

            val connectedSocket = openRfcommSocketWithFallback(device)
            if (connectedSocket == null || !isActive) {
                runCatching { connectedSocket?.close() }
                if (isActive) {
                    onDisconnected(
                        "Não foi possível abrir o canal OPOv1. Abra o estojo ou feche o HeyMelody antes de conectar."
                    )
                }
                return@launch
            }

            socket = connectedSocket
            val name = try {
                device.name ?: address
            } catch (_: SecurityException) {
                address
            }
            // Start reader BEFORE onConnected so initial 0x0500 requests are handled immediately
            startReaderLoop(connectedSocket)
            onConnected(name, address)
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun openRfcommSocketWithFallback(device: BluetoothDevice): BluetoothSocket? {
        val attempts: List<Pair<String, () -> BluetoothSocket?>> = listOf(
            "079A secure" to { device.createRfcommSocketToServiceRecord(NordBudsProtocol.UUID_PRIMARY) },
            "1107 secure" to { device.createRfcommSocketToServiceRecord(NordBudsProtocol.UUID_SECONDARY) },
            "079A insecure" to { device.createInsecureRfcommSocketToServiceRecord(NordBudsProtocol.UUID_PRIMARY) },
            "1107 insecure" to { device.createInsecureRfcommSocketToServiceRecord(NordBudsProtocol.UUID_SECONDARY) },
            "RFCOMM ch15" to { createChannelSocketByReflection(device, 15) }
        )

        for ((label, factory) in attempts) {
            if (!scope.isActive || connectJob?.isActive != true) return null
            val candidate = try {
                factory()
            } catch (_: Throwable) {
                null
            } ?: continue

            pendingSocket = candidate
            val watchdog = scope.launch {
                delay(12_000L)
                runCatching { candidate.close() }
            }

            val ok = try {
                candidate.connect()
                true
            } catch (_: IOException) {
                runCatching { candidate.close() }
                false
            } catch (_: SecurityException) {
                runCatching { candidate.close() }
                false
            } finally {
                watchdog.cancel()
                if (pendingSocket === candidate) {
                    pendingSocket = null
                }
            }

            if (ok && candidate.isConnected) {
                onPacketLogged("SYS", "RFCOMM conectado via $label", "")
                return candidate
            }
        }
        return null
    }

    private fun createChannelSocketByReflection(device: BluetoothDevice, channel: Int): BluetoothSocket? {
        return try {
            val method = device.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType)
            method.invoke(device, channel) as? BluetoothSocket
        } catch (_: Throwable) {
            null
        }
    }

    private fun startReaderLoop(activeSocket: BluetoothSocket) {
        readerJob?.cancel()
        readerJob = scope.launch {
            val reassembler = OpoFrameReassembler()
            val buf = ByteArray(1024)
            try {
                val input = activeSocket.inputStream
                while (isActive && activeSocket.isConnected) {
                    val n = input.read(buf)
                    if (n < 0) break
                    if (n == 0) continue
                    val frames = reassembler.feed(buf, n)
                    for (frame in frames) {
                        handleCriticalBudsRequests(frame)
                        onPacketLogged(
                            "RX",
                            NordBudsProtocol.describeCommand(frame.cmd),
                            frame.toHexString()
                        )
                        onFrameReceived(frame)
                    }
                }
            } catch (_: IOException) {
                // Socket closed or lid closed
            } finally {
                if (socket === activeSocket) {
                    runCatching { activeSocket.close() }
                    socket = null
                    onDisconnected("Conexão encerrada (estojo fechado ou fora de alcance).")
                }
            }
        }
    }

    /**
     * Nord Buds 3 Pro (064414) sends 0x0500 time requests immediately after connect
     * and drops the link in 3-5 seconds if unanswered.
     */
    private fun handleCriticalBudsRequests(frame: OpoFrame) {
        when (frame.cmd) {
            NordBudsProtocol.CMD_BUDS_TIME_REQ -> {
                sendRawAsync(NordBudsProtocol.buildTimeReply(frame.seq), "Time Sync Reply")
            }
            NordBudsProtocol.CMD_BUDS_APP_CHECK -> {
                sendRawAsync(NordBudsProtocol.buildAppCheckReply(frame.seq), "App Check Reply")
            }
            NordBudsProtocol.CMD_BUDS_CAPABILITIES_REQ -> {
                sendRawAsync(NordBudsProtocol.buildCapabilitiesReply(frame.seq), "Capabilities Reply")
            }
            NordBudsProtocol.CMD_BUDS_SPATIAL_REQ -> {
                sendRawAsync(NordBudsProtocol.buildSpatialModeReply(frame.seq), "Spatial Mode Reply")
            }
            NordBudsProtocol.CMD_PUSH_EVENT -> {
                val code = frame.payload.firstOrNull()?.toInt()?.and(0xFF)
                if (code == NordBudsProtocol.EVENT_CONNECTED_INFO) {
                    sendRawAsync(NordBudsProtocol.buildPushAckF2(frame.seq), "Push F2 Ack")
                } else if (code == NordBudsProtocol.EVENT_DIAGNOSTIC_JSON) {
                    sendRawAsync(NordBudsProtocol.buildPushAckF4(frame.seq), "Push F4 Ack")
                }
            }
        }
    }

    fun sendRawAsync(frame: ByteArray, label: String) {
        scope.launch {
            sendRaw(frame, label)
        }
    }

    suspend fun sendRaw(frame: ByteArray, label: String): Boolean = withContext(Dispatchers.IO) {
        val active = socket ?: return@withContext false
        if (!active.isConnected) return@withContext false
        writeMutex.withLock {
            try {
                active.outputStream.write(frame)
                active.outputStream.flush()
                onPacketLogged("TX", label, frame.toHex())
                delay(40)
                true
            } catch (_: IOException) {
                false
            }
        }
    }

    fun disconnect(silent: Boolean = false) {
        connectJob?.cancel()
        connectJob = null
        pendingSocket?.let { runCatching { it.close() } }
        pendingSocket = null
        readerJob?.cancel()
        readerJob = null
        val old = socket
        socket = null
        runCatching { old?.close() }
        if (!silent) {
            onDisconnected(null)
        }
    }

    fun close() {
        disconnect(silent = true)
        scope.cancel()
    }
}
