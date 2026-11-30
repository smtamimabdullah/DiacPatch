package com.example

import android.app.Application
import com.example.data.ble.BleManager
import com.example.data.db.AppDatabase
import com.example.domain.DemoSimulator
import com.example.domain.EmergencyManager
import com.example.domain.ModelInferenceEngine
import com.example.domain.ModelManager
import com.example.domain.QualityLevel
import com.example.domain.SensorProcessor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class OptiPulseApplication : Application() {

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val database by lazy { AppDatabase.getInstance(this) }
    val bleManager by lazy { BleManager(this) }
    val sensorProcessor by lazy { SensorProcessor(appScope) }
    val modelManager by lazy { ModelManager(this) }
    val inferenceEngine by lazy {
        ModelInferenceEngine(
            scope = appScope,
            modelManager = modelManager,
            sensorProcessor = sensorProcessor
        )
    }

    val emergencyManager by lazy { EmergencyManager(this, appScope) }
    val demoSimulator by lazy { DemoSimulator(appScope, emergencyManager) }

    override fun onCreate() {
        super.onCreate()
        // Wire BLE samples into SensorProcessor
        appScope.launch {
            bleManager.sampleFlow.collect { sample ->
                sensorProcessor.processSample(sample)
            }
        }

        // Real-time health threshold monitor for automated alerts
        appScope.launch {
            sensorProcessor.bpm.collect { bpm ->
                if (bpm != null) {
                    val quality = sensorProcessor.signalQuality.value
                    if (quality.level == QualityLevel.EXCELLENT || quality.level == QualityLevel.GOOD) {
                        if (bpm > 145) {
                            emergencyManager.triggerEmergency("High Heart Rate detected: $bpm BPM exceeding threshold!")
                        } else if (bpm < 42) {
                            emergencyManager.triggerEmergency("Critical Bradycardia: $bpm BPM below safe limit!")
                        }
                    }
                }
            }
        }

        appScope.launch {
            inferenceEngine.predictionResult.collect { pred ->
                if (pred != null) {
                    val value = pred.value
                    if (pred.unit == "mg/dL" && value < 60f) {
                        emergencyManager.triggerEmergency("Critical Hypoglycemia: Glucose at ${String.format("%.1f", value)} mg/dL!")
                    } else if (pred.unit == "mmol/L" && value < 3.3f) {
                        emergencyManager.triggerEmergency("Critical Hypoglycemia: Glucose at ${String.format("%.1f", value)} mmol/L!")
                    }
                }
            }
        }

        // Real-time battery monitoring: Send warning notification on phone if charge drops below 10%
        createBatteryNotificationChannel()
        appScope.launch {
            kotlinx.coroutines.flow.combine(
                bleManager.patchBatteryLevel,
                bleManager.connectionState,
                demoSimulator.demoState
            ) { bleBattery, conn, demo ->
                val isConn = conn is com.example.data.ble.BleConnectionState.Connected
                val level = if (demo.isActive && demo.simulatedBattery != null) demo.simulatedBattery else bleBattery
                Pair(isConn || demo.isActive, level)
            }.collect { (isActive, battery) ->
                if (isActive && battery < 10.0f) {
                    showBatteryLowWarningNotification(battery)
                } else {
                    dismissBatteryLowWarningNotification()
                }
            }
        }
    }

    private fun createBatteryNotificationChannel() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            val channel = android.app.NotificationChannel(
                BATTERY_CHANNEL_ID,
                "DiacPatch Battery Alerts",
                android.app.NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Urgent warning notifications when DiacPatch battery drops below 10%"
                enableVibration(true)
            }
            val nm = getSystemService(android.app.NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    private fun showBatteryLowWarningNotification(battery: Float) {
        val openAppIntent = android.content.Intent(this, MainActivity::class.java).apply {
            flags = android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP or android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = android.app.PendingIntent.getActivity(
            this,
            1,
            openAppIntent,
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or (if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) android.app.PendingIntent.FLAG_IMMUTABLE else 0)
        )

        val notification = androidx.core.app.NotificationCompat.Builder(this, BATTERY_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setContentTitle("⚠️ DiacPatch Low Battery Alert")
            .setContentText("Patch battery is critically low (${String.format(java.util.Locale.US, "%.1f", battery)}%). Charge patch now!")
            .setStyle(
                androidx.core.app.NotificationCompat.BigTextStyle()
                    .bigText("Patch charge has fallen below 10% (${String.format(java.util.Locale.US, "%.1f", battery)}%). Please connect your DiacPatch to the magnetic charger immediately to prevent optical vital sign and glucose monitoring disruption.")
            )
            .setPriority(androidx.core.app.NotificationCompat.PRIORITY_HIGH)
            .setCategory(androidx.core.app.NotificationCompat.CATEGORY_ALARM)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        val nm = getSystemService(android.app.NotificationManager::class.java)
        nm?.notify(BATTERY_NOTIFICATION_ID, notification)
    }

    private fun dismissBatteryLowWarningNotification() {
        val nm = getSystemService(android.app.NotificationManager::class.java)
        nm?.cancel(BATTERY_NOTIFICATION_ID)
    }

    companion object {
        const val BATTERY_CHANNEL_ID = "diacpatch_battery_warning"
        const val BATTERY_NOTIFICATION_ID = 8822
    }
}
