package com.example

import com.example.data.ble.BlePacketParser
import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Example local unit test, which will execute on the development machine (host).
 */
class ExampleUnitTest {
    @Test
    fun addition_isCorrect() {
        assertEquals(4, 2 + 2)
    }

    @Test
    fun testOpticalPacketParsing() {
        val buffer = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
        buffer.putInt(12345678)
        buffer.putShort(2150.toShort())
        buffer.putShort(420.toShort())
        buffer.putShort(1890.toShort())
        buffer.putShort(380.toShort())

        val samples = BlePacketParser.parsePackets(buffer.array())
        assertEquals(1, samples.size)
        val s = samples[0]
        assertEquals(12345678L, s.timestampUs)
        assertEquals(2150, s.heartOn)
        assertEquals(420, s.heartOff)
        assertEquals(1890, s.irOn)
        assertEquals(380, s.irOff)
        assertEquals(1730, s.heartDiff)
        assertEquals(1510, s.irDiff)
    }
}
