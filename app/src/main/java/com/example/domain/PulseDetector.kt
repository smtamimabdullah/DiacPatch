package com.example.domain

data class SignalQuality(
    val level: QualityLevel,
    val score: Int, // 0..100
    val label: String
)

enum class QualityLevel {
    EXCELLENT,
    GOOD,
    FAIR,
    POOR,
    NO_CONTACT
}

/**
 * Optical PPG pulse detector and Signal Quality Index (SQI) evaluator.
 * Uses adaptive thresholding and refractory periods to identify systolic peaks in the
 * optical differential PPG signal (Green LED - LDR).
 */
class PulseDetector {
    private val peakTimestamps = ArrayDeque<Long>()
    private var lastPeakTime = 0L
    private val MIN_IBI_MS = 330L  // Max ~180 BPM
    private val MAX_IBI_MS = 1400L // Min ~43 BPM
    private val HISTORY_WINDOW_MS = 8000L

    private var runningMean = 0f
    private var runningVariance = 100f
    private var lastSlope = 0f

    fun processSample(filteredPpg: Float, timestampMs: Long): Pair<Int?, SignalQuality> {
        // Update online statistics
        val alpha = 0.05f
        val diff = filteredPpg - runningMean
        runningMean += alpha * diff
        runningVariance = (1 - alpha) * runningVariance + alpha * diff * diff
        val stdDev = Math.sqrt(runningVariance.toDouble().coerceAtLeast(1.0)).toFloat()

        // Adaptive threshold for systolic peak detection
        val threshold = runningMean + 0.6f * stdDev

        val currentSlope = filteredPpg - runningMean
        var peakDetected = false

        if (timestampMs - lastPeakTime >= MIN_IBI_MS) {
            // Check for peak crest (slope turns downward above threshold)
            if (filteredPpg > threshold && lastSlope > 0 && currentSlope <= 0) {
                peakDetected = true
                lastPeakTime = timestampMs
                peakTimestamps.addLast(timestampMs)
            }
        }
        lastSlope = currentSlope

        // Prune peaks older than history window
        while (peakTimestamps.isNotEmpty() && timestampMs - peakTimestamps.first() > HISTORY_WINDOW_MS) {
            peakTimestamps.removeFirst()
        }

        // Calculate BPM and evaluate Signal Quality Index (SQI)
        val quality = evaluateSignalQuality(stdDev, peakTimestamps.size, timestampMs)
        val bpm = if (peakTimestamps.size >= 3 && quality.level != QualityLevel.NO_CONTACT && quality.level != QualityLevel.POOR) {
            calculateBpm()
        } else {
            null
        }

        return Pair(bpm, quality)
    }

    private fun calculateBpm(): Int? {
        if (peakTimestamps.size < 2) return null
        val intervals = mutableListOf<Long>()
        val list = peakTimestamps.toList()
        for (i in 1 until list.size) {
            val ibi = list[i] - list[i - 1]
            if (ibi in MIN_IBI_MS..MAX_IBI_MS) {
                intervals.add(ibi)
            }
        }
        if (intervals.isEmpty()) return null

        // Median IBI for robust outlier rejection against motion artifacts
        intervals.sort()
        val medianIbi = intervals[intervals.size / 2]
        val bpm = (60000.0 / medianIbi).toInt()
        return bpm.coerceIn(45, 180)
    }

    private fun evaluateSignalQuality(stdDev: Float, peakCount: Int, nowMs: Long): SignalQuality {
        // If signal variation is minimal or no peak seen recently, no tissue contact
        val timeSinceLastPeak = nowMs - lastPeakTime

        if (stdDev < 15f || (lastPeakTime > 0 && timeSinceLastPeak > 2500L)) {
            return SignalQuality(QualityLevel.NO_CONTACT, 5, "No Contact / Inactive")
        }
        if (stdDev < 35f) {
            return SignalQuality(QualityLevel.POOR, 30, "Low Optical Amplitude")
        }
        if (peakCount in 4..14) {
            return if (stdDev in 50f..1500f) {
                SignalQuality(QualityLevel.EXCELLENT, 95, "Strong Optical PPG")
            } else {
                SignalQuality(QualityLevel.GOOD, 85, "Good Pulse Signal")
            }
        }
        if (peakCount > 16) {
            return SignalQuality(QualityLevel.FAIR, 50, "Motion Artifacts Detected")
        }
        return SignalQuality(QualityLevel.FAIR, 65, "Stabilizing Signal")
    }

    fun reset() {
        peakTimestamps.clear()
        lastPeakTime = 0L
        runningMean = 0f
        runningVariance = 100f
        lastSlope = 0f
    }
}
