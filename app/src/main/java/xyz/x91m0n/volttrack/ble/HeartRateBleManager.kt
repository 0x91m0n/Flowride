package xyz.x91m0n.volttrack.ble

import android.Manifest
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
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

enum class HrConnectionState {
    DISCONNECTED,
    SCANNING,
    CONNECTING,
    CONNECTED
}

data class ScannedBleHrDevice(
    val name: String,
    val address: String,
    val rssi: Int,
    val advertisesHeartRate: Boolean,
    val isBonded: Boolean = false
)

data class HeartRateBleState(
    val connectionState: HrConnectionState = HrConnectionState.DISCONNECTED,
    val currentBpm: Int? = null,
    val connectedDeviceName: String = "",
    val connectedDeviceAddress: String = "",
    val scannedDevices: List<ScannedBleHrDevice> = emptyList(),
    val statusMessage: String? = null
)

object HeartRateBleParser {
    /**
     * Parses Bluetooth SIG Heart Rate Measurement characteristic (UUID 0x2A37).
     * Bit 0 of flags byte: 0 = UINT8 BPM, 1 = UINT16 little-endian BPM.
     */
    fun parseHeartRateMeasurement(bytes: ByteArray?): Int? {
        if (bytes == null || bytes.size < 2) return null
        val flags = bytes[0].toInt() and 0xFF
        val isUint16 = (flags and 0x01) != 0
        val bpm = if (isUint16) {
            if (bytes.size < 3) return null
            (bytes[1].toInt() and 0xFF) or ((bytes[2].toInt() and 0xFF) shl 8)
        } else {
            bytes[1].toInt() and 0xFF
        }
        return if (bpm in 30..240) bpm else null
    }
}

