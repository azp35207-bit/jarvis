package com.godeye.jarvis.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "jarvis_settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val WAKE_WORD = stringPreferencesKey("wake_word")
        val SLEEP_CMD = stringPreferencesKey("sleep_cmd")
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
        val FEMALE_VOICE = booleanPreferencesKey("female_voice")
        val AI_ENDPOINT = stringPreferencesKey("ai_endpoint")
        val AI_API_KEY = stringPreferencesKey("ai_api_key")
        val PC_IP = stringPreferencesKey("pc_ip")
        val PC_PORT = intPreferencesKey("pc_port")
        val PC_TOKEN = stringPreferencesKey("pc_token")
        val CAMERAS_SERIALIZED = stringPreferencesKey("cameras_serialized")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            wakeWord = prefs[Keys.WAKE_WORD] ?: "jarvis uyan",
            sleepCommand = prefs[Keys.SLEEP_CMD] ?: "dinlemeyi kes",
            speechRate = prefs[Keys.SPEECH_RATE] ?: 1.0f,
            preferFemaleVoice = prefs[Keys.FEMALE_VOICE] ?: true,
            aiEndpointUrl = prefs[Keys.AI_ENDPOINT] ?: "",
            aiApiKey = prefs[Keys.AI_API_KEY] ?: "",
            pcHostIp = prefs[Keys.PC_IP] ?: "",
            pcPort = prefs[Keys.PC_PORT] ?: 8765,
            pcPairingToken = prefs[Keys.PC_TOKEN] ?: ""
        )
    }

    val camerasFlow: Flow<List<CameraDevice>> = context.dataStore.data.map { prefs ->
        val raw = prefs[Keys.CAMERAS_SERIALIZED].orEmpty()
        if (raw.isBlank()) emptyList()
        else raw.split("||").mapNotNull { entry ->
            val p = entry.split("::")
            if (p.size >= 3) CameraDevice(id = p[0], name = p[1], rtspUrl = p[2], onvifHost = p.getOrElse(3) { "" })
            else null
        }
    }

    suspend fun saveSettings(s: AppSettings) {
        context.dataStore.edit { prefs ->
            prefs[Keys.WAKE_WORD] = s.wakeWord
            prefs[Keys.SLEEP_CMD] = s.sleepCommand
            prefs[Keys.SPEECH_RATE] = s.speechRate
            prefs[Keys.FEMALE_VOICE] = s.preferFemaleVoice
            prefs[Keys.AI_ENDPOINT] = s.aiEndpointUrl
            prefs[Keys.AI_API_KEY] = s.aiApiKey
            prefs[Keys.PC_IP] = s.pcHostIp
            prefs[Keys.PC_PORT] = s.pcPort
            prefs[Keys.PC_TOKEN] = s.pcPairingToken
        }
    }

    suspend fun saveCameras(list: List<CameraDevice>) {
        val serialized = list.joinToString("||") { "${it.id}::${it.name}::${it.rtspUrl}::${it.onvifHost}" }
        context.dataStore.edit { it[Keys.CAMERAS_SERIALIZED] = serialized }
    }
}
