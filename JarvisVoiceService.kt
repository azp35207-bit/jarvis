package com.godeye.jarvis.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.app.NotificationCompat
import com.godeye.jarvis.MainActivity
import com.godeye.jarvis.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Always-on (sürekli) uyandırma kelimesi dinleme servisi.
 * Android SpeechRecognizer ile kısmi sonuçları dinler.
 * Gerçek ultra-düşük güç için Porcupine gibi native model gerekir;
 * bu sürüm pratik ve izinlere uygun sürekli dinleme sağlar.
 */
class JarvisVoiceService : Service() {

    companion object {
        const val CHANNEL_ID = "jarvis_mic_channel"
        const val NOTIF_ID = 1001
        const val ACTION_WAKE_DETECTED = "com.godeye.jarvis.WAKE_WORD_DETECTED"
        const val EXTRA_SPOKEN = "spoken_text"
        const val ACTION_START = "com.godeye.jarvis.START_LISTEN"
        const val ACTION_STOP = "com.godeye.jarvis.STOP_LISTEN"
        private const val TAG = "JarvisVoiceService"
    }

    private var speechRecognizer: SpeechRecognizer? = null
    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var wakeWord: String = "jarvis uyan"
    private var isListeningLoop = false
    private var restartRunnable: Runnable? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        scope.launch {
            val repo = SettingsRepository(applicationContext)
            wakeWord = repo.settingsFlow.first().wakeWord.lowercase(Locale("tr", "TR"))
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopListeningLoop()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                startForeground(NOTIF_ID, buildNotification("Uyandırma kelimesi dinleniyor..."))
                startListeningLoop()
            }
        }
        return START_STICKY
    }

    private fun startListeningLoop() {
        if (isListeningLoop) return
        isListeningLoop = true
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            updateNotification("Konuşma tanıma bu cihazda desteklenmiyor")
            return
        }
        createRecognizer()
        beginListen()
    }

    private fun stopListeningLoop() {
        isListeningLoop = false
        restartRunnable?.let { handler.removeCallbacks(it) }
        restartRunnable = null
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (_: Exception) {}
        speechRecognizer = null
    }

    private fun createRecognizer() {
        try {
            speechRecognizer?.destroy()
        } catch (_: Exception) {}
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onEvent(eventType: Int, params: Bundle?) {}

                override fun onError(error: Int) {
                    // Sessizlik / no-match gibi hatalarda döngüyü sürdür
                    scheduleRestart(if (error == SpeechRecognizer.ERROR_NO_MATCH ||
                        error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) 400L else 1200L)
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val texts = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?: return
                    checkWakeWord(texts)
                }

                override fun onResults(results: Bundle?) {
                    val texts = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?: emptyList()
                    checkWakeWord(texts)
                    scheduleRestart(600L)
                }
            })
        }
    }

    private fun checkWakeWord(texts: List<String>) {
        val target = wakeWord.lowercase(Locale("tr", "TR")).trim()
        if (target.isBlank()) return
        for (t in texts) {
            val lower = t.lowercase(Locale("tr", "TR"))
            if (lower.contains(target) || target.split(" ").all { lower.contains(it) }) {
                Log.i(TAG, "Wake word detected: $t")
                val broadcast = Intent(ACTION_WAKE_DETECTED).apply {
                    setPackage(packageName)
                    putExtra(EXTRA_SPOKEN, t)
                }
                sendBroadcast(broadcast)
                updateNotification("Uyandırıldı: $t")
                // Kısa bekleme sonra tekrar dinle
                scheduleRestart(2500L)
                return
            }
        }
    }

    private fun beginListen() {
        if (!isListeningLoop) return
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "tr-TR")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
        }
        try {
            speechRecognizer?.startListening(intent)
        } catch (e: Exception) {
            Log.e(TAG, "startListening failed", e)
            scheduleRestart(1500L)
        }
    }

    private fun scheduleRestart(delayMs: Long) {
        if (!isListeningLoop) return
        restartRunnable?.let { handler.removeCallbacks(it) }
        restartRunnable = Runnable {
            if (isListeningLoop) {
                try {
                    speechRecognizer?.cancel()
                } catch (_: Exception) {}
                beginListen()
            }
        }
        handler.postDelayed(restartRunnable!!, delayMs)
    }

    private fun buildNotification(text: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java)
        val pi = PendingIntent.getActivity(
            this, 0, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("JARVIS GOD EYE")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(pi)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    private fun updateNotification(text: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIF_ID, buildNotification(text))
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Jarvis Uyandırma Kelimesi",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Arka planda uyandırma kelimesi dinleme"
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        stopListeningLoop()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
