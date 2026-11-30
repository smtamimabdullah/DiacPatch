package com.example.data.ble

import com.example.data.model.OpticalSample
import java.nio.ByteBuffer
import java.nio.ByteOrder

object BlePacketParser {
    const val PACKET_SIZE_BYTES = 12
    const val MAX_12BIT_ADC = 4095

    /**
     * Parses a 12-byte little-endian packet from ESP32-S3:
     * uint32 timestamp_us + uint16 heartOn + uint16 heartOff + uint16 irOn + uint16 irOff
     *
     * Supports both single 12-byte notifications and multi-packet bundled notifications.
     */
    fun parsePackets(data: ByteArray?): List<OpticalSample> {
        if (data == null || data.size < PACKET_SIZE_BYTES) {
            return emptyList()
        }

        val samples = mutableListOf<OpticalSample>()
        val buffer = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        val fullPackets = data.size / PACKET_SIZE_BYTES

        for (i in 0 until fullPackets) {
            try {
                // uint32 timestamp_us (little endian)
                val rawTimestamp = buffer.int
                val timestampUs = rawTimestamp.toLong() and 0xFFFFFFFFL

                // uint16 heartOn
                val heartOn = buffer.short.toInt() and 0xFFFF

                // uint16 heartOff
                val heartOff = buffer.short.toInt() and 0xFFFF

                // uint16 irOn
                val irOn = buffer.short.toInt() and 0xFFFF

                // uint16 irOff
                val irOff = buffer.short.toInt() and 0xFFFF

                // Range validation (ADC is 12-bit, 0..4095)
                // If noise exceeds 12-bit range, clamp gently to avoid UI glitches
                val clampedHeartOn = heartOn.coerceIn(0, MAX_12BIT_ADC)
                val clampedHeartOff = heartOff.coerceIn(0, MAX_12BIT_ADC)
                val clampedIrOn = irOn.coerceIn(0, MAX_12BIT_ADC)
                val clampedIrOff = irOff.coerceIn(0, MAX_12BIT_ADC)

                val sample = OpticalSample(
                    timestampUs = timestampUs,
                    heartOn = clampedHeartOn,
                    heartOff = clampedHeartOff,
                    irOn = clampedIrOn,
                    irOff = clampedIrOff,
                    heartDiff = clampedHeartOn - clampedHeartOff,
                    irDiff = clampedIrOn - clampedIrOff,
                    receivedEpochMs = System.currentTimeMillis()
                )
                samples.add(sample)
            } catch (e: Exception) {
                // Ignore partial or corrupted packet
                break
            }
        }
        return samples
    }
}
