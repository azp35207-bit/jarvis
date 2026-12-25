package com.godeye.jarvis.data

data class ChatMessage(
    val id: Long = System.currentTimeMillis(),
    val text: String,
    val isUser: Boolean,
    val timestamp: String
)

data class CameraDevice(
    val id: String,
    val name: String,
    val rtspUrl: String,
    val onvifHost: String = "",
    val isAuthorized: Boolean = true
)

data class SystemMetrics(
    val batteryPercent: Int = 0,
    val isCharging: Boolean = false,
    val ramUsedMb: Long = 0,
    val ramTotalMb: Long = 0,
    val storageFreeGb: Double = 0.0,
    val storageTotalGb: Double = 0.0
)

data class AppSettings(
    val wakeWord: String = "jarvis uyan",
    val sleepCommand: String = "dinlemeyi kes",
    val speechRate: Float = 1.0f,
    val preferFemaleVoice: Boolean = true,
    val aiEndpointUrl: String = "",
    val aiApiKey: String = "",
    val pcHostIp: String = "",
    val pcPort: Int = 8765,
    val pcPairingToken: String = ""
)
