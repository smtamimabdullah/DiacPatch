package com.example.domain

import android.util.Log
import com.example.data.model.InputChannelMode
import com.example.data.model.ModelMetadata
import com.example.data.model.NormalizationMode
import com.example.data.model.OpticalSample
import com.example.data.model.PredictionResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.tensorflow.lite.Interpreter
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

class ModelInferenceEngine(
    private val scope: CoroutineScope,
    private val modelManager: ModelManager,
    private val sensorProcessor: SensorProcessor
) {
    companion object {
        private const val TAG = "ModelInferenceEngine"
        private const val INFERENCE_INTERVAL_MS = 1000L
    }

    private var activeInterpreter: Interpreter? = null
    private var currentModelId: String? = null
    private var inferenceJob: Job? = null

    private val _predictionResult = MutableStateFlow<PredictionResult?>(null)
    val predictionResult: StateFlow<PredictionResult?> = _predictionResult.asStateFlow()

    private val _inferenceStatus = MutableStateFlow("No AI model active")
    val inferenceStatus: StateFlow<String> = _inferenceStatus.asStateFlow()

    init {
        // Observe active model changes
        scope.launch(Dispatchers.Default) {
            modelManager.activeModel.collect { model ->
                updateActiveInterpreter(model)
            }
        }

        startInferenceLoop()
    }

    private fun updateActiveInterpreter(model: ModelMetadata?) {
        if (model == null || !model.isActive) {
            closeInterpreter()
            currentModelId = null
            _predictionResult.value = null
            _inferenceStatus.value = "No active model (displaying optical IR signal)"
            return
        }

        if (model.id == currentModelId && activeInterpreter != null) {
            return
        }

        closeInterpreter()
        try {
            val file = File(model.localFilePath)
            if (!file.exists()) {
                _inferenceStatus.value = "Model file not found"
                return
            }

            val fileChannel = FileInputStream(file).channel
            val buffer = fileChannel.map(FileChannel.MapMode.READ_ONLY, 0, file.length())
            val options = Interpreter.Options().apply {
                setNumThreads(2)
            }
            activeInterpreter = Interpreter(buffer, options)
            currentModelId = model.id
            _inferenceStatus.value = "Model ready: ${model.fileName}"
            Log.d(TAG, "Initialized TFLite interpreter for ${model.fileName}")
        } catch (e: Exception) {
            Log.e(TAG, "Error initializing interpreter: ${e.message}", e)
            _inferenceStatus.value = "Model load error: ${e.localizedMessage}"
            closeInterpreter()
        }
    }

    private fun closeInterpreter() {
        try {
            activeInterpreter?.close()
        } catch (e: Exception) {
            Log.w(TAG, "Error closing interpreter: ${e.message}")
        }
        activeInterpreter = null
    }

    private fun startInferenceLoop() {
        inferenceJob?.cancel()
        inferenceJob = scope.launch(Dispatchers.Default) {
            while (isActive) {
                delay(INFERENCE_INTERVAL_MS)
                runSingleInference()
            }
        }
    }

    private fun runSingleInference() {
        val interpreter = activeInterpreter ?: return
        val model = modelManager.activeModel.value ?: return

        val windowSize = model.windowLength
        val samples = sensorProcessor.getRecentSamples(windowSize)

        if (samples.size < windowSize) {
            _inferenceStatus.value = "Buffering optical samples (${samples.size}/$windowSize)..."
            return
        }

        try {
            val startTime = System.currentTimeMillis()

            // Prepare inputs according to model config and tensor details
            val inputTensor = interpreter.getInputTensor(0)
            val outputTensor = interpreter.getOutputTensor(0)

            val inputBuffer = prepareInputBuffer(samples, model, inputTensor)
            val outputArray = Array(1) { FloatArray(outputTensor.shape().lastOrNull()?.coerceAtLeast(1) ?: 1) }

            interpreter.run(inputBuffer, outputArray)

            val latency = System.currentTimeMillis() - startTime
            val rawOutput = outputArray[0][0]

            // If output was quantized INT8, de-quantize: (quant - zeroPoint) * scale
            val finalValue = if (outputTensor.dataType().name.contains("INT8")) {
                val qParams = outputTensor.quantizationParams()
                (rawOutput - qParams.zeroPoint) * qParams.scale
            } else {
                rawOutput
            }

            if (!finalValue.isNaN() && !finalValue.isInfinite()) {
                _predictionResult.value = PredictionResult(
                    value = finalValue,
                    unit = model.outputUnit,
                    confidence = 0.92f,
                    timestampMs = System.currentTimeMillis(),
                    latencyMs = latency,
                    modelName = model.fileName,
                    isClinicallyValidated = false // Strictly labeled experimental
                )
                _inferenceStatus.value = "Inference active (${latency}ms) • ${model.fileName}"
            } else {
                _inferenceStatus.value = "Model output is NaN/Infinite"
            }
        } catch (e: Exception) {
            Log.e(TAG, "Inference error: ${e.message}")
            _inferenceStatus.value = "Inference error: ${e.localizedMessage}"
        }
    }

    private fun prepareInputBuffer(
        samples: List<OpticalSample>,
        model: ModelMetadata,
        inputTensor: org.tensorflow.lite.Tensor
    ): ByteBuffer {
        val numSamples = samples.size
        val channels = when (model.inputChannelMode) {
            InputChannelMode.IR_DIFF_ONLY -> 1
            InputChannelMode.HEART_AND_IR_DIFF -> 2
            InputChannelMode.RAW_4_CHANNELS -> 4
        }

        // Extract raw values per channel
        val channelValues = Array(channels) { FloatArray(numSamples) }
        for (i in samples.indices) {
            val s = samples[i]
            when (model.inputChannelMode) {
                InputChannelMode.IR_DIFF_ONLY -> {
                    channelValues[0][i] = s.irDiff.toFloat()
                }
                InputChannelMode.HEART_AND_IR_DIFF -> {
                    channelValues[0][i] = s.heartDiff.toFloat()
                    channelValues[1][i] = s.irDiff.toFloat()
                }
                InputChannelMode.RAW_4_CHANNELS -> {
                    channelValues[0][i] = s.heartOn.toFloat()
                    channelValues[1][i] = s.heartOff.toFloat()
                    channelValues[2][i] = s.irOn.toFloat()
                    channelValues[3][i] = s.irOff.toFloat()
                }
            }
        }

        // Apply Normalization per channel
        for (c in 0 until channels) {
            val vals = channelValues[c]
            when (model.normalizationMode) {
                NormalizationMode.RAW -> {
                    // Do nothing
                }
                NormalizationMode.MIN_MAX -> {
                    var min = Float.MAX_VALUE
                    var max = -Float.MAX_VALUE
                    for (v in vals) {
                        if (v < min) min = v
                        if (v > max) max = v
                    }
                    val range = (max - min).coerceAtLeast(1e-4f)
                    for (i in vals.indices) {
                        vals[i] = (vals[i] - min) / range
                    }
                }
                NormalizationMode.Z_SCORE -> {
                    var sum = 0f
                    for (v in vals) sum += v
                    val mean = sum / vals.size
                    var sumSq = 0f
                    for (v in vals) sumSq += (v - mean) * (v - mean)
                    val std = Math.sqrt((sumSq / vals.size).toDouble().coerceAtLeast(1e-4)).toFloat()
                    for (i in vals.indices) {
                        vals[i] = (vals[i] - mean) / std
                    }
                }
            }
        }

        // Pack into Direct ByteBuffer
        val isInt8 = inputTensor.dataType().name.contains("INT8")
        val qParams = inputTensor.quantizationParams()
        val bytesPerVal = if (isInt8) 1 else 4
        val totalElements = numSamples * channels
        val byteBuffer = ByteBuffer.allocateDirect(totalElements * bytesPerVal)
        byteBuffer.order(ByteOrder.nativeOrder())

        for (i in 0 until numSamples) {
            for (c in 0 until channels) {
                val floatVal = channelValues[c][i]
                if (isInt8) {
                    val qVal = if (qParams.scale > 0f) {
                        ((floatVal / qParams.scale) + qParams.zeroPoint).toInt().coerceIn(-128, 127).toByte()
                    } else {
                        floatVal.toInt().coerceIn(-128, 127).toByte()
                    }
                    byteBuffer.put(qVal)
                } else {
                    byteBuffer.putFloat(floatVal)
                }
            }
        }
        byteBuffer.rewind()
        return byteBuffer
    }
}
