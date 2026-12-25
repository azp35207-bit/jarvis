package com.godeye.jarvis.pc

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class PcBridgeClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    suspend fun ping(host: String, port: Int, token: String): Result<String> = withContext(Dispatchers.IO) {
        if (host.isBlank()) return@withContext Result.failure(IllegalArgumentException("Bilgisayar IP adresi boş."))
        try {
            val req = Request.Builder()
                .url("http://$host:$port/status")
                .addHeader("X-Jarvis-Token", token)
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) Result.success(resp.body?.string() ?: "Bağlı")
                else Result.failure(RuntimeException("HTTP ${resp.code}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun sendCommand(
        host: String,
        port: Int,
        token: String,
        action: String,
        code: String = "",
        language: String = "python"
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val json = JSONObject()
                .put("action", action)
                .put("code", code)
                .put("language", language)
                .toString()
            val req = Request.Builder()
                .url("http://$host:$port/command")
                .addHeader("X-Jarvis-Token", token)
                .post(json.toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (resp.isSuccessful) {
                    // Parse result for user-friendly message
                    try {
                        val obj = JSONObject(body)
                        if (obj.has("ok") && !obj.optBoolean("ok", true)) {
                            val err = obj.optString("error", obj.optString("stderr", "Hata"))
                            Result.failure(RuntimeException(err))
                        } else if (obj.has("stdout") || obj.has("stderr")) {
                            val out = obj.optString("stdout", "")
                            val err = obj.optString("stderr", "")
                            val msg = buildString {
                                if (out.isNotBlank()) append(out)
                                if (err.isNotBlank()) {
                                    if (isNotEmpty()) append("\n")
                                    append("[stderr] $err")
                                }
                                if (isEmpty()) append(obj.optString("result", "Tamamlandı"))
                            }
                            Result.success(msg)
                        } else {
                            Result.success(obj.optString("result", body.ifBlank { "Komut gönderildi" }))
                        }
                    } catch (_: Exception) {
                        Result.success(body.ifBlank { "Komut gönderildi" })
                    }
                } else {
                    Result.failure(RuntimeException("HTTP ${resp.code}: $body"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
