package com.example.data.export

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.example.data.db.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CsvExporter {

    suspend fun exportSessionToCsv(context: Context, sessionId: Long): Result<File> = withContext(Dispatchers.IO) {
        try {
            val db = AppDatabase.getInstance(context)
            val session = db.sessionDao().getSessionById(sessionId)
                ?: return@withContext Result.failure(Exception("Session #$sessionId not found"))

            val readings = db.sessionDao().getReadingsForSession(sessionId)
            if (readings.isEmpty()) {
                return@withContext Result.failure(Exception("Session #$sessionId has no recorded optical samples"))
            }

            val exportDir = File(context.cacheDir, "exports").apply {
                if (!exists()) mkdirs()
            }

            val dateStr = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(session.startTime))
            val csvFile = File(exportDir, "DiacPatch_Session_${sessionId}_$dateStr.csv")

            FileWriter(csvFile).use { writer ->
                // Metadata Header comments
                writer.append("# DiacPatch Optical Health Session Export\n")
                writer.append("# Session ID: ${session.sessionId}\n")
                writer.append("# Start Time: ${Date(session.startTime)}\n")
                writer.append("# Sample Count: ${session.sampleCount}\n")
                writer.append("# Average BPM: ${session.averageBpm}\n")
                writer.append("# Active AI Model: ${session.activeModelName ?: "None"}\n")
                writer.append("# Hardware: ESP32-S3 Super Mini diacpatch (12-bit ADC 0-4095)\n")
                writer.append("# Channels: Green LED (GPIO1) + LDR (GPIO4) PPG, IR LED (GPIO2) + Photodiode (GPIO5)\n")
                writer.append("#\n")

                // CSV Column Headers
                writer.append("timestamp_us,heart_on,heart_off,heart_diff,ir_on,ir_off,ir_diff,predicted_glucose,recorded_epoch_ms\n")

                // CSV Data Rows
                for (r in readings) {
                    writer.append("${r.timestampUs},")
                    writer.append("${r.heartOn},")
                    writer.append("${r.heartOff},")
                    writer.append("${r.heartDiff},")
                    writer.append("${r.irOn},")
                    writer.append("${r.irOff},")
                    writer.append("${r.irDiff},")
                    writer.append("${r.predictedGlucose ?: ""},")
                    writer.append("${r.recordedAt}\n")
                }
            }

            Result.success(csvFile)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun createShareIntent(context: Context, file: File): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        return Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "DiacPatch Session Data (${file.name})")
            putExtra(Intent.EXTRA_TEXT, "Exported optical sensor telemetry from DiacPatch App.")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
