package com.example.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.OptiPulseApplication
import com.example.data.db.OpticalReadingEntity
import com.example.data.db.SessionEntity
import com.example.data.export.CsvExporter
import com.example.data.model.AppSettings
import com.example.data.model.InputChannelMode
import com.example.data.model.NormalizationMode
import com.example.data.model.OpticalSample
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as OptiPulseApplication
    private val bleManager = app.bleManager
    private val sensorProcessor = app.sensorProcessor
    private val modelManager = app.modelManager
    private val inferenceEngine = app.inferenceEngine
    private val db = app.database
    val emergencyManager = app.emergencyManager
    val demoSimulator = app.demoSimulator

    // BLE states
    val connectionState = bleManager.connectionState
    val discoveredDevices = bleManager.discoveredDevices
    val packetRateHz = bleManager.packetRateHz
    val lastPacketTimestampMs = bleManager.lastPacketTimestampMs

    // Emergency & Demo States
    val emergencyState = emergencyManager.emergencyState
    val demoState = demoSimulator.demoState

    // Patch Battery Level: 0.9% when disconnected, real/simulated level when connected
    val patchBatteryLevel: StateFlow<Float> = kotlinx.coroutines.flow.combine(
        bleManager.patchBatteryLevel,
        bleManager.connectionState,
        demoSimulator.demoState
    ) { bleBattery, conn, demo ->
        if (demo.isActive && demo.simulatedBattery != null) {
            demo.simulatedBattery
        } else if (conn !is com.example.data.ble.BleConnectionState.Connected) {
            0.9f
        } else {
            bleBattery
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, 0.9f)

    // Sensor & Waveform states
    val bpm = sensorProcessor.bpm
    val signalQuality = sensorProcessor.signalQuality
    val ppgWaveform = sensorProcessor.ppgWaveform
    val irWaveform = sensorProcessor.irWaveform
    val latestSample = sensorProcessor.latestSample
    val totalSamplesProcessed = sensorProcessor.totalSamplesProcessed

    // AI Model states
    val modelsList = modelManager.models
    val activeModel = modelManager.activeModel
    val predictionResult = inferenceEngine.predictionResult
    val inferenceStatus = inferenceEngine.inferenceStatus

    // Database Sessions Flow
    val allSessions = db.sessionDao().getAllSessions().stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    // Session Recording State
    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _currentSessionId = MutableStateFlow<Long?>(null)
    val currentSessionId: StateFlow<Long?> = _currentSessionId.asStateFlow()

    private val _recordingDurationSec = MutableStateFlow(0)
    val recordingDurationSec: StateFlow<Int> = _recordingDurationSec.asStateFlow()

    private val recordedReadingsBuffer = mutableListOf<OpticalReadingEntity>()
    private var recordingStartTime = 0L
    private var bpmSum = 0L
    private var bpmCount = 0

    // Settings
    private val _appSettings = MutableStateFlow(AppSettings())
    val appSettings: StateFlow<AppSettings> = _appSettings.asStateFlow()

    // UI Toast / Message Event
    private val _uiEventMessage = MutableStateFlow<String?>(null)
    val uiEventMessage: StateFlow<String?> = _uiEventMessage.asStateFlow()

    init {
        // Collect samples during recording
        viewModelScope.launch {
            sensorProcessor.latestSample.collect { sample ->
                if (_isRecording.value && sample != null && _currentSessionId.value != null) {
                    recordSampleToSession(sample)
                }
            }
        }
    }

    fun isBluetoothSupported(): Boolean = bleManager.isBluetoothSupported()
    fun isBluetoothEnabled(): Boolean = bleManager.isBluetoothEnabled()

    fun startBleScan() {
        bleManager.startScan()
    }

    fun stopBleScan() {
        bleManager.stopScan()
    }

    fun connectDevice(address: String) {
        bleManager.connect(address)
    }

    fun disconnectBle() {
        bleManager.disconnect()
        sensorProcessor.reset()
    }

    fun startRecordingSession() {
        if (_isRecording.value) return
        viewModelScope.launch(Dispatchers.IO) {
            recordingStartTime = System.currentTimeMillis()
            bpmSum = 0L
            bpmCount = 0
            recordedReadingsBuffer.clear()

            val session = SessionEntity(
                startTime = recordingStartTime,
                sampleCount = 0,
                averageBpm = 0,
                activeModelName = activeModel.value?.fileName
            )
            val sessionId = db.sessionDao().insertSession(session)
            _currentSessionId.value = sessionId
            _isRecording.value = true
            _recordingDurationSec.value = 0

            // Timer loop for recording duration
            launch {
                while (_isRecording.value) {
                    kotlinx.coroutines.delay(1000L)
                    _recordingDurationSec.value = ((System.currentTimeMillis() - recordingStartTime) / 1000).toInt()
                }
            }
        }
    }

    private suspend fun recordSampleToSession(sample: OpticalSample) {
        val sessionId = _currentSessionId.value ?: return
        val currentPred = predictionResult.value?.value

        val reading = OpticalReadingEntity(
            sessionId = sessionId,
            timestampUs = sample.timestampUs,
            heartOn = sample.heartOn,
            heartOff = sample.heartOff,
            heartDiff = sample.heartDiff,
            irOn = sample.irOn,
            irOff = sample.irOff,
            irDiff = sample.irDiff,
            predictedGlucose = currentPred,
            recordedAt = sample.receivedEpochMs
        )

        val currentBpm = bpm.value
        if (currentBpm != null && currentBpm > 0) {
            bpmSum += currentBpm
            bpmCount++
        }

        synchronized(recordedReadingsBuffer) {
            recordedReadingsBuffer.add(reading)
            // Batch insert every 25 samples
            if (recordedReadingsBuffer.size >= 25) {
                val batch = recordedReadingsBuffer.toList()
                recordedReadingsBuffer.clear()
                viewModelScope.launch(Dispatchers.IO) {
                    db.sessionDao().insertReadings(batch)
                }
            }
        }
    }

    fun stopRecordingSession() {
        if (!_isRecording.value) return
        val sessionId = _currentSessionId.value ?: return

        viewModelScope.launch(Dispatchers.IO) {
            _isRecording.value = false

            // Flush remaining buffer
            synchronized(recordedReadingsBuffer) {
                if (recordedReadingsBuffer.isNotEmpty()) {
                    val batch = recordedReadingsBuffer.toList()
                    recordedReadingsBuffer.clear()
                    launch { db.sessionDao().insertReadings(batch) }
                }
            }

            val endTime = System.currentTimeMillis()
            val totalReadings = db.sessionDao().getReadingsForSession(sessionId)
            val avgBpm = if (bpmCount > 0) (bpmSum / bpmCount).toInt() else 0

            val existing = db.sessionDao().getSessionById(sessionId)
            if (existing != null) {
                val updated = existing.copy(
                    endTime = endTime,
                    sampleCount = totalReadings.size,
                    averageBpm = avgBpm
                )
                db.sessionDao().updateSession(updated)
            }

            _currentSessionId.value = null
            _uiEventMessage.value = "Session saved (${totalReadings.size} samples, avg $avgBpm BPM)"
        }
    }

    fun deleteSession(session: SessionEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            db.sessionDao().deleteSession(session)
            _uiEventMessage.value = "Session deleted"
        }
    }

    fun clearAllSessions() {
        viewModelScope.launch(Dispatchers.IO) {
            db.sessionDao().clearAll()
            _uiEventMessage.value = "All session records cleared"
        }
    }

    fun exportSessionCsv(context: Context, sessionId: Long, onShareIntentReady: (Intent) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = CsvExporter.exportSessionToCsv(context, sessionId)
            result.onSuccess { file ->
                val intent = CsvExporter.createShareIntent(context, file)
                withContext(Dispatchers.Main) {
                    onShareIntentReady(intent)
                }
            }.onFailure { err ->
                withContext(Dispatchers.Main) {
                    _uiEventMessage.value = "CSV Export failed: ${err.localizedMessage}"
                }
            }
        }
    }

    fun importModel(uri: Uri, displayFileName: String) {
        viewModelScope.launch {
            val result = modelManager.importModelFromUri(uri, displayFileName)
            result.onSuccess {
                _uiEventMessage.value = "Model imported: ${it.fileName}"
            }.onFailure { err ->
                _uiEventMessage.value = "Model import failed: ${err.localizedMessage}"
            }
        }
    }

    fun setActiveModel(modelId: String, activate: Boolean) {
        modelManager.setActiveModel(modelId, activate)
    }

    fun updateModelConfig(
        modelId: String,
        windowLength: Int,
        channelMode: InputChannelMode,
        normalization: NormalizationMode,
        unit: String
    ) {
        modelManager.updateModelConfig(modelId, windowLength, channelMode, normalization, unit)
        _uiEventMessage.value = "Model configuration updated"
    }

    fun deleteModel(modelId: String) {
        modelManager.deleteModel(modelId)
        _uiEventMessage.value = "Model removed"
    }

    fun updateSettings(settings: AppSettings) {
        _appSettings.value = settings
        bleManager.autoReconnectEnabled = settings.autoReconnect
        bleManager.targetDeviceName = settings.targetDeviceName
        sensorProcessor.invertPpg = settings.invertPpgWaveform
        emergencyManager.contacts = settings.emergencyContacts
    }

    fun updateEmergencyContacts(contacts: com.example.data.model.EmergencyContacts) {
        val updated = _appSettings.value.copy(emergencyContacts = contacts)
        updateSettings(updated)
        _uiEventMessage.value = "Emergency contacts saved"
    }

    fun startDemo(scenario: com.example.domain.DemoScenario) {
        demoSimulator.startDemo(scenario)
    }

    fun stopDemo() {
        demoSimulator.stopDemo()
    }

    fun confirmEmergencyCallNow() {
        emergencyManager.userConfirmCallNow()
    }

    fun cancelEmergency() {
        emergencyManager.cancelEmergency()
    }

    fun clearUiMessage() {
        _uiEventMessage.value = null
    }
}
