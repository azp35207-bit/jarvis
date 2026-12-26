package com.godeye.jarvis.ai

import com.godeye.jarvis.data.AppSettings
import com.godeye.jarvis.data.ChatMessage
import com.godeye.jarvis.data.SystemMetrics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class JarvisBrain {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    suspend fun respond(
        userText: String,
        history: List<ChatMessage>,
        settings: AppSettings,
        metrics: SystemMetrics
    ): String = withContext(Dispatchers.IO) {
        val lower = userText.lowercase(Locale("tr", "TR")).trim()

        // Çevrimdışı (Offline) temel komutlar
        when {
            lower.contains("pil") || lower.contains("şarj") || lower.contains("batarya") ->
                return@withContext "Pil seviyesi yüzde ${metrics.batteryPercent}." +
                    if (metrics.isCharging) " Cihaz şu anda şarj oluyor." else ""

            lower.contains("ram") || lower.contains("bellek") ->
                return@withContext "RAM kullanımı: ${metrics.ramUsedMb} MB / ${metrics.ramTotalMb} MB."

            lower.contains("depolama") || lower.contains("hafıza") ->
                return@withContext String.format(
                    Locale("tr", "TR"),
                    "Kullanılabilir depolama alanı %.1f GB, toplam %.1f GB.",
                    metrics.storageFreeGb,
                    metrics.storageTotalGb
                )

            lower.contains("saat") || lower.contains("tarih") -> {
                val now = SimpleDateFormat("dd MMMM yyyy, HH:mm", Locale("tr", "TR")).format(Date())
                return@withContext "Şu anki tarih ve saat: $now."
            }

            lower.contains("durum") || lower.contains("sistem") ->
                return@withContext "Sistem aktif. Pil %${metrics.batteryPercent}, " +
                    "RAM ${metrics.ramUsedMb}/${metrics.ramTotalMb} MB."

            lower.contains("merhaba") || lower.contains("selam") ->
                return@withContext "Merhaba. Ben JARVIS GOD EYE. Çevrimdışı temel komutlar hazır; gelişmiş sohbet ve kod desteği için Ayarlar bölümünden kendi AI API adresinizi ekleyebilirsiniz."
        }

        // Kullanıcı API uç noktası tanımlamadıysa dürüstçe bildir
        if (settings.aiEndpointUrl.isBlank() || settings.aiApiKey.isBlank()) {
            return@withContext "Bu soru için çevrimiçi yapay zekâ bağlantısı gerekiyor. " +
                "Güvenlik nedeniyle kaynak kodda API anahtarı bulunmuyor. " +
                "Ayarlar ekranından kendi AI endpoint ve anahtarınızı girebilirsiniz."
        }

        // OpenAI uyumlu API çağrısı (konuşma bağlamı ile)
        try {
            val messages = JSONArray().apply {
                put(JSONObject().put("role", "system").put("content",
                    "Sen Türkçe konuşan, profesyonel ve kısa yanıtlar veren JARVIS GOD EYE asistanısın. Kod ve hata açıklamalarını net yap."))
                history.takeLast(8).forEach { m ->
                    put(JSONObject()
                        .put("role", if (m.isUser) "user" else "assistant")
                        .put("content", m.text))
                }
                put(JSONObject().put("role", "user").put("content", userText))
            }

            val payload = JSONObject()
                .put("model", "gpt-4o-mini")
                .put("messages", messages)
                .toString()

            val request = Request.Builder()
                .url(settings.aiEndpointUrl)
                .addHeader("Authorization", "Bearer ${settings.aiApiKey}")
                .addHeader("Content-Type", "application/json")
                .post(payload.toRequestBody("application/json".toMediaType()))
                .build()

            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext "AI sunucusundan hata döndü: HTTP ${resp.code}."
                }
                val body = resp.body?.string().orEmpty()
                val json = JSONObject(body)
                json.getJSONArray("choices")
                    .getJSONObject(0)
                    .getJSONObject("message")
                    .getString("content")
            }
        } catch (e: Exception) {
            "Bağlantı kurulamadı (${e.localizedMessage ?: "Bilinmeyen hata"}). Çevrimdışı temel komutları kullanmaya devam edebilirsiniz."
        }
    }
}
