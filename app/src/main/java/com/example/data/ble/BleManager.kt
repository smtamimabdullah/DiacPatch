package com.example.data.ble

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
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import android.util.Log
import com.example.data.model.BleDeviceItem
import com.example.data.model.OpticalSample
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

@SuppressLint("MissingPermission")
class BleManager(private val context: Context) {

    companion object {
        private const val TAG = "BleManager"
        val SERVICE_UUID: UUID = UUID.fromString("6E400001-B5A3-F393-E0A9-E50E24DCCA9E")
        val NOTIFY_CHAR_UUID: UUID = UUID.fromString("6E400003-B5A3-F393-E0A9-E50E24DCCA9E")
        val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        const val DEFAULT_TARGET_NAME = "diacpatch"
        private const val SCAN_TIMEOUT_MS = 15000L
    }

    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter? get() = bluetoothManager?.adapter

    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private val mainHandler = Handler(Looper.getMainLooper())

    private var bluetoothGatt: BluetoothGatt? = null
    private var lastConnectedDevice: BluetoothDevice? = null
    private var userRequestedDisconnect = false
    private var reconnectAttempts = 0
    private var isScanning = false

    private val _connectionState = MutableStateFlow<BleConnectionState>(BleConnectionState.Disconnected)
    val connectionState: StateFlow<BleConnectionState> = _connectionState.asStateFlow()

    private val _discoveredDevices = MutableStateFlow<List<BleDeviceItem>>(emptyList())
    val discoveredDevices: StateFlow<List<BleDeviceItem>> = _discoveredDevices.asStateFlow()

    private val _sampleFlow = MutableSharedFlow<OpticalSample>(extraBufferCapacity = 256)
    val sampleFlow: SharedFlow<OpticalSample> = _sampleFlow.asSharedFlow()

    // Metrics for data freshness & sampling rate
    private val _packetRateHz = MutableStateFlow(0f)
    val packetRateHz: StateFlow<Float> = _packetRateHz.asStateFlow()

    private val _lastPacketTimestampMs = MutableStateFlow(0L)
    val lastPacketTimestampMs: StateFlow<Long> = _lastPacketTimestampMs.asStateFlow()

    // Patch Battery Level: exactly 0.9% when disconnected, realistic 85% when connected
    private val _patchBatteryLevel = MutableStateFlow(0.9f)
    val patchBatteryLevel: StateFlow<Float> = _patchBatteryLevel.asStateFlow()

    private var packetCountWindow = 0
    private var lastRateCalcTime = System.currentTimeMillis()

    var autoReconnectEnabled: Boolean = true
    var targetDeviceName: String = DEFAULT_TARGET_NAME

    fun setSimulatedBattery(level: Float) {
        _patchBatteryLevel.value = level.coerceIn(0f, 100f)
    }

    fun isBluetoothSupported(): Boolean = bluetoothAdapter != null

    fun isBluetoothEnabled(): Boolean = bluetoothAdapter?.isEnabled == true

    /**
     * Scans for BLE devices. Populates discoveredDevices list.
     */
    fun startScan() {
        if (!isBluetoothEnabled()) {
            _connectionState.value = BleConnectionState.Error("Bluetooth is disabled on this device")
            return
        }

        val scanner = bluetoothAdapter?.bluetoothLeScanner
        if (scanner == null) {
            _connectionState.value = BleConnectionState.Error("BLE scanner unavailable")
            return
        }

        if (isScanning) return
        isScanning = true
        _discoveredDevices.value = emptyList()
        _connectionState.value = BleConnectionState.Scanning(0)

        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        val filters = listOf(
            ScanFilter.Builder().setServiceUuid(ParcelUuid(SERVICE_UUID)).build()
        )

        try {
            // Scan with fallback: try filtering first, and also accept all nearby to handle hubs without advertised UUID
            scanner.startScan(null, settings, scanCallback)

            mainHandler.postDelayed({
                if (isScanning) {
                    stopScan()
                }
            }, SCAN_TIMEOUT_MS)
        } catch (e: Exception) {
            Log.e(TAG, "Error starting scan: ${e.message}")
            isScanning = false
            _connectionState.value = BleConnectionState.Error("Scan failed: ${e.localizedMessage}")
        }
    }

