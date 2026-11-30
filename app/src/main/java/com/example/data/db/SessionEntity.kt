package com.example.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "sessions")
data class SessionEntity(
    @PrimaryKey(autoGenerate = true)
    val sessionId: Long = 0,
    val startTime: Long,
    val endTime: Long = 0,
    val sampleCount: Int = 0,
    val averageBpm: Int = 0,
    val activeModelName: String? = null,
    val notes: String = ""
)
