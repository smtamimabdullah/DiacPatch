package com.example.data.model

/**
 * Optical sensor sample emitted by ESP32-S3.
 * ADC Resolution: 12-bit (range 0..4095).
 * Green LED + LDR: Optical PPG pulse signal.
 * IR LED + Photodiode: Optical IR glucose-related signal.
 * Differential calculations:
 *   heartDiff = heartOn - heartOff
 *   irDiff = irOn - irOff
 */
data class OpticalSample(
    val timestampUs: Long,
    val heartOn: Int,
    val heartOff: Int,
    val irOn: Int,
    val irOff: Int,
    val heartDiff: Int = heartOn - heartOff,
    val irDiff: Int = irOn - irOff,
    val receivedEpochMs: Long = System.currentTimeMillis()
)