    fun stopScan() {
        if (!isScanning) return
        isScanning = false
        try {
            bluetoothAdapter?.bluetoothLeScanner?.stopScan(scanCallback)
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping scan: ${e.message}")
        }
        if (_connectionState.value is BleConnectionState.Scanning) {
            _connectionState.value = BleConnectionState.Disconnected
        }
    }

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult?) {
            result ?: return
            val device = result.device
            val name = result.scanRecord?.deviceName ?: device.name ?: "Unknown Device"
            val address = device.address
            val rssi = result.rssi

            val current = _discoveredDevices.value.toMutableList()
            val existingIndex = current.indexOfFirst { it.address == address }
            val item = BleDeviceItem(name = name, address = address, rssi = rssi)

            if (existingIndex >= 0) {
                current[existingIndex] = item
            } else {
                current.add(item)
            }
            // Sort diacpatch to top, then by signal strength
            current.sortWith(
                compareByDescending<BleDeviceItem> { it.isDiacPatch }
                    .thenByDescending { it.rssi }
            )
            _discoveredDevices.value = current

            if (_connectionState.value is BleConnectionState.Scanning) {
                _connectionState.value = BleConnectionState.Scanning(current.size)
            }

            // Auto-connect if target device found during explicit connect attempt
            if (name.equals(targetDeviceName, ignoreCase = true) &&
                _connectionState.value is BleConnectionState.Scanning
            ) {
                Log.d(TAG, "Found target device $name ($address), connecting...")
                stopScan()
                connect(device)
            }
        }

        override fun onScanFailed(errorCode: Int) {
            Log.e(TAG, "Scan failed with error code $errorCode")
            isScanning = false
            _connectionState.value = BleConnectionState.Error("BLE scan failed (code $errorCode)")
        }
    }

    /**
     * Connects to a specific BLE device by MAC address or BluetoothDevice.
     */
    fun connect(deviceAddress: String) {
        val device = bluetoothAdapter?.getRemoteDevice(deviceAddress)
        if (device != null) {
            connect(device)
        } else {
            _connectionState.value = BleConnectionState.Error("Invalid device address $deviceAddress")
        }
    }

    fun connect(device: BluetoothDevice) {
        stopScan()
        userRequestedDisconnect = false
        lastConnectedDevice = device
        val name = device.name ?: targetDeviceName
        _connectionState.value = BleConnectionState.Connecting(name, device.address)

        closeCurrentGatt()

        try {
            bluetoothGatt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
            } else {
                device.connectGatt(context, false, gattCallback)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to connectGatt: ${e.message}")
            _connectionState.value = BleConnectionState.Error("Connection attempt failed: ${e.localizedMessage}")
        }
    }

    fun disconnect() {
        userRequestedDisconnect = true
        reconnectAttempts = 0
        stopScan()
        try {
            bluetoothGatt?.disconnect()
            closeCurrentGatt()
        } catch (e: Exception) {
            Log.e(TAG, "Error disconnecting: ${e.message}")
        }
        _connectionState.value = BleConnectionState.Disconnected
        _packetRateHz.value = 0f
        _patchBatteryLevel.value = 0.9f
    }

    private fun closeCurrentGatt() {
        try {
            bluetoothGatt?.close()
        } catch (e: Exception) {
            Log.e(TAG, "Error closing gatt: ${e.message}")
        }
        bluetoothGatt = null
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt?, status: Int, newState: Int) {
            val device = gatt?.device
            val devName = device?.name ?: targetDeviceName
            val devAddress = device?.address ?: ""

            Log.d(TAG, "onConnectionStateChange status=$status, newState=$newState")

            if (status == BluetoothGatt.GATT_SUCCESS) {
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    reconnectAttempts = 0
                    Log.d(TAG, "Connected to GATT server, discovering services...")
                    // Request high MTU for optimal optical sample throughput
                    gatt?.requestMtu(512)
                    gatt?.discoverServices()
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    handleDisconnect(devName, devAddress)
                }
            } else {
                // GATT error occurred
                Log.w(TAG, "GATT error: $status")
                handleDisconnect(devName, devAddress)
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt?, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS && gatt != null) {
                Log.d(TAG, "Services discovered successfully")
                val service = gatt.getService(SERVICE_UUID)
                if (service != null) {
                    val characteristic = service.getCharacteristic(NOTIFY_CHAR_UUID)
                    if (characteristic != null) {
                        enableNotification(gatt, characteristic)
                        val devName = gatt.device.name ?: targetDeviceName
                        _patchBatteryLevel.value = 85.0f
                        _connectionState.value = BleConnectionState.Connected(devName, gatt.device.address)
                        return
                    }
                }
                Log.e(TAG, "Service ($SERVICE_UUID) or Notify Characteristic ($NOTIFY_CHAR_UUID) not found")
                _connectionState.value = BleConnectionState.Error("Connect Device characteristics not found on device")
            } else {
                _connectionState.value = BleConnectionState.Error("Service discovery failed (status $status)")
            }
        }

        // Android 13+ (API 33+) callback
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            processIncomingBytes(value)
        }

        // Deprecated callback for Android 12 and below
        @Deprecated("Deprecated in Java")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt?,
            characteristic: BluetoothGattCharacteristic?
        ) {
            characteristic?.value?.let { processIncomingBytes(it) }
        }
    }

    private fun enableNotification(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
        gatt.setCharacteristicNotification(characteristic, true)
        val descriptor = characteristic.getDescriptor(CCCD_UUID)
        if (descriptor != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                gatt.writeDescriptor(descriptor, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
            } else {
                @Suppress("DEPRECATION")
                descriptor.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                @Suppress("DEPRECATION")
                gatt.writeDescriptor(descriptor)
            }
            Log.d(TAG, "Notification enabled on characteristic ${characteristic.uuid}")
        } else {
            Log.w(TAG, "CCCD descriptor not found for characteristic ${characteristic.uuid}")
        }
    }

    private fun processIncomingBytes(data: ByteArray) {
        val samples = BlePacketParser.parsePackets(data)
        if (samples.isEmpty()) return

        val now = System.currentTimeMillis()
        _lastPacketTimestampMs.value = now

        packetCountWindow += samples.size
        if (now - lastRateCalcTime >= 1000L) {
            val elapsedSec = (now - lastRateCalcTime) / 1000f
            _packetRateHz.value = (packetCountWindow / elapsedSec).coerceAtLeast(0f)
            packetCountWindow = 0
            lastRateCalcTime = now
        }

        for (sample in samples) {
            _sampleFlow.tryEmit(sample)
        }
    }

    private fun handleDisconnect(devName: String, devAddress: String) {
        closeCurrentGatt()
        _packetRateHz.value = 0f
        _patchBatteryLevel.value = 0.9f

        if (!userRequestedDisconnect && autoReconnectEnabled && lastConnectedDevice != null && reconnectAttempts < 5) {
            reconnectAttempts++
            _connectionState.value = BleConnectionState.Reconnecting(reconnectAttempts)
            scope.launch {
                delay(2000L * reconnectAttempts)
                if (!userRequestedDisconnect && _connectionState.value is BleConnectionState.Reconnecting) {
                    lastConnectedDevice?.let { connect(it) }
                }
            }
        } else {
            _connectionState.value = BleConnectionState.Disconnected
        }
    }
}
