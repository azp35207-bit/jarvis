package com.godeye.jarvis.ui

import android.app.Application
import android.content.Intent
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.godeye.jarvis.ai.JarvisBrain
import com.godeye.jarvis.data.AppSettings
import com.godeye.jarvis.data.CameraDevice
import com.godeye.jarvis.data.ChatMessage
import com.godeye.jarvis.data.SettingsRepository
import com.godeye.jarvis.data.SystemMetrics
import com.godeye.jarvis.pc.PcBridgeClient
import com.godeye.jarvis.service.JarvisVoiceService
import com.godeye.jarvis.system.SystemMonitor
import com.godeye.jarvis.voice.VoiceEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = SettingsRepository(app)
    private val brain = JarvisBrain()
    private val pcClient = PcBridgeClient()
    val voiceEngine = VoiceEngine(app)

    val settings: StateFlow<AppSettings> = repo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val cameras: StateFlow<List<CameraDevice>> = repo.camerasFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _messages = MutableStateFlow(
        listOf(
            ChatMessage(
                text = "JARVIS GOD EYE başlatıldı. Türkçe sesli veya yazılı komut verebilirsiniz. Uyandırma kelimesi için Ayarlar'dan 'Her Zaman Dinle'yi açın.",
                isUser = false,
                timestamp = now()
            )
        )
    )
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _metrics = MutableStateFlow(SystemMonitor.getMetrics(app))
    val metrics: StateFlow<SystemMetrics> = _metrics.asStateFlow()

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _pcStatus = MutableStateFlow("Bağlı Değil")
    val pcStatus: StateFlow<String> = _pcStatus.asStateFlow()

    private val _wakeServiceActive = MutableStateFlow(false)
    val wakeServiceActive: StateFlow<Boolean> = _wakeServiceActive.asStateFlow()

    // RTSP player state
    private val _playingCamera = MutableStateFlow<CameraDevice?>(null)
    val playingCamera: StateFlow<CameraDevice?> = _playingCamera.asStateFlow()

    // Pending code execution confirmation
    private val _pendingCode = MutableStateFlow<PendingCodeExec?>(null)
    val pendingCode: StateFlow<PendingCodeExec?> = _pendingCode.asStateFlow()

    data class PendingCodeExec(
        val language: String,
        val code: String,
        val action: String
    )

    fun refreshMetrics() {
        _metrics.value = SystemMonitor.getMetrics(getApplication())
    }

    fun setListening(active: Boolean) {
        _isListening.value = active
    }

    fun submitCommand(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return

        val lower = clean.lowercase(Locale("tr", "TR"))
        if (lower == settings.value.sleepCommand.lowercase(Locale("tr", "TR"))) {
            _isListening.value = false
            appendBot("Dinleme modu kapatıldı. Uyku moduna geçiyorum.")
            return
        }

        // Kod çalıştırma isteği yakalama (güvenli onay ile)
        val codeMatch = detectCodeRequest(clean)
        if (codeMatch != null) {
            _messages.value = _messages.value + ChatMessage(text = clean, isUser = true, timestamp = now())
            _pendingCode.value = codeMatch
            appendBot("Kod çalıştırma isteği alındı. Onay vermeden Windows bilgisayarda çalıştırılmayacak. Onaylıyor musunuz?")
            return
        }

        _messages.value = _messages.value + ChatMessage(text = clean, isUser = true, timestamp = now())
        refreshMetrics()

        viewModelScope.launch {
            val reply = brain.respond(clean, _messages.value, settings.value, _metrics.value)
            appendBot(reply)
        }
    }

    private fun detectCodeRequest(text: String): PendingCodeExec? {
        val lower = text.lowercase(Locale("tr", "TR"))
        // Basit kalıplar: "python çalıştır: ...", "kod çalıştır ...", "powershell: ..."
        val patterns = listOf(
            Regex("""(?:python|py)\s*(?:kodu?\s*)?(?:çalıştır|run)\s*[:：]?\s*(.+)""", RegexOption.IGNORE_CASE),
            Regex("""(?:powershell|ps)\s*(?:kodu?\s*)?(?:çalıştır|run)\s*[:：]?\s*(.+)""", RegexOption.IGNORE_CASE),
            Regex("""(?:cmd|komut)\s*(?:çalıştır|run)\s*[:：]?\s*(.+)""", RegexOption.IGNORE_CASE),
            Regex("""kod\s*çalıştır\s*[:：]?\s*(.+)""", RegexOption.IGNORE_CASE),
        )
        for ((idx, pat) in patterns.withIndex()) {
            val m = pat.find(text)
            if (m != null) {
                val code = m.groupValues.getOrNull(1)?.trim().orEmpty()
                if (code.isBlank()) continue
                val (lang, action) = when {
                    idx == 0 || lower.contains("python") || lower.startsWith("py") -> "python" to "run_python"
                    idx == 1 || lower.contains("powershell") || lower.contains("ps ") -> "powershell" to "run_powershell"
                    idx == 2 || lower.contains("cmd") -> "cmd" to "run_cmd"
                    else -> "python" to "run_python"
                }
                return PendingCodeExec(lang, code, action)
            }
        }
        return null
    }

    fun confirmCodeExecution() {
        val pending = _pendingCode.value ?: return
        _pendingCode.value = null
        val s = settings.value
        viewModelScope.launch {
            appendBot("Kod Windows bilgisayara gönderiliyor (${pending.language})...")
            pcClient.sendCommand(s.pcHostIp, s.pcPort, s.pcPairingToken, pending.action, pending.code, pending.language)
                .onSuccess { result ->
                    appendBot("Sonuç:\n$result")
                }
                .onFailure { e ->
                    appendBot("Kod çalıştırma başarısız: ${e.localizedMessage}")
                }
        }
    }

    fun cancelCodeExecution() {
        _pendingCode.value = null
        appendBot("Kod çalıştırma iptal edildi.")
    }

    private fun appendBot(text: String) {
        _messages.value = _messages.value + ChatMessage(text = text, isUser = false, timestamp = now())
        voiceEngine.speak(text, settings.value.speechRate, settings.value.preferFemaleVoice)
    }

    fun addCamera(name: String, rtspUrl: String, onvifHost: String) {
        if (name.isBlank() || rtspUrl.isBlank()) return
        val updated = cameras.value + CameraDevice(
            UUID.randomUUID().toString(),
            name.trim(),
            rtspUrl.trim(),
            onvifHost.trim()
        )
        viewModelScope.launch { repo.saveCameras(updated) }
    }

    fun removeCamera(id: String) {
        val updated = cameras.value.filterNot { it.id == id }
        viewModelScope.launch { repo.saveCameras(updated) }
    }

    fun playCamera(cam: CameraDevice) {
        _playingCamera.value = cam
    }

    fun stopCameraPlayer() {
        _playingCamera.value = null
    }

    fun saveSettings(newSettings: AppSettings) {
        viewModelScope.launch { repo.saveSettings(newSettings) }
    }

    fun checkPcConnection() {
        val s = settings.value
        _pcStatus.value = "Bağlanıyor..."
        viewModelScope.launch {
            pcClient.ping(s.pcHostIp, s.pcPort, s.pcPairingToken)
                .onSuccess { _pcStatus.value = "Bağlı ($it)" }
                .onFailure { _pcStatus.value = "Bağlantı Hatası: ${it.localizedMessage}" }
        }
    }

    fun sendPcAction(action: String) {
        val s = settings.value
        viewModelScope.launch {
            pcClient.sendCommand(s.pcHostIp, s.pcPort, s.pcPairingToken, action)
                .onSuccess { appendBot("Bilgisayara '$action' komutu gönderildi.") }
                .onFailure { appendBot("PC komutu başarısız: ${it.localizedMessage}") }
        }
    }

    fun startWakeService() {
        val ctx = getApplication<Application>()
        val intent = Intent(ctx, JarvisVoiceService::class.java).apply {
            action = JarvisVoiceService.ACTION_START
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ContextCompat.startForegroundService(ctx, intent)
            } else {
                ctx.startService(intent)
            }
            _wakeServiceActive.value = true
            appendBot("Uyandırma kelimesi dinleme başlatıldı. Kelime: \"${settings.value.wakeWord}\"")
        } catch (e: Exception) {
            appendBot("Servis başlatılamadı: ${e.localizedMessage}")
        }
    }

    fun stopWakeService() {
        val ctx = getApplication<Application>()
        val intent = Intent(ctx, JarvisVoiceService::class.java).apply {
            action = JarvisVoiceService.ACTION_STOP
        }
        ctx.startService(intent)
        _wakeServiceActive.value = false
        appendBot("Uyandırma kelimesi dinleme durduruldu.")
    }

    fun onWakeWordDetected(spoken: String) {
        appendBot("Uyandırma kelimesi algılandı: \"$spoken\". Dinliyorum...")
        _isListening.value = true
    }

    private fun now(): String = SimpleDateFormat("HH:mm", Locale("tr", "TR")).format(Date())

    override fun onCleared() {
        super.onCleared()
        voiceEngine.shutdown()
    }
}
