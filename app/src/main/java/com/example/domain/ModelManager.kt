package com.example.domain

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.data.model.InputChannelMode
import com.example.data.model.ModelMetadata
import com.example.data.model.NormalizationMode
import com.example.data.model.TensorInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.tensorflow.lite.Interpreter
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.channels.FileChannel
import java.util.UUID

class ModelManager(private val context: Context) {

    companion object {
        private const val TAG = "ModelManager"
        private const val PREFS_NAME = "optipulse_models_pref"
        private const val KEY_MODELS_JSON = "models_list_json"
        private const val KEY_ACTIVE_MODEL_ID = "active_model_id"
        private const val MODELS_DIR_NAME = "models"
    }

    private val modelsDir = File(context.filesDir, MODELS_DIR_NAME).apply {
        if (!exists()) mkdirs()
    }

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _models = MutableStateFlow<List<ModelMetadata>>(emptyList())
    val models: StateFlow<List<ModelMetadata>> = _models.asStateFlow()

    private val _activeModel = MutableStateFlow<ModelMetadata?>(null)
    val activeModel: StateFlow<ModelMetadata?> = _activeModel.asStateFlow()

    init {
        loadModelsFromDisk()
    }

    private fun loadModelsFromDisk() {
        val jsonStr = prefs.getString(KEY_MODELS_JSON, null)
        val activeId = prefs.getString(KEY_ACTIVE_MODEL_ID, null)

        val list = mutableListOf<ModelMetadata>()
        if (!jsonStr.isNullOrEmpty()) {
            try {
                val array = JSONArray(jsonStr)
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val metadata = parseMetadataFromJson(obj)
                    if (File(metadata.localFilePath).exists()) {
                        list.add(metadata)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to parse saved models: ${e.message}")
            }
        }

        // If no user models exist, check if we have a sample model asset
        if (list.isEmpty()) {
            copyDefaultBaselineModelIfPresent(list)
        }

        _models.value = list
        _activeModel.value = list.firstOrNull { it.id == activeId && it.isActive }
    }

    private fun copyDefaultBaselineModelIfPresent(list: MutableList<ModelMetadata>) {
        try {
            val assetName = "models/optical_glucose_baseline.tflite"
            val inputStream = context.assets.open(assetName)
            val destFile = File(modelsDir, "optical_glucose_baseline.tflite")
            FileOutputStream(destFile).use { out ->
                inputStream.copyTo(out)
            }
            val inspected = inspectModelFile(destFile, "optical_glucose_baseline.tflite")
            if (inspected != null) {
                list.add(inspected)
                saveModelsToDisk(list)
            }
        } catch (e: Exception) {
            // Asset not bundled yet; user can import .tflite via file picker
            Log.d(TAG, "No bundled asset model found (${e.message}), ready for user import.")
        }
    }

    suspend fun importModelFromUri(uri: Uri, displayFileName: String): Result<ModelMetadata> =
        withContext(Dispatchers.IO) {
            try {
                val safeFileName = displayFileName.replace("[^a-zA-Z0-9._-]".toRegex(), "_")
                val uniqueFileName = "${System.currentTimeMillis()}_$safeFileName"
                val destFile = File(modelsDir, uniqueFileName)

                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(destFile).use { output ->
                        input.copyTo(output)
                    }
                } ?: return@withContext Result.failure(Exception("Could not open file input stream"))

                val metadata = inspectModelFile(destFile, displayFileName)
                    ?: return@withContext Result.failure(Exception("Failed to inspect TFLite tensors or model is corrupt"))

                val current = _models.value.toMutableList()
                current.add(metadata)
                saveModelsToDisk(current)
                _models.value = current

                Result.success(metadata)
            } catch (e: Exception) {
                Log.e(TAG, "Error importing model: ${e.message}", e)
                Result.failure(e)
            }
        }

