package com.example.data.model

data class BleDeviceItem(
    val name: String,
    val address: String,
    val rssi: Int = 0,
    val isDiacPatch: Boolean = name.contains("diacpatch", ignoreCase = true) || name.contains("OpticalSensorHub", ignoreCase = true)
) {
    val isOpticalHub: Boolean get() = isDiacPatch
}