class HeartRateBleManager(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val bluetoothManager = appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter? get() = bluetoothManager?.adapter

    private val _state = MutableStateFlow(HeartRateBleState())
    val state: StateFlow<HeartRateBleState> = _state.asStateFlow()

    private var gatt: BluetoothGatt? = null
    private var scanStopJob: Job? = null
    private val foundMap = LinkedHashMap<String, ScannedBleHrDevice>()

    private val scanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device ?: return
            val address = device.address ?: return
            val name = runCatching { device.name }.getOrNull()
                ?: result.scanRecord?.deviceName
                ?: "BLE Устройство"
            val uuids = result.scanRecord?.serviceUuids.orEmpty()
            val hasHrUuid = uuids.any { it.uuid == HR_SERVICE_UUID }
            val nameLooksLikeBand = listOf("band", "xiaomi", "mi ", "hrm", "heart", "polar", "garmin", "magene", "coospo")
                .any { name.lowercase().contains(it) }

            if (!hasHrUuid && !nameLooksLikeBand) return

            val existing = foundMap[address]
            foundMap[address] = ScannedBleHrDevice(
                name = name,
                address = address,
                rssi = result.rssi,
                advertisesHeartRate = hasHrUuid || (existing?.advertisesHeartRate == true),
                isBonded = existing?.isBonded == true
            )
            publishDevices()
        }

        override fun onScanFailed(errorCode: Int) {
            _state.update {
                it.copy(
                    connectionState = HrConnectionState.DISCONNECTED,
                    statusMessage = "Ошибка BLE-сканирования ($errorCode)"
                )
            }
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                _state.update {
                    it.copy(
                        connectionState = HrConnectionState.CONNECTED,
                        statusMessage = "Подключено, подписка на пульс…"
                    )
                }
                gatt.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED || status != BluetoothGatt.GATT_SUCCESS) {
                runCatching { gatt.close() }
                if (this@HeartRateBleManager.gatt === gatt) {
                    this@HeartRateBleManager.gatt = null
                }
                val reason = if (status != BluetoothGatt.GATT_SUCCESS) {
                    "Не удалось подключиться по BLE (код $status). Проверьте Health Connect / Mi Fitness."
                } else {
                    "Отключено"
                }
                _state.update {
                    it.copy(
                        connectionState = HrConnectionState.DISCONNECTED,
                        currentBpm = null,
                        statusMessage = reason
                    )
                }
            }
        }

        @SuppressLint("MissingPermission")
        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                _state.update { it.copy(statusMessage = "Сервис пульса не найден") }
                return
            }
            val hrService = gatt.getService(HR_SERVICE_UUID)
            val hrChar = hrService?.getCharacteristic(HR_MEASUREMENT_UUID)
            if (hrChar == null) {
                _state.update {
                    it.copy(
                        statusMessage = "Браслет не транслирует BLE-пульс (0x180D). Запустите тренировку в Mi Fitness и подтяните пульс через Health Connect."
                    )
                }
                return
            }
            gatt.setCharacteristicNotification(hrChar, true)
            val cccd = hrChar.getDescriptor(CCCD_UUID)
            if (cccd != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    gatt.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                } else {
                    @Suppress("DEPRECATION")
                    cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                    @Suppress("DEPRECATION")
                    gatt.writeDescriptor(cccd)
                }
            }
            _state.update { it.copy(statusMessage = "Пульс активен") }
        }

        // Android 13+ (API 33)
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            if (characteristic.uuid == HR_MEASUREMENT_UUID) {
                HeartRateBleParser.parseHeartRateMeasurement(value)?.let { bpm ->
                    _state.update { it.copy(currentBpm = bpm, statusMessage = null) }
                }
            }
        }

        // Pre-API 33 fallback
        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic
        ) {
            if (characteristic.uuid == HR_MEASUREMENT_UUID) {
                HeartRateBleParser.parseHeartRateMeasurement(characteristic.value)?.let { bpm ->
                    _state.update { it.copy(currentBpm = bpm, statusMessage = null) }
                }
            }
        }
    }

    fun hasBlePermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun publishDevices() {
        _state.update {
            it.copy(
                scannedDevices = foundMap.values.sortedWith(
                    compareByDescending<ScannedBleHrDevice> { d -> d.advertisesHeartRate }
                        .thenByDescending { d -> d.isBonded }
                        .thenByDescending { d -> d.rssi }
                )
            )
        }
    }

    private fun isWearableName(name: String): Boolean {
        val lower = name.lowercase()
        return listOf(
            "band", "xiaomi", "mi ", "watch", "amazfit", "zepp",
            "redmi", "hrm", "heart", "polar", "garmin", "magene", "coospo"
        ).any { lower.contains(it) }
    }

    @SuppressLint("MissingPermission")
    fun refreshBondedDevices() {
        if (!hasBlePermissions()) return
        val bt = adapter ?: return
        if (!bt.isEnabled) return

        val bonded = runCatching { bt.bondedDevices.orEmpty() }.getOrDefault(emptySet())
        val gattConnected = runCatching {
            bluetoothManager?.getConnectedDevices(BluetoothProfile.GATT).orEmpty()
        }.getOrDefault(emptyList())

        val combined = LinkedHashMap<String, BluetoothDevice>()
        gattConnected.forEach { dev -> dev.address?.let { combined[it] = dev } }
        bonded.forEach { dev -> dev.address?.let { combined.putIfAbsent(it, dev) } }

        val wearables = combined.values.filter { dev ->
            val name = runCatching { dev.name }.getOrNull().orEmpty()
            isWearableName(name)
        }
        val toShow = if (wearables.isNotEmpty()) wearables else combined.values.toList()

        for (dev in toShow) {
            val addr = dev.address ?: continue
            val name = runCatching { dev.name }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Bluetooth устройство"
            val existing = foundMap[addr]
            foundMap[addr] = ScannedBleHrDevice(
                name = name,
                address = addr,
                rssi = existing?.rssi ?: 0,
                advertisesHeartRate = existing?.advertisesHeartRate == true,
                isBonded = true
            )
        }
        publishDevices()
    }

    @SuppressLint("MissingPermission")
    fun startScan() {
        if (!hasBlePermissions()) {
            _state.update { it.copy(statusMessage = "Нет прав Bluetooth") }
            return
        }
        val bt = adapter
        if (bt == null || !bt.isEnabled) {
            _state.update { it.copy(statusMessage = "Включите Bluetooth") }
            return
        }
        refreshBondedDevices()
        val scanner = bt.bluetoothLeScanner ?: run {
            _state.update { it.copy(statusMessage = "BLE-сканер недоступен") }
            return
        }
        _state.update {
            it.copy(
                connectionState = HrConnectionState.SCANNING,
                statusMessage = "Поиск браслета / пульсометра…"
            )
        }
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()
        runCatching {
            scanner.startScan(null, settings, scanCallback)
        }.onFailure {
            _state.update { st ->
                st.copy(connectionState = HrConnectionState.DISCONNECTED, statusMessage = "Не удалось начать поиск")
            }
            return
        }

        scanStopJob?.cancel()
        scanStopJob = scope.launch {
            delay(10_000L)
            stopScan()
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        scanStopJob?.cancel()
        runCatching {
            adapter?.bluetoothLeScanner?.stopScan(scanCallback)
        }
        _state.update {
            if (it.connectionState == HrConnectionState.SCANNING) {
                it.copy(
                    connectionState = HrConnectionState.DISCONNECTED,
                    statusMessage = if (it.scannedDevices.isEmpty()) "Устройства не найдены" else "Выберите браслет"
                )
            } else {
                it
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun connect(address: String, name: String) {
        if (address.isBlank() || !hasBlePermissions()) return
        val bt = adapter
        if (bt == null || !bt.isEnabled) return
        stopScan()
        disconnect()
        val device = runCatching { bt.getRemoteDevice(address) }.getOrNull() ?: return
        _state.update {
            it.copy(
                connectionState = HrConnectionState.CONNECTING,
                connectedDeviceName = name.ifBlank { "BLE HR" },
                connectedDeviceAddress = address,
                statusMessage = "Подключение к $name…"
            )
        }
        gatt = device.connectGatt(appContext, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
    }

    @SuppressLint("MissingPermission")
    fun disconnect() {
        runCatching {
            gatt?.disconnect()
            gatt?.close()
        }
        gatt = null
        _state.update {
            it.copy(
                connectionState = HrConnectionState.DISCONNECTED,
                currentBpm = null
            )
        }
    }

    companion object {
        val HR_SERVICE_UUID: UUID = UUID.fromString("0000180d-0000-1000-8000-00805f9b34fb")
        val HR_MEASUREMENT_UUID: UUID = UUID.fromString("00002a37-0000-1000-8000-00805f9b34fb")
        val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        val HR_SERVICE_PARCEL: ParcelUuid = ParcelUuid(HR_SERVICE_UUID)
    }
}
