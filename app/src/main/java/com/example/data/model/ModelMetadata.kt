package com.example.data.model

enum class InputChannelMode(val label: String) {
    IR_DIFF_ONLY("IR Differential (1 Channel)"),
    HEART_AND_IR_DIFF("Heart + IR Differential (2 Channels)"),
    RAW_4_CHANNELS("All 4 Optical Channels")
}

enum class NormalizationMode(val label: String) {
    RAW("Raw ADC Differential"),
    MIN_MAX("Min-Max Normalized [0, 1]"),
    Z_SCORE("Z-Score Standardized (μ=0, σ=1)")
}

data class TensorInfo(
    val index: Int,
    val name: String,
    val shape: List<Int>,
    val dataType: String,
    val scale: Float = 0f,
    val zeroPoint: Int = 0
)

data class ModelMetadata(
    val id: String,
    val fileName: String,
    val localFilePath: String,
    val fileSizeBytes: Long,
    val dateAddedMs: Long = System.currentTimeMillis(),
    val isActive: Boolean = false,
    val isCompatible: Boolean = true,
    val inputTensors: List<TensorInfo> = emptyList(),
    val outputTensors: List<TensorInfo> = emptyList(),
    val windowLength: Int = 100,
    val inputChannelMode: InputChannelMode = InputChannelMode.IR_DIFF_ONLY,
    val normalizationMode: NormalizationMode = NormalizationMode.Z_SCORE,
    val outputUnit: String = "mmol/L",
    val statusMessage: String = "Ready for on-device inference"
)

data class PredictionResult(
    val value: Float,
    val unit: String,
    val confidence: Float? = null,
    val timestampMs: Long = System.currentTimeMillis(),
    val latencyMs: Long = 0,
    val modelName: String = "",
    val isClinicallyValidated: Boolean = false
)
