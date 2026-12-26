package com.godeye.jarvis.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

class VoiceEngine(context: Context, private val onReady: () -> Unit = {}) : TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = TextToSpeech(context, this)
    private var isReady = false

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale("tr", "TR")
            selectFemaleTurkishVoice()
            isReady = true
            onReady()
        }
    }

    private fun selectFemaleTurkishVoice() {
        val voices = tts?.voices ?: return
        val turkishFemale = voices.firstOrNull { v ->
            v.locale.language == "tr" &&
                (v.name.contains("female", true) || v.name.contains("tr-tr-x-tmc", true) || v.name.contains("f", true))
        } ?: voices.firstOrNull { it.locale.language == "tr" }

        if (turkishFemale != null) {
            tts?.voice = turkishFemale
        }
    }

    fun speak(text: String, rate: Float = 1.0f, preferFemale: Boolean = true) {
        if (!isReady) return
        if (preferFemale) selectFemaleTurkishVoice()
        tts?.setSpeechRate(rate.coerceIn(0.6f, 2.0f))
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis_utt_${System.currentTimeMillis()}")
    }

    fun stop() {
        tts?.stop()
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        tts = null
    }
}
