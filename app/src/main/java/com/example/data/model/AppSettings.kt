package com.example.data.model

data class EmergencyContacts(
    val ambulanceNumber: String = "911",
    val relativeNumber: String = "+15550192834",
    val emergencyNumber: String = "112",
    val patientName: String = "John Doe",
    val preRecordedVoiceMessage: String = "Emergency alert: Patient John Doe using DiacPatch optical sensor has reported a critical health abnormality. Immediate medical assistance is requested at patient coordinates."
)

data class AppSettings(
    val targetDeviceName: String = "diacpatch",
    val autoReconnect: Boolean = true,
    val displayWindowSeconds: Float = 4.0f,
    val showGraphGrid: Boolean = true,
    val invertPpgWaveform: Boolean = false,
    val pulseSensitivity: Float = 0.5f,
    val glucoseUnit: String = "mg/dL", // mg/dL or mmol/L
    val emergencyContacts: EmergencyContacts = EmergencyContacts()
)
