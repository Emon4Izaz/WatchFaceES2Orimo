package com.example.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import android.os.ParcelUuid
import com.example.protocol.SEFunctionId
import com.example.protocol.SEInstallCode
import com.example.protocol.SEInstallResult
import com.example.protocol.SEPrepareStatus
import com.example.protocol.SESettingResult
import com.example.protocol.SEWatchFaceItem
import com.example.protocol.SEWear
import com.example.protocol.ZhApricotTransport
import com.example.protocol.ZhApricotTransport.ControlFrame
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

enum class BleConnectionStage {
    DISCONNECTED,
    CONNECTING_GATT,
    DISCOVERING_SERVICES,
    SUBSCRIBING_NOTIFICATIONS,
    NEGOTIATING_MTU,
    READY,
    ERROR
}

enum class UploadPhase {
    IDLE,
    PREPARING,
    UPLOADING,
    VERIFYING_ON_WATCH,
    INSTALLED_SUCCESS,
    FAILED
}

data class ScannedBleDevice(
    val address: String,
    val name: String,
    val rssi: Int,
    val advertisesZhApricot: Boolean,
    val isLikelyOsw810: Boolean,
    val device: BluetoothDevice
)

data class UploadProgressState(
    val phase: UploadPhase = UploadPhase.IDLE,
    val dialId: String = "",
    val currentPiece: Int = 0,
    val totalPieces: Int = 0,
    val bytesSent: Int = 0,
    val totalBytes: Int = 0,
    val retransmits: Int = 0,
    val speedKbps: Float = 0f,
    val memorySize: Int? = null,
    val memorySurplus: Int? = null,
    val statusMessage: String = ""
) {
    val fraction: Float
        get() = if (totalBytes > 0) (bytesSent.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

enum class LogDirection { TX, RX, SYS, ERR }

data class ProtocolLogEntry(
    val id: Long,
    val timestamp: String,
    val direction: LogDirection,
    val channel: String,
    val summary: String,
    val hex: String = ""
)

data class BleUiState(
    val bluetoothEnabled: Boolean = false,
    val isScanning: Boolean = false,
    val showAllDevices: Boolean = false,
    val scannedDevices: List<ScannedBleDevice> = emptyList(),
    val connectionStage: BleConnectionStage = BleConnectionStage.DISCONNECTED,
    val connectedName: String? = null,
    val connectedAddress: String? = null,
    val rawMtu: Int = ZhApricotTransport.REQUESTED_GATT_MTU,
    val effectiveMtu: Int = ZhApricotTransport.DEFAULT_ATT_MTU,
    val subscribedCount: Int = 0,
    val lastError: String? = null,
    val uploadProgress: UploadProgressState = UploadProgressState(),
    val installedWatchFaces: List<SEWatchFaceItem> = emptyList(),
    val isLoadingWatchFaces: Boolean = false,
    val interPacketDelayMs: Long = 0L,
    val recoveryModeActive: Boolean = false,
    val recoveryStatus: String? = null
)

/**
 * Full real Android BLE GATT client implementing the ZH Apricot (ZH_SDK_20250904_V2.2.2)
 * protocol for oraimo Watch ES 2 (OSW-810).
 */
@SuppressLint("MissingPermission")
class Osw810BleManager(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val bluetoothManager: BluetoothManager? =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter?
        get() = bluetoothManager?.adapter

    private val _state = MutableStateFlow(
        BleUiState(bluetoothEnabled = bluetoothAdapter?.isEnabled == true)
    )
    val state: StateFlow<BleUiState> = _state.asStateFlow()

    private val _logs = MutableStateFlow<List<ProtocolLogEntry>>(emptyList())
    val logs: StateFlow<List<ProtocolLogEntry>> = _logs.asStateFlow()

    private var logCounter = 0L
    private val timeFmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    private var gatt: BluetoothGatt? = null
    private val charMap = ConcurrentHashMap<UUID, BluetoothGattCharacteristic>()

    // Serialized GATT operations (Android BLE only permits 1 in-flight op at a time)
    private val gattOpMutex = Mutex()
    private val commandMutex = Mutex()
    private var pendingWriteDeferred: CompletableDeferred<Int>? = null
    private var pendingDescriptorDeferred: CompletableDeferred<Int>? = null
    private var pendingMtuDeferred: CompletableDeferred<Int>? = null
    private var pendingDiscoverDeferred: CompletableDeferred<Int>? = null
    private var pendingConnectDeferred: CompletableDeferred<Boolean>? = null

    // Protocol channels for 6f02 and 6f04 control notifications
    private val cmdTxControlChannel = Channel<ControlFrame>(capacity = Channel.UNLIMITED)
    private val fileTxControlChannel = Channel<ControlFrame>(capacity = Channel.UNLIMITED)
    private val incomingProtoChannel = Channel<SEWear>(capacity = Channel.UNLIMITED)
    private val installResultChannel = Channel<SEInstallResult>(capacity = Channel.UNLIMITED)

    private val cmdRxReassembler = ZhApricotTransport.CommandRxReassembler()
    private val activityRxReassembler = ZhApricotTransport.CommandRxReassembler()

    private val discoveredDevices = LinkedHashMap<String, ScannedBleDevice>()
    private var scanJob: Job? = null
    private var activeUploadJob: Job? = null
    private var recoveryJob: Job? = null
    @Volatile
    private var recoveryTriggeredConnect = false

    fun refreshBluetoothState() {
        _state.update { it.copy(bluetoothEnabled = bluetoothAdapter?.isEnabled == true) }
    }

    fun setShowAllDevices(showAll: Boolean) {
        _state.update { it.copy(showAllDevices = showAll) }
        publishDiscoveredDevices()
    }

    fun setInterPacketDelayMs(delayMs: Long) {
        val clamped = delayMs.coerceIn(0L, 15L)
        _state.update { it.copy(interPacketDelayMs = clamped) }
        log(LogDirection.SYS, "CFG", "6f04 inter-packet delay set to ${clamped}ms")
    }

    fun clearLogs() {
        _logs.value = emptyList()
    }

    fun exportTraceText(): String {
        return _logs.value.joinToString("\n") { entry ->
            val hexPart = if (entry.hex.isNotEmpty()) " | ${entry.hex}" else ""
            "[${entry.timestamp}] ${entry.direction} ${entry.channel}: ${entry.summary}$hexPart"
        }
    }

    fun startScan() {
        val adapter = bluetoothAdapter
        if (adapter == null || !adapter.isEnabled) {
            _state.update { it.copy(bluetoothEnabled = false, lastError = "Bluetooth is turned off.") }
            log(LogDirection.ERR, "BLE", "Cannot scan: Bluetooth adapter unavailable or off")
            return
        }
        val scanner = adapter.bluetoothLeScanner
        if (scanner == null) {
            _state.update { it.copy(lastError = "BLE scanner unavailable on this device.") }
            log(LogDirection.ERR, "BLE", "BluetoothLeScanner is null")
            return
        }

        stopScan()
        discoveredDevices.clear()
        _state.update {
            it.copy(
                bluetoothEnabled = true,
                isScanning = true,
                scannedDevices = emptyList(),
                lastError = null
            )
        }
        log(LogDirection.SYS, "SCAN", "Scanning for oraimo Watch ES 2 (OSW-810 / 16186f00)…")

        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        try {
            scanner.startScan(null, settings, scanCallback)
            scanJob = scope.launch {
                delay(18_000L)
                stopScan()
            }
        } catch (t: Throwable) {
            _state.update { it.copy(isScanning = false, lastError = t.message ?: "Scan failed") }
            log(LogDirection.ERR, "SCAN", "Failed to start BLE scan: ${t.message}")
        }
    }

    fun stopScan() {
        scanJob?.cancel()
        scanJob = null
        try {
            bluetoothAdapter?.bluetoothLeScanner?.stopScan(scanCallback)
        } catch (_: Throwable) {
        }
        if (_state.value.isScanning) {
            _state.update { it.copy(isScanning = false) }
            log(LogDirection.SYS, "SCAN", "BLE scan stopped (${discoveredDevices.size} devices seen)")
        }
    }

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device ?: return
            val address = device.address ?: return
            val rawName = result.scanRecord?.deviceName ?: device.name ?: "Unnamed BLE"
            val uuids = result.scanRecord?.serviceUuids.orEmpty()
            val hasService = uuids.any { it == ParcelUuid(ZhApricotTransport.SERVICE_UUID) }
            val lower = rawName.lowercase(Locale.US)
            val isLikely = hasService ||
                lower.contains("oraimo") ||
                lower.contains("osw-810") ||
                lower.contains("osw810") ||
                lower.contains("watch es") ||
                lower.contains("es 2")

            discoveredDevices[address] = ScannedBleDevice(
                address = address,
                name = rawName,
                rssi = result.rssi,
                advertisesZhApricot = hasService,
                isLikelyOsw810 = isLikely,
                device = device
            )
            publishDiscoveredDevices()

            // If Emergency Bootloop Recovery is armed, immediately grab the OSW-810 during its boot BLE window!
            if (_state.value.recoveryModeActive && isLikely && !recoveryTriggeredConnect) {
                recoveryTriggeredConnect = true
                val found = discoveredDevices[address] ?: return
                scope.launch { executeEmergencyRecoveryConnect(found) }
            }
        }

        override fun onScanFailed(errorCode: Int) {
            _state.update {
                it.copy(isScanning = false, lastError = "BLE scan failed (code $errorCode)")
            }
            log(LogDirection.ERR, "SCAN", "ScanCallback failed with errorCode=$errorCode")
        }
    }

    private fun publishDiscoveredDevices() {
        val showAll = _state.value.showAllDevices
        val filtered = discoveredDevices.values
            .filter { showAll || it.isLikelyOsw810 }
            .sortedWith(
                compareByDescending<ScannedBleDevice> { it.advertisesZhApricot }
                    .thenByDescending { it.isLikelyOsw810 }
                    .thenByDescending { it.rssi }
            )
        _state.update { it.copy(scannedDevices = filtered) }
    }

    fun connect(target: ScannedBleDevice) {
        stopScan()
        disconnect()

        scope.launch {
            try {
                _state.update {
                    it.copy(
                        connectionStage = BleConnectionStage.CONNECTING_GATT,
                        connectedName = target.name,
                        connectedAddress = target.address,
                        subscribedCount = 0,
                        lastError = null
                    )
                }
                log(LogDirection.SYS, "GATT", "Connecting to ${target.name} (${target.address})…")

                val connectWait = CompletableDeferred<Boolean>()
                pendingConnectDeferred = connectWait

                gatt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    target.device.connectGatt(
                        context,
                        false,
                        gattCallback,
                        BluetoothDevice.TRANSPORT_LE
                    )
                } else {
                    target.device.connectGatt(context, false, gattCallback)
                }

                val connected = withTimeoutOrNull(15_000L) { connectWait.await() } == true
                if (!connected) {
                    throw IllegalStateException("Timed out connecting GATT to ${target.name}")
                }

                // Request Android ATT MTU = 247 so large packets can travel immediately
                requestAndroidGattMtu(ZhApricotTransport.REQUESTED_GATT_MTU)

                // Step 1: Discover services
                _state.update { it.copy(connectionStage = BleConnectionStage.DISCOVERING_SERVICES) }
                log(LogDirection.SYS, "GATT", "Discovering service 16186f00…")
                val discoverWait = CompletableDeferred<Int>()
                pendingDiscoverDeferred = discoverWait
                if (gatt?.discoverServices() != true) {
                    throw IllegalStateException("discoverServices() returned false")
                }
                val discoverStatus = withTimeout(12_000L) { discoverWait.await() }
                if (discoverStatus != BluetoothGatt.GATT_SUCCESS) {
                    throw IllegalStateException("Service discovery failed (status=$discoverStatus)")
                }

                val service = gatt?.getService(ZhApricotTransport.SERVICE_UUID)
                    ?: throw IllegalStateException("ZH Apricot service 16186f00 not found on device")

                charMap.clear()
                for (uuid in ZhApricotTransport.ALL_NOTIFY_CHARS) {
                    service.getCharacteristic(uuid)?.let { charMap[uuid] = it }
                }

                if (!charMap.containsKey(ZhApricotTransport.CHAR_CMD_RX_6F01) ||
                    !charMap.containsKey(ZhApricotTransport.CHAR_CMD_TX_6F02) ||
                    !charMap.containsKey(ZhApricotTransport.CHAR_FILE_TX_6F04)
                ) {
                    throw IllegalStateException("Required characteristics 6f01/6f02/6f04 missing")
                }

                // Step 2: Sequentially enable notifications on ALL 5 characteristics (6f01..6f05)
                _state.update { it.copy(connectionStage = BleConnectionStage.SUBSCRIBING_NOTIFICATIONS) }
                var enabled = 0
                for (uuid in ZhApricotTransport.ALL_NOTIFY_CHARS) {
                    val ch = charMap[uuid] ?: continue
                    enableCharacteristicNotification(ch)
                    enabled++
                    _state.update { it.copy(subscribedCount = enabled) }
                }
                log(LogDirection.SYS, "CCCD", "Enabled notifications sequentially on $enabled/5 characteristics (6f01..6f05)")

                // Step 3: ZH Apricot MTU Negotiation (6f02 -> 6f01)
                _state.update { it.copy(connectionStage = BleConnectionStage.NEGOTIATING_MTU) }
                val mtuReply = sendProtobufCommand(
                    SEWear.mtuRequestAndroid(),
                    expectedResponseId = SEFunctionId.MTU_REQUEST_CHANGE,
                    timeoutMs = 8_000L
                )
                val rawMtu = mtuReply.changeMtu ?: ZhApricotTransport.REQUESTED_GATT_MTU
                val effMtu = ZhApricotTransport.effectiveMtu(rawMtu)
                if (rawMtu != ZhApricotTransport.REQUESTED_GATT_MTU && rawMtu >= 23) {
                    requestAndroidGattMtu(rawMtu)
                }

                _state.update {
                    it.copy(
                        connectionStage = BleConnectionStage.READY,
                        rawMtu = rawMtu,
                        effectiveMtu = effMtu,
                        lastError = null
                    )
                }
                log(
                    LogDirection.SYS,
                    "MTU",
                    "Negotiated rawMtu=$rawMtu -> effective ATT payload MTU=$effMtu bytes (cmdMax=${effMtu - 2}, pieceSize=${
                        ZhApricotTransport.TransferGeometry.calculate(effMtu, 1).bytesPerPiece
                    })"
                )

                // Automatically fetch installed watch faces once ready
                refreshWatchFaceList()
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                log(LogDirection.ERR, "CONN", "Connection handshake failed: ${t.message}")
                _state.update {
                    it.copy(
                        connectionStage = BleConnectionStage.ERROR,
                        lastError = t.message ?: "Connection failed"
                    )
                }
                closeGattInternal()
            }
        }
    }

    fun disconnect() {
        stopBootloopRecovery()
        activeUploadJob?.cancel()
        activeUploadJob = null
        closeGattInternal()
        _state.update {
            it.copy(
                connectionStage = BleConnectionStage.DISCONNECTED,
                connectedName = null,
                connectedAddress = null,
                subscribedCount = 0,
                installedWatchFaces = emptyList(),
                uploadProgress = UploadProgressState()
            )
        }
        log(LogDirection.SYS, "GATT", "Disconnected")
    }

    /**
     * Emergency Bootloop Recovery:
     * Aggressively scans for a bootlooping OSW-810; the instant it appears during its brief boot
     * BLE window (or if already connected), switches active dial to a built-in stock watch face
     * (id=81) and deletes the custom photo dial IDs (id=82).
     */
    fun startBootloopRecovery() {
        if (_state.value.connectionStage == BleConnectionStage.READY) {
            scope.launch { runRecoveryCommandsOnReadyWatch() }
            return
        }
        recoveryTriggeredConnect = false
        _state.update {
            it.copy(
                recoveryModeActive = true,
                recoveryStatus = "Scanning aggressively for bootlooping OSW-810… Keep watch near phone (try holding crown 12s or placing on charger)."
            )
        }
        log(LogDirection.SYS, "RECOVER", "Armed Emergency Bootloop Recovery scanner")
        startScan()
    }

    fun stopBootloopRecovery() {
        recoveryJob?.cancel()
        recoveryJob = null
        recoveryTriggeredConnect = false
        if (_state.value.recoveryModeActive) {
            _state.update { it.copy(recoveryModeActive = false, recoveryStatus = null) }
            stopScan()
        }
    }

    private suspend fun executeEmergencyRecoveryConnect(target: ScannedBleDevice) {
        stopScan()
        _state.update {
            it.copy(recoveryStatus = "Caught ${target.name}! Connecting GATT to purge bad dial…")
        }
        log(LogDirection.SYS, "RECOVER", "Caught ${target.name} (${target.address}) — connecting immediately")
        connect(target)
        // Wait up to 12s for READY, then run recovery commands
        val deadline = System.currentTimeMillis() + 12_000L
        while (System.currentTimeMillis() < deadline && _state.value.recoveryModeActive) {
            if (_state.value.connectionStage == BleConnectionStage.READY) {
                runRecoveryCommandsOnReadyWatch()
                return
            }
            if (_state.value.connectionStage == BleConnectionStage.ERROR) {
                break
            }
            delay(150L)
        }
        if (_state.value.recoveryModeActive) {
            recoveryTriggeredConnect = false
            _state.update {
                it.copy(recoveryStatus = "Watch rebooted before handshake finished — re-arming scan automatically…")
            }
            startScan()
        }
    }

    private suspend fun runRecoveryCommandsOnReadyWatch() {
        try {
            _state.update {
                it.copy(recoveryStatus = "Connected! Switching to built-in stock dial & removing custom dials…")
            }
            // 1. Fetch dial list and pick first non-removable stock dial
            val listReply = runCatching {
                sendProtobufCommand(
                    SEWear.getWatchFaceList(),
                    expectedResponseId = SEFunctionId.GET_WATCH_FACE_LIST,
                    timeoutMs = 5_000L
                )
            }.getOrNull()
            val items = listReply?.watchFace?.watchFaceList.orEmpty()
            val stockDial = items.firstOrNull { it.isRemove != true && !it.isCurrent }
                ?: items.firstOrNull { it.isRemove != true }

            if (stockDial != null) {
                log(LogDirection.SYS, "RECOVER", "Activating stock dial ${stockDial.id} (SEWear id=81)")
                runCatching {
                    sendProtobufCommand(
                        SEWear.setWatchFace(stockDial.id),
                        expectedResponseId = SEFunctionId.SET_WATCH_FACE,
                        timeoutMs = 5_000L
                    )
                }
            }

            // 2. Remove both official custom photo dial slots
            val targetsToRemove = (items.filter { it.isRemove == true }.map { it.id } +
                listOf(ZhApricotTransport.DIAL_ID_TOP_RIGHT, ZhApricotTransport.DIAL_ID_BOTTOM_LEFT)).distinct()
            for (dialId in targetsToRemove) {
                log(LogDirection.SYS, "RECOVER", "Removing custom dial $dialId (SEWear id=82)")
                runCatching {
                    sendProtobufCommand(
                        SEWear.removeWatchFace(dialId),
                        expectedResponseId = SEFunctionId.REMOVE_WATCH_FACE,
                        timeoutMs = 4_000L
                    )
                }
            }

            _state.update {
                it.copy(
                    recoveryModeActive = false,
                    recoveryStatus = "Recovery commands sent! Watch switched back to stock dial."
                )
            }
            refreshWatchFaceList()
        } catch (t: Throwable) {
            log(LogDirection.ERR, "RECOVER", "Recovery command error: ${t.message}")
            _state.update {
                it.copy(recoveryStatus = "Recovery attempt interrupted: ${t.message}")
            }
        }
    }

    fun cancelUpload() {
        activeUploadJob?.cancel()
        activeUploadJob = null
        _state.update {
            it.copy(
                uploadProgress = it.uploadProgress.copy(
                    phase = UploadPhase.FAILED,
                    statusMessage = "Upload cancelled by user."
                )
            )
        }
        log(LogDirection.SYS, "6f04", "Watch face upload cancelled")
    }

    fun refreshWatchFaceList() {
        if (_state.value.connectionStage != BleConnectionStage.READY) return
        scope.launch {
            _state.update { it.copy(isLoadingWatchFaces = true) }
            try {
                val reply = sendProtobufCommand(
                    SEWear.getWatchFaceList(),
                    expectedResponseId = SEFunctionId.GET_WATCH_FACE_LIST,
                    timeoutMs = 8_000L
                )
                val items = reply.watchFace?.watchFaceList.orEmpty()
                _state.update {
                    it.copy(installedWatchFaces = items, isLoadingWatchFaces = false)
                }
                log(LogDirection.SYS, "DIAL", "Loaded ${items.size} watch faces from OSW-810")
            } catch (t: Throwable) {
                _state.update { it.copy(isLoadingWatchFaces = false) }
                log(LogDirection.ERR, "DIAL", "GET_WATCH_FACE_LIST failed: ${t.message}")
            }
        }
    }

    fun setActiveWatchFace(dialId: String) {
        if (_state.value.connectionStage != BleConnectionStage.READY) return
        scope.launch {
            try {
                val reply = sendProtobufCommand(
                    SEWear.setWatchFace(dialId),
                    expectedResponseId = SEFunctionId.SET_WATCH_FACE,
                    timeoutMs = 8_000L
                )
                val res = reply.watchFace?.settingResult
                log(LogDirection.SYS, "DIAL", "SET_WATCH_FACE($dialId) -> $res")
                if (res == SESettingResult.SUCCESS || res == SESettingResult.USED_NOW) {
                    refreshWatchFaceList()
                }
            } catch (t: Throwable) {
                log(LogDirection.ERR, "DIAL", "SET_WATCH_FACE failed: ${t.message}")
            }
        }
    }

    fun removeWatchFace(dialId: String) {
        if (_state.value.connectionStage != BleConnectionStage.READY) return
        scope.launch {
            try {
                val reply = sendProtobufCommand(
                    SEWear.removeWatchFace(dialId),
                    expectedResponseId = SEFunctionId.REMOVE_WATCH_FACE,
                    timeoutMs = 8_000L
                )
                val res = reply.watchFace?.settingResult
                log(LogDirection.SYS, "DIAL", "REMOVE_WATCH_FACE($dialId) -> $res")
                refreshWatchFaceList()
            } catch (t: Throwable) {
                log(LogDirection.ERR, "DIAL", "REMOVE_WATCH_FACE failed: ${t.message}")
            }
        }
    }

    /**
     * Execute full OSW-810 custom watchface upload handshake:
     * 1. SEWear PREPARE_INSTALL_WATCH_FACE (id=83) on 6f02 -> check prepare_status == READY(0)
     * 2. Wrap raw .bin into 26-byte CRC-32 envelope (type=0x10)
     * 3. Piece-by-piece transfer on 6f04 (Start -> READY -> burst 1..M -> NACK retransmit -> ACK)
     * 4. Wait up to 30s on 6f01 for unsolicited SEWear id=84 install_result (code == 2)
     */
    fun uploadWatchFace(dialId: String, rawBin: ByteArray, targetFileSize: Int = rawBin.size) {
        if (_state.value.connectionStage != BleConnectionStage.READY) {
            _state.update {
                it.copy(
                    uploadProgress = UploadProgressState(
                        phase = UploadPhase.FAILED,
                        dialId = dialId,
                        statusMessage = "Connect to your oraimo Watch ES 2 first."
                    )
                )
            }
            return
        }

        // Auto-detect uncompressed targetFileSize for 0xAFAFAF02 LZO containers when caller passed rawBin.size
        val effectiveTargetSize = if (
            targetFileSize == rawBin.size &&
            rawBin.size >= 8 &&
            rawBin[0] == 0xAF.toByte() &&
            rawBin[1] == 0xAF.toByte() &&
            rawBin[2] == 0xAF.toByte() &&
            rawBin[3] == 0x02.toByte()
        ) {
            val lzoRawLen = ZhApricotTransport.readU32Le(rawBin, 4).toInt()
            if (lzoRawLen > 0) lzoRawLen else rawBin.size
        } else {
            targetFileSize
        }

        activeUploadJob?.cancel()
        activeUploadJob = scope.launch {
            val effMtu = _state.value.effectiveMtu
            val framedFile = ZhApricotTransport.wrapLargeFileEnvelope(
                rawFileBytes = rawBin,
                fileType = ZhApricotTransport.FILE_TYPE_WATCH_FACE
            )
            val geometry = ZhApricotTransport.TransferGeometry.calculate(effMtu, framedFile.size)

            _state.update {
                it.copy(
                    uploadProgress = UploadProgressState(
                        phase = UploadPhase.PREPARING,
                        dialId = dialId,
                        totalPieces = geometry.totalPieces,
                        totalBytes = framedFile.size,
                        statusMessage = "Sending PREPARE_INSTALL_WATCH_FACE (id=$dialId, transfer=${rawBin.size}B, target=${effectiveTargetSize}B)…"
                    )
                )
            }

            try {
                // Drain stale install results or 6f04 control frames
                while (fileTxControlChannel.tryReceive().isSuccess) Unit
                while (installResultChannel.tryReceive().isSuccess) Unit

                // Step 3: Prepare Watchface (6f02 -> 6f01)
                val prepReply = sendProtobufCommand(
                    SEWear.prepareInstallWatchFace(
                        dialId = dialId,
                        rawBinSize = effectiveTargetSize,
                        isReplaceable = true,
                        transferFileSize = rawBin.size
                    ),
                    expectedResponseId = SEFunctionId.PREPARE_INSTALL_WATCH_FACE,
                    timeoutMs = 10_000L
                )

                val resultInfo = prepReply.watchFace?.resultInfo
                    ?: throw IllegalStateException("Watch returned empty prepare_result_info")

                _state.update {
                    it.copy(
                        uploadProgress = it.uploadProgress.copy(
                            memorySize = resultInfo.memorySize,
                            memorySurplus = resultInfo.memorySurplus
                        )
                    )
                }

                if (resultInfo.prepareStatus != SEPrepareStatus.READY) {
                    throw IllegalStateException(
                        "Watch rejected prepare: ${resultInfo.prepareStatus.label} " +
                            "(code=${resultInfo.prepareStatus.value})"
                    )
                }

                log(
                    LogDirection.SYS,
                    "6f04",
                    "Watch READY (surplus=${resultInfo.memorySurplus ?: "?"}B). " +
                        "Framed=${framedFile.size}B -> ${geometry.totalPieces} pieces " +
                        "(${geometry.bytesPerPiece}B/piece, ${geometry.packetsPerPiece} pkts/piece @ MTU $effMtu)"
                )

                // Step 4: Piece-by-piece upload on 6f04
                val char6f04 = charMap[ZhApricotTransport.CHAR_FILE_TX_6F04]
                    ?: throw IllegalStateException("Characteristic 6f04 missing")

                val startTimeMs = System.currentTimeMillis()
                var bytesSentTotal = 0
                var retransmitCount = 0
                val interPktDelay = _state.value.interPacketDelayMs

                _state.update {
                    it.copy(
                        uploadProgress = it.uploadProgress.copy(
                            phase = UploadPhase.UPLOADING,
                            statusMessage = "Streaming watch face over 6f04…"
                        )
                    )
                }

                for (pieceIdx in 1..geometry.totalPieces) {
                    val piecePackets = ZhApricotTransport.buildFilePiecePackets(
                        framedFile = framedFile,
                        pieceIdx = pieceIdx,
                        geometry = geometry
                    )
                    val pktsInPiece = piecePackets.size

                    // 4a. Write Start frame to 6f04
                    val startFrame = ControlFrame.Start(pktsInPiece)
                    writeCharacteristicSerialized(char6f04, startFrame.toBytes(), expectResponse = true)
                    log(
                        LogDirection.TX,
                        "6f04",
                        "Piece $pieceIdx/${geometry.totalPieces} ${startFrame.label()}",
                        ZhApricotTransport.formatHex(startFrame.toBytes())
                    )

                    // 4b. Wait for READY (00 00 01 01 00 00) on 6f04
                    val readyFrame = withTimeout(ZhApricotTransport.PIECE_TIMEOUT_MS) {
                        waitFor6f04Ready()
                    }
                    if (readyFrame != ControlFrame.Ready) {
                        throw IllegalStateException("Expected READY on 6f04 for piece $pieceIdx, got $readyFrame")
                    }

                    // 4c. Burst packets 1..pktsInPiece
                    for (pkt in piecePackets) {
                        writeCharacteristicSerialized(char6f04, pkt, expectResponse = false)
                        if (interPktDelay > 0L) delay(interPktDelay)
                    }

                    // 4d. Wait for ACK (or handle NACK retransmits) within 20s piece timeout
                    withTimeout(ZhApricotTransport.PIECE_TIMEOUT_MS) {
                        while (true) {
                            when (val ctrl = fileTxControlChannel.receive()) {
                                ControlFrame.Ack -> break
                                is ControlFrame.Nack -> {
                                    retransmitCount++
                                    val missingIdx = ctrl.missingPacketIndex
                                    log(
                                        LogDirection.RX,
                                        "6f04",
                                        "Piece $pieceIdx NACK -> retransmitting pkt #$missingIdx"
                                    )
                                    val pktToResend = piecePackets.getOrNull(missingIdx - 1)
                                        ?: throw IllegalStateException(
                                            "Invalid NACK packet index $missingIdx (piece has $pktsInPiece pkts)"
                                        )
                                    writeCharacteristicSerialized(char6f04, pktToResend, expectResponse = false)
                                }
                                else -> {
                                    log(LogDirection.RX, "6f04", "Ignored control during piece $pieceIdx: ${ctrl.label()}")
                                }
                            }
                        }
                    }

                    val piecePayloadBytes = if (pieceIdx < geometry.totalPieces) {
                        geometry.bytesPerPiece
                    } else {
                        framedFile.size - (pieceIdx - 1) * geometry.bytesPerPiece
                    }
                    bytesSentTotal += piecePayloadBytes
                    val elapsedSec = ((System.currentTimeMillis() - startTimeMs).coerceAtLeast(1L)) / 1000f
                    val kbps = (bytesSentTotal / 1024f) / elapsedSec

                    _state.update {
                        it.copy(
                            uploadProgress = it.uploadProgress.copy(
                                currentPiece = pieceIdx,
                                bytesSent = bytesSentTotal,
                                retransmits = retransmitCount,
                                speedKbps = kbps,
                                statusMessage = "Piece $pieceIdx / ${geometry.totalPieces} · ${String.format(Locale.US, "%.1f", kbps)} KB/s"
                            )
                        )
                    }
                }

                // Step 5: Wait up to 30s for unsolicited SEWear id=84 install_result on 6f01
                _state.update {
                    it.copy(
                        uploadProgress = it.uploadProgress.copy(
                            phase = UploadPhase.VERIFYING_ON_WATCH,
                            statusMessage = "Final ACK received. Waiting for watch verification (id=84)…"
                        )
                    )
                }
                log(LogDirection.SYS, "6f01", "All ${geometry.totalPieces} pieces ACKed. Waiting up to 30s for SEWear id=84…")

                val installResult = withTimeoutOrNull(ZhApricotTransport.INSTALL_RESULT_TIMEOUT_MS) {
                    installResultChannel.receive()
                } ?: throw IllegalStateException("Timed out waiting for install_result (id=84) from watch")

                if (installResult.code == SEInstallCode.INSTALL_SUCCESS) {
                    _state.update {
                        it.copy(
                            uploadProgress = it.uploadProgress.copy(
                                phase = UploadPhase.INSTALLED_SUCCESS,
                                statusMessage = "Verified, installed, and applied on OSW-810!"
                            )
                        )
                    }
                    log(LogDirection.SYS, "DONE", "Watch face ${installResult.id} INSTALL_SUCCESS (code=2)")
                    refreshWatchFaceList()
                } else {
                    throw IllegalStateException(
                        "Watch reported ${installResult.code.label} (code=${installResult.code.value})"
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                log(LogDirection.ERR, "UPLOAD", "Upload failed: ${t.message}")
                _state.update {
                    it.copy(
                        uploadProgress = it.uploadProgress.copy(
                            phase = UploadPhase.FAILED,
                            statusMessage = t.message ?: "Upload failed"
                        )
                    )
                }
            }
        }
    }

    private suspend fun waitFor6f04Ready(): ControlFrame {
        while (true) {
            val frame = fileTxControlChannel.receive()
            if (frame == ControlFrame.Ready) return frame
            log(LogDirection.RX, "6f04", "Waiting for READY, got ${frame.label()}")
        }
    }

    private suspend fun sendProtobufCommand(
        message: SEWear,
        expectedResponseId: Int,
        timeoutMs: Long = 8_000L
    ): SEWear = commandMutex.withLock {
        val char6f02 = charMap[ZhApricotTransport.CHAR_CMD_TX_6F02]
            ?: throw IllegalStateException("Characteristic 6f02 not available")

        val protoBytes = message.toByteArray()
        val effMtu = _state.value.effectiveMtu
        val packets = ZhApricotTransport.splitCommandPackets(protoBytes, effMtu)

        while (cmdTxControlChannel.tryReceive().isSuccess) Unit
        while (incomingProtoChannel.tryReceive().isSuccess) Unit

        log(
            LogDirection.TX,
            "6f02",
            "${message.summary()} (${protoBytes.size}B, ${packets.size} pkts)",
            ZhApricotTransport.formatHex(protoBytes)
        )

        // Start handshake with BUSY retry handling
        var attempts = 0
        while (true) {
            attempts++
            val start = ControlFrame.Start(packets.size)
            writeCharacteristicSerialized(char6f02, start.toBytes(), expectResponse = true)

            val readyOrBusy = withTimeout(timeoutMs) { cmdTxControlChannel.receive() }
            when (readyOrBusy) {
                ControlFrame.Ready -> break
                ControlFrame.Busy -> {
                    log(LogDirection.RX, "6f02", "Watch BUSY — waiting 3000ms (attempt $attempts)")
                    if (attempts >= 3) throw IllegalStateException("Watch stayed BUSY on 6f02")
                    delay(ZhApricotTransport.BUSY_BACKOFF_MS)
                }
                ControlFrame.Idle -> {
                    // Wait for READY following IDLE
                    val next = withTimeout(timeoutMs) { cmdTxControlChannel.receive() }
                    if (next == ControlFrame.Ready) break
                }
                else -> throw IllegalStateException("Unexpected 6f02 response to Start: $readyOrBusy")
            }
        }

        // Burst command packets 1..N
        for (pkt in packets) {
            writeCharacteristicSerialized(char6f02, pkt, expectResponse = false)
        }

        // Wait for ACK on 6f02 (handle NACK retransmits)
        withTimeout(timeoutMs) {
            while (true) {
                when (val ctrl = cmdTxControlChannel.receive()) {
                    ControlFrame.Ack -> break
                    is ControlFrame.Nack -> {
                        val idx = ctrl.missingPacketIndex
                        log(LogDirection.RX, "6f02", "NACK pkt #$idx — retransmitting")
                        val resend = packets.getOrNull(idx - 1)
                            ?: throw IllegalStateException("Invalid 6f02 NACK index $idx")
                        writeCharacteristicSerialized(char6f02, resend, expectResponse = false)
                    }
                    else -> Unit
                }
            }
        }

        // Await matching SEWear protobuf reply on 6f01
        return withTimeout(timeoutMs) {
            while (true) {
                val reply = incomingProtoChannel.receive()
                if (reply.id == expectedResponseId) return@withTimeout reply
            }
            @Suppress("UNREACHABLE_CODE")
            error("unreachable")
        }
    }

    private suspend fun requestAndroidGattMtu(targetMtu: Int) {
        gattOpMutex.withLock {
            val g = gatt ?: return
            val wait = CompletableDeferred<Int>()
            pendingMtuDeferred = wait
            if (g.requestMtu(targetMtu)) {
                val negotiated = withTimeoutOrNull(4_000L) { wait.await() }
                if (negotiated != null) {
                    log(LogDirection.SYS, "ATT", "Android GATT MTU callback: $negotiated")
                }
            }
            pendingMtuDeferred = null
        }
    }

    private suspend fun enableCharacteristicNotification(ch: BluetoothGattCharacteristic) {
        gattOpMutex.withLock {
            val g = gatt ?: throw IllegalStateException("GATT closed")
            g.setCharacteristicNotification(ch, true)
            val cccd = ch.getDescriptor(ZhApricotTransport.CCCD_UUID)
                ?: throw IllegalStateException("CCCD 2902 missing on ${ZhApricotTransport.shortUuid(ch.uuid)}")

            val wait = CompletableDeferred<Int>()
            pendingDescriptorDeferred = wait

            val initiated = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                g.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) ==
                    android.bluetooth.BluetoothStatusCodes.SUCCESS
            } else {
                @Suppress("DEPRECATION")
                cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                @Suppress("DEPRECATION")
                g.writeDescriptor(cccd)
            }
            if (!initiated) {
                pendingDescriptorDeferred = null
                throw IllegalStateException("writeDescriptor failed for ${ZhApricotTransport.shortUuid(ch.uuid)}")
            }
            val status = withTimeout(5_000L) { wait.await() }
            pendingDescriptorDeferred = null
            if (status != BluetoothGatt.GATT_SUCCESS) {
                throw IllegalStateException("CCCD write failed (status=$status) on ${ZhApricotTransport.shortUuid(ch.uuid)}")
            }
            log(LogDirection.TX, ZhApricotTransport.shortUuid(ch.uuid), "CCCD notifications enabled (01 00)")
        }
    }

    private suspend fun writeCharacteristicSerialized(
        ch: BluetoothGattCharacteristic,
        payload: ByteArray,
        expectResponse: Boolean
    ) {
        gattOpMutex.withLock {
            val g = gatt ?: throw IllegalStateException("GATT disconnected")
            val writeType = if (expectResponse &&
                (ch.properties and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0
            ) {
                BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            } else if ((ch.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0) {
                BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
            } else {
                BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            }

            val wait = CompletableDeferred<Int>()
            pendingWriteDeferred = wait

            val started = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                g.writeCharacteristic(ch, payload, writeType) ==
                    android.bluetooth.BluetoothStatusCodes.SUCCESS
            } else {
                @Suppress("DEPRECATION")
                ch.writeType = writeType
                @Suppress("DEPRECATION")
                ch.value = payload
                @Suppress("DEPRECATION")
                g.writeCharacteristic(ch)
            }

            if (!started) {
                pendingWriteDeferred = null
                throw IllegalStateException("writeCharacteristic failed on ${ZhApricotTransport.shortUuid(ch.uuid)}")
            }

            val status = withTimeout(5_000L) { wait.await() }
            pendingWriteDeferred = null
            if (status != BluetoothGatt.GATT_SUCCESS) {
                throw IllegalStateException(
                    "GATT write error status=$status on ${ZhApricotTransport.shortUuid(ch.uuid)}"
                )
            }
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                pendingConnectDeferred?.complete(true)
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                pendingConnectDeferred?.complete(false)
                log(LogDirection.SYS, "GATT", "Disconnected (status=$status)")
                _state.update {
                    it.copy(
                        connectionStage = BleConnectionStage.DISCONNECTED,
                        connectedName = null,
                        connectedAddress = null,
                        subscribedCount = 0
                    )
                }
                closeGattInternal()
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            pendingDiscoverDeferred?.complete(status)
        }

        override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
            pendingMtuDeferred?.complete(mtu)
        }

        override fun onDescriptorWrite(
            gatt: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int
        ) {
            pendingDescriptorDeferred?.complete(status)
        }

        override fun onCharacteristicWrite(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) {
            pendingWriteDeferred?.complete(status)
        }

        @Deprecated("Deprecated on API 33+")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic
        ) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                @Suppress("DEPRECATION")
                val bytes = characteristic.value ?: return
                handleCharacteristicNotify(characteristic.uuid, bytes.copyOf())
            }
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            handleCharacteristicNotify(characteristic.uuid, value.copyOf())
        }
    }

    private fun handleCharacteristicNotify(uuid: UUID, data: ByteArray) {
        when (uuid) {
            ZhApricotTransport.CHAR_CMD_TX_6F02 -> {
                val ctrl = ControlFrame.parse(data)
                if (ctrl != null) {
                    log(LogDirection.RX, "6f02", ctrl.label(), ZhApricotTransport.formatHex(data))
                    cmdTxControlChannel.trySend(ctrl)
                } else {
                    log(LogDirection.RX, "6f02", "Raw (${data.size}B)", ZhApricotTransport.formatHex(data))
                }
            }

            ZhApricotTransport.CHAR_FILE_TX_6F04 -> {
                val ctrl = ControlFrame.parse(data)
                if (ctrl != null) {
                    if (ctrl != ControlFrame.Ready && ctrl != ControlFrame.Ack) {
                        log(LogDirection.RX, "6f04", ctrl.label(), ZhApricotTransport.formatHex(data))
                    }
                    fileTxControlChannel.trySend(ctrl)
                }
            }

            ZhApricotTransport.CHAR_CMD_RX_6F01 -> {
                handle6f01Rx(data)
            }

            ZhApricotTransport.CHAR_ACTIVITY_6F03 -> {
                handle6f03Rx(data)
            }

            ZhApricotTransport.CHAR_VOICE_6F05 -> {
                log(LogDirection.RX, "6f05", "Voice notify (${data.size}B)")
            }
        }
    }

    private fun handle6f01Rx(data: ByteArray) {
        val ctrl = ControlFrame.parse(data)
        if (ctrl is ControlFrame.Start) {
            cmdRxReassembler.begin(ctrl.totalPackets)
            log(LogDirection.RX, "6f01", ctrl.label(), ZhApricotTransport.formatHex(data))
            scope.launch {
                val ch = charMap[ZhApricotTransport.CHAR_CMD_RX_6F01] ?: return@launch
                try {
                    writeCharacteristicSerialized(ch, ControlFrame.Ready.toBytes(), expectResponse = false)
                } catch (t: Throwable) {
                    log(LogDirection.ERR, "6f01", "Failed writing READY: ${t.message}")
                }
            }
            return
        }

        if (cmdRxReassembler.isActive) {
            cmdRxReassembler.addPacket(data)
            if (cmdRxReassembler.isComplete()) {
                val protoBytes = cmdRxReassembler.assemble()
                cmdRxReassembler.reset()
                scope.launch {
                    val ch = charMap[ZhApricotTransport.CHAR_CMD_RX_6F01] ?: return@launch
                    try {
                        writeCharacteristicSerialized(ch, ControlFrame.Ack.toBytes(), expectResponse = false)
                    } catch (t: Throwable) {
                        log(LogDirection.ERR, "6f01", "Failed writing ACK: ${t.message}")
                    }
                }
                val decoded = SEWear.parseFrom(protoBytes)
                log(
                    LogDirection.RX,
                    "6f01",
                    decoded.summary(),
                    ZhApricotTransport.formatHex(protoBytes)
                )
                if (decoded.id == SEFunctionId.REPORT_INSTALL_WATCH_FACE_RESULT) {
                    decoded.watchFace?.installResult?.let { installResultChannel.trySend(it) }
                } else {
                    incomingProtoChannel.trySend(decoded)
                }
            }
        }
    }

    private fun handle6f03Rx(data: ByteArray) {
        val ctrl = ControlFrame.parse(data)
        if (ctrl is ControlFrame.Start) {
            activityRxReassembler.begin(ctrl.totalPackets)
            scope.launch {
                val ch = charMap[ZhApricotTransport.CHAR_ACTIVITY_6F03] ?: return@launch
                runCatching { writeCharacteristicSerialized(ch, ControlFrame.Ready.toBytes(), false) }
            }
            return
        }
        if (activityRxReassembler.isActive) {
            activityRxReassembler.addPacket(data)
            if (activityRxReassembler.isComplete()) {
                activityRxReassembler.reset()
                scope.launch {
                    val ch = charMap[ZhApricotTransport.CHAR_ACTIVITY_6F03] ?: return@launch
                    runCatching { writeCharacteristicSerialized(ch, ControlFrame.Ack.toBytes(), false) }
                }
                log(LogDirection.RX, "6f03", "Activity data frame ACKed")
            }
        }
    }

    private fun closeGattInternal() {
        try {
            gatt?.disconnect()
            gatt?.close()
        } catch (_: Throwable) {
        }
        gatt = null
        charMap.clear()
        cmdRxReassembler.reset()
        activityRxReassembler.reset()
    }

    fun logSystem(channel: String, summary: String, hex: String = "") {
        log(LogDirection.SYS, channel, summary, hex)
    }

    private fun log(dir: LogDirection, channel: String, summary: String, hex: String = "") {
        val entry = ProtocolLogEntry(
            id = ++logCounter,
            timestamp = timeFmt.format(Date()),
            direction = dir,
            channel = channel,
            summary = summary,
            hex = hex
        )
        _logs.update { current ->
            val next = current + entry
            if (next.size > 400) next.drop(next.size - 400) else next
        }
    }

    fun release() {
        stopScan()
        disconnect()
    }
}
