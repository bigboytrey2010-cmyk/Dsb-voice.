package com.dsbvoice

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.speech.tts.TextToSpeech
import android.util.Log
import java.util.Locale

class DsbAccessibilityService : AccessibilityService(), TextToSpeech.OnInitListener {
    private var speaker: TextToSpeech? = null
    private var lastAnnouncement = ""
    private var lastAnnouncementAt = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        speaker = TextToSpeech(this, this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val announcement = when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED,
            AccessibilityEvent.TYPE_VIEW_FOCUSED,
            AccessibilityEvent.TYPE_VIEW_CLICKED,
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED -> {
                val pieces = mutableListOf<String>()
                event.text?.forEach { text ->
                    val value = text?.toString()?.trim().orEmpty()
                    if (value.isNotBlank()) pieces.add(value)
                }
                val description = event.source?.contentDescription?.toString()?.trim().orEmpty()
                if (description.isNotBlank()) pieces.add(description)
                pieces.distinct().joinToString(". ")
            }
            else -> ""
        }.trim()

        if (announcement.isBlank()) return
        val now = System.currentTimeMillis()
        if (announcement == lastAnnouncement && now - lastAnnouncementAt < 1200L) return
        lastAnnouncement = announcement
        lastAnnouncementAt = now
        speaker?.speak(announcement, TextToSpeech.QUEUE_FLUSH, null, "dsb-screen-reading")
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            speaker?.language = Locale.getDefault()
            val prefs = getSharedPreferences("dsb_voice_settings", MODE_PRIVATE)
            speaker?.setSpeechRate(prefs.getFloat("speech_rate", 1.0f))
            speaker?.setPitch(prefs.getFloat("speech_pitch", 1.0f))
        }
    }

    override fun onInterrupt() {
        speaker?.stop()
    }

    override fun onDestroy() {
        speaker?.stop()
        speaker?.shutdown()
        super.onDestroy()
    }
}
