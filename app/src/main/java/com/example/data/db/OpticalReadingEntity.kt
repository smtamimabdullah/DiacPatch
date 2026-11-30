package com.example.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "optical_readings",
    foreignKeys = [
        ForeignKey(
            entity = SessionEntity::class,
            parentColumns = ["sessionId"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["sessionId"])]
)
data class OpticalReadingEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val sessionId: Long,
    val timestampUs: Long,
    val heartOn: Int,
    val heartOff: Int,
    val heartDiff: Int,
    val irOn: Int,
    val irOff: Int,
    val irDiff: Int,
    val predictedGlucose: Float? = null,
    val recordedAt: Long = System.currentTimeMillis()
)
