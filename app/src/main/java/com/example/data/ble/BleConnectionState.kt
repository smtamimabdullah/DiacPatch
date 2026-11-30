package com.example.data.ble

sealed class BleConnectionState {
    data object Disconnected : BleConnectionState()
    data class Scanning(val discoveredCount: Int) : BleConnectionState()
    data class Connecting(val deviceName: String, val deviceAddress: String) : BleConnectionState()
    data class Connected(
        val deviceName: String,
        val deviceAddress: String,
        val connectedSince: Long = System.currentTimeMillis()
    ) : BleConnectionState()
    data class Reconnecting(val attempt: Int, val maxAttempts: Int = 5) : BleConnectionState()
    data class Error(val message: String) : BleConnectionState()
}
