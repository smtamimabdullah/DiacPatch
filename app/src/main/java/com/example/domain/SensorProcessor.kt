package com.example.domain

import com.example.data.model.OpticalSample
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentLinkedDeque

class SensorProcessor(
    private val scope: CoroutineScope
) {
    companion object {
        const val WAVEFORM_BUFFER_CAPACITY = 240
        const val AI_WINDOW_MAX_CAPACITY = 512
    }

    private val pulseDetector = PulseDetector()

    // Filters for PPG
    private var ppgBaselineEma = 0f
    private var ppgFilteredPrev = 0f

    // Filters for IR
    private var irBaselineEma = 0f
    private var irFilteredPrev = 0f

    // Ring buffers for UI waveforms
    private val ppgBuffer = ArrayDeque<Float>(WAVEFORM_BUFFER_CAPACITY + 10)
    private val irBuffer = ArrayDeque<Float>(WAVEFORM_BUFFER_CAPACITY + 10)

    // Window buffer for AI inference
    private val sampleHistory = ConcurrentLinkedDeque<OpticalSample>()

    private val _bpm = MutableStateFlow<Int?>(null)
    val bpm: StateFlow<Int?> = _bpm.asStateFlow()

    private val _signalQuality = MutableStateFlow(
        SignalQuality(QualityLevel.NO_CONTACT, 0, "No Signal")
    )
    val signalQuality: StateFlow<SignalQuality> = _signalQuality.asStateFlow()

    private val _ppgWaveform = MutableStateFlow<List<Float>>(emptyList())
    val ppgWaveform: StateFlow<List<Float>> = _ppgWaveform.asStateFlow()

    private val _irWaveform = MutableStateFlow<List<Float>>(emptyList())
    val irWaveform: StateFlow<List<Float>> = _irWaveform.asStateFlow()

    private val _latestSample = MutableStateFlow<OpticalSample?>(null)
    val latestSample: StateFlow<OpticalSample?> = _latestSample.asStateFlow()

    private val _totalSamplesProcessed = MutableStateFlow(0L)
    val totalSamplesProcessed: StateFlow<Long> = _totalSamplesProcessed.asStateFlow()

    var invertPpg: Boolean = false

    fun processSample(sample: OpticalSample) {
        val rawPpg = sample.heartDiff.toFloat()
        val rawIr = sample.irDiff.toFloat()

        // 1. Digital Filter for PPG (Green LED - LDR)
        // High-pass baseline tracking (alpha = 0.01)
        if (ppgBaselineEma == 0f) ppgBaselineEma = rawPpg
        ppgBaselineEma = ppgBaselineEma * 0.99f + rawPpg * 0.01f
        val ppgAc = rawPpg - ppgBaselineEma

        // Low-pass noise filter (alpha = 0.35)
        val ppgFiltered = ppgFilteredPrev * 0.65f + ppgAc * 0.35f
        ppgFilteredPrev = ppgFiltered

        val finalPpg = if (invertPpg) -ppgFiltered else ppgFiltered

        // 2. Digital Filter for IR (IR LED - Photodiode)
        if (irBaselineEma == 0f) irBaselineEma = rawIr
        irBaselineEma = irBaselineEma * 0.99f + rawIr * 0.01f
        val irAc = rawIr - irBaselineEma
        val irFiltered = irFilteredPrev * 0.65f + irAc * 0.35f
        irFilteredPrev = irFiltered

        // 3. Pulse Detection
        val (detectedBpm, quality) = pulseDetector.processSample(finalPpg, sample.receivedEpochMs)

        // 4. Update Ring Buffers (synchronized on buffer)
        synchronized(ppgBuffer) {
            if (ppgBuffer.size >= WAVEFORM_BUFFER_CAPACITY) {
                ppgBuffer.removeFirst()
            }
            ppgBuffer.addLast(finalPpg)
        }

        synchronized(irBuffer) {
            if (irBuffer.size >= WAVEFORM_BUFFER_CAPACITY) {
                irBuffer.removeFirst()
            }
            irBuffer.addLast(irFiltered)
        }

        // 5. Update AI sliding window buffer
        sampleHistory.add(sample)
        while (sampleHistory.size > AI_WINDOW_MAX_CAPACITY) {
            sampleHistory.poll()
        }

        _latestSample.value = sample
        _bpm.value = detectedBpm
        _signalQuality.value = quality
        _totalSamplesProcessed.value += 1

        // Publish waveform snapshots periodically to avoid recomposition thrashing
        if (_totalSamplesProcessed.value % 2L == 0L) {
            synchronized(ppgBuffer) {
                _ppgWaveform.value = ppgBuffer.toList()
            }
            synchronized(irBuffer) {
                _irWaveform.value = irBuffer.toList()
            }
        }
    }

    /**
     * Retrieves the most recent N optical samples for AI model inference.
     */
    fun getRecentSamples(windowSize: Int): List<OpticalSample> {
        val list = sampleHistory.toList()
        return if (list.size >= windowSize) {
            list.takeLast(windowSize)
        } else {
            emptyList()
        }
    }

    fun reset() {
        pulseDetector.reset()
        ppgBaselineEma = 0f
        ppgFilteredPrev = 0f
        irBaselineEma = 0f
        irFilteredPrev = 0f
        synchronized(ppgBuffer) { ppgBuffer.clear() }
        synchronized(irBuffer) { irBuffer.clear() }
        sampleHistory.clear()
        _bpm.value = null
        _signalQuality.value = SignalQuality(QualityLevel.NO_CONTACT, 0, "No Signal")
        _ppgWaveform.value = emptyList()
        _irWaveform.value = emptyList()
        _latestSample.value = null
    }
}