    fun inspectModelFile(file: File, displayFileName: String): ModelMetadata? {
        var interpreter: Interpreter? = null
        try {
            val fileChannel = FileInputStream(file).channel
            val byteBuffer = fileChannel.map(FileChannel.MapMode.READ_ONLY, 0, file.length())

            val options = Interpreter.Options().apply {
                setNumThreads(2)
            }
            interpreter = Interpreter(byteBuffer, options)

            val inputTensors = mutableListOf<TensorInfo>()
            for (i in 0 until interpreter.inputTensorCount) {
                val tensor = interpreter.getInputTensor(i)
                val shape = tensor.shape().toList()
                val qParams = tensor.quantizationParams()
                inputTensors.add(
                    TensorInfo(
                        index = i,
                        name = tensor.name() ?: "input_$i",
                        shape = shape,
                        dataType = tensor.dataType().name,
                        scale = qParams.scale,
                        zeroPoint = qParams.zeroPoint
                    )
                )
            }

            val outputTensors = mutableListOf<TensorInfo>()
            for (i in 0 until interpreter.outputTensorCount) {
                val tensor = interpreter.getOutputTensor(i)
                val shape = tensor.shape().toList()
                val qParams = tensor.quantizationParams()
                outputTensors.add(
                    TensorInfo(
                        index = i,
                        name = tensor.name() ?: "output_$i",
                        shape = shape,
                        dataType = tensor.dataType().name,
                        scale = qParams.scale,
                        zeroPoint = qParams.zeroPoint
                    )
                )
            }

            // Deduce input window length from tensor shape
            // Common shapes: [1, 100, 1], [1, 128], [100, 2]
            var windowLength = 100
            var channelMode = InputChannelMode.IR_DIFF_ONLY
            if (inputTensors.isNotEmpty()) {
                val shape = inputTensors[0].shape
                if (shape.size >= 2) {
                    val possibleDim = shape.firstOrNull { it > 10 } ?: shape[1]
                    if (possibleDim in 10..512) {
                        windowLength = possibleDim
                    }
                    if (shape.last() == 2) {
                        channelMode = InputChannelMode.HEART_AND_IR_DIFF
                    }
                }
            }

            val id = UUID.randomUUID().toString()
            return ModelMetadata(
                id = id,
                fileName = displayFileName,
                localFilePath = file.absolutePath,
                fileSizeBytes = file.length(),
                dateAddedMs = System.currentTimeMillis(),
                isActive = false,
                isCompatible = inputTensors.isNotEmpty() && outputTensors.isNotEmpty(),
                inputTensors = inputTensors,
                outputTensors = outputTensors,
                windowLength = windowLength,
                inputChannelMode = channelMode,
                normalizationMode = NormalizationMode.Z_SCORE,
                outputUnit = "mmol/L",
                statusMessage = "Validated TFLite model (${inputTensors.size} in, ${outputTensors.size} out)"
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load/inspect TFLite model: ${e.message}", e)
            return null
        } finally {
            try {
                interpreter?.close()
            } catch (e: Exception) {
                // Ignore close error
            }
        }
    }

    fun setActiveModel(modelId: String, activate: Boolean) {
        val current = _models.value.toMutableList()
        val index = current.indexOfFirst { it.id == modelId }
        if (index >= 0) {
            // Deactivate others if activating
            val updated = current.map {
                if (it.id == modelId) {
                    it.copy(isActive = activate)
                } else {
                    it.copy(isActive = false)
                }
            }
            saveModelsToDisk(updated)
            _models.value = updated
            _activeModel.value = updated.firstOrNull { it.isActive }
        }
    }

    fun updateModelConfig(
        modelId: String,
        windowLength: Int,
        channelMode: InputChannelMode,
        normalization: NormalizationMode,
        unit: String
    ) {
        val current = _models.value.toMutableList()
        val index = current.indexOfFirst { it.id == modelId }
        if (index >= 0) {
            val updatedItem = current[index].copy(
                windowLength = windowLength,
                inputChannelMode = channelMode,
                normalizationMode = normalization,
                outputUnit = unit
            )
            current[index] = updatedItem
            saveModelsToDisk(current)
            _models.value = current
            if (updatedItem.isActive) {
                _activeModel.value = updatedItem
            }
        }
    }

    fun deleteModel(modelId: String) {
        val current = _models.value.toMutableList()
        val item = current.firstOrNull { it.id == modelId }
        if (item != null) {
            try {
                File(item.localFilePath).delete()
            } catch (e: Exception) {
                Log.w(TAG, "Could not delete model file: ${e.message}")
            }
            current.remove(item)
            saveModelsToDisk(current)
            _models.value = current
            if (_activeModel.value?.id == modelId) {
                _activeModel.value = null
            }
        }
    }

    private fun saveModelsToDisk(list: List<ModelMetadata>) {
        val array = JSONArray()
        for (item in list) {
            array.put(serializeMetadataToJson(item))
        }
        val activeId = list.firstOrNull { it.isActive }?.id
        prefs.edit()
            .putString(KEY_MODELS_JSON, array.toString())
            .putString(KEY_ACTIVE_MODEL_ID, activeId)
            .apply()
    }

    private fun serializeMetadataToJson(m: ModelMetadata): JSONObject {
        val obj = JSONObject()
        obj.put("id", m.id)
        obj.put("fileName", m.fileName)
        obj.put("localFilePath", m.localFilePath)
        obj.put("fileSizeBytes", m.fileSizeBytes)
        obj.put("dateAddedMs", m.dateAddedMs)
        obj.put("isActive", m.isActive)
        obj.put("isCompatible", m.isCompatible)
        obj.put("windowLength", m.windowLength)
        obj.put("inputChannelMode", m.inputChannelMode.name)
        obj.put("normalizationMode", m.normalizationMode.name)
        obj.put("outputUnit", m.outputUnit)
        obj.put("statusMessage", m.statusMessage)

        val inArray = JSONArray()
        for (t in m.inputTensors) {
            val tObj = JSONObject()
            tObj.put("index", t.index)
            tObj.put("name", t.name)
            tObj.put("shape", JSONArray(t.shape))
            tObj.put("dataType", t.dataType)
            tObj.put("scale", t.scale.toDouble())
            tObj.put("zeroPoint", t.zeroPoint)
            inArray.put(tObj)
        }
        obj.put("inputTensors", inArray)

        val outArray = JSONArray()
        for (t in m.outputTensors) {
            val tObj = JSONObject()
            tObj.put("index", t.index)
            tObj.put("name", t.name)
            tObj.put("shape", JSONArray(t.shape))
            tObj.put("dataType", t.dataType)
            tObj.put("scale", t.scale.toDouble())
            tObj.put("zeroPoint", t.zeroPoint)
            outArray.put(tObj)
        }
        obj.put("outputTensors", outArray)
        return obj
    }

    private fun parseMetadataFromJson(obj: JSONObject): ModelMetadata {
        val inArray = obj.optJSONArray("inputTensors")
        val inputTensors = mutableListOf<TensorInfo>()
        if (inArray != null) {
            for (i in 0 until inArray.length()) {
                val t = inArray.getJSONObject(i)
                val shapeJson = t.optJSONArray("shape")
                val shape = mutableListOf<Int>()
                if (shapeJson != null) {
                    for (s in 0 until shapeJson.length()) {
                        shape.add(shapeJson.getInt(s))
                    }
                }
                inputTensors.add(
                    TensorInfo(
                        index = t.optInt("index", i),
                        name = t.optString("name", "in_$i"),
                        shape = shape,
                        dataType = t.optString("dataType", "FLOAT32"),
                        scale = t.optDouble("scale", 0.0).toFloat(),
                        zeroPoint = t.optInt("zeroPoint", 0)
                    )
                )
            }
        }

        val outArray = obj.optJSONArray("outputTensors")
        val outputTensors = mutableListOf<TensorInfo>()
        if (outArray != null) {
            for (i in 0 until outArray.length()) {
                val t = outArray.getJSONObject(i)
                val shapeJson = t.optJSONArray("shape")
                val shape = mutableListOf<Int>()
                if (shapeJson != null) {
                    for (s in 0 until shapeJson.length()) {
                        shape.add(shapeJson.getInt(s))
                    }
                }
                outputTensors.add(
                    TensorInfo(
                        index = t.optInt("index", i),
                        name = t.optString("name", "out_$i"),
                        shape = shape,
                        dataType = t.optString("dataType", "FLOAT32"),
                        scale = t.optDouble("scale", 0.0).toFloat(),
                        zeroPoint = t.optInt("zeroPoint", 0)
                    )
                )
            }
        }

        return ModelMetadata(
            id = obj.getString("id"),
            fileName = obj.getString("fileName"),
            localFilePath = obj.getString("localFilePath"),
            fileSizeBytes = obj.optLong("fileSizeBytes", 0L),
            dateAddedMs = obj.optLong("dateAddedMs", System.currentTimeMillis()),
            isActive = obj.optBoolean("isActive", false),
            isCompatible = obj.optBoolean("isCompatible", true),
            inputTensors = inputTensors,
            outputTensors = outputTensors,
            windowLength = obj.optInt("windowLength", 100),
            inputChannelMode = try {
                InputChannelMode.valueOf(obj.optString("inputChannelMode", InputChannelMode.IR_DIFF_ONLY.name))
            } catch (e: Exception) {
                InputChannelMode.IR_DIFF_ONLY
            },
            normalizationMode = try {
                NormalizationMode.valueOf(obj.optString("normalizationMode", NormalizationMode.Z_SCORE.name))
            } catch (e: Exception) {
                NormalizationMode.Z_SCORE
            },
            outputUnit = obj.optString("outputUnit", "mmol/L"),
            statusMessage = obj.optString("statusMessage", "Loaded")
        )
    }
}
