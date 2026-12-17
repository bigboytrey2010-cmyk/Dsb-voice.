package com.dsbvoice

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.speech.tts.TextToSpeech
import java.util.Locale

class DsbAccessibilityService : AccessibilityService(), TextToSpeech.OnInitListener {
    private var speaker: TextToSpeech? = null
    private var lastAnnouncement = ""
    private var lastAnnouncementAt = 0L

    companion object {
        @Volatile private var activeService: DsbAccessibilityService? = null

        fun readCurrentScreen() {
            activeService?.readVisibleScreen()
        }

        fun stopSpeaking() {
            activeService?.speaker?.stop()
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        activeService = this
        speaker = TextToSpeech(this, this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || !isScreenReadingEnabled()) return

        when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED,
            AccessibilityEvent.TYPE_VIEW_CLICKED,
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED -> announceEvent(event)
            AccessibilityEvent.TYPE_VIEW_SCROLLED -> readVisibleScreen()
        }
    }

    private fun isScreenReadingEnabled(): Boolean =
        getSharedPreferences("dsb_voice_settings", MODE_PRIVATE)
            .getBoolean("screen_reading_enabled", true)

    private fun announceEvent(event: AccessibilityEvent) {
        val pieces = mutableListOf<String>()
        event.text?.forEach { item ->
            val value = item?.toString()?.trim().orEmpty()
            if (value.isNotBlank()) pieces.add(value)
        }
        event.contentDescription?.toString()?.trim()?.takeIf { it.isNotBlank() }?.let { pieces.add(it) }
        event.source?.contentDescription?.toString()?.trim()?.takeIf { it.isNotBlank() }?.let { pieces.add(it) }
        val announcement = pieces.distinct().joinToString(". ").trim()
        speakOnce(announcement)
    }

    private fun readVisibleScreen() {
        if (!isScreenReadingEnabled()) return
        val root = rootInActiveWindow ?: run {
            speakOnce("I can't read this screen.")
            return
        }
        val lines = mutableListOf<String>()
        collectText(root, lines, 0)
        root.recycle()
        val text = lines.distinct().take(45).joinToString(". ")
        speakOnce(if (text.isBlank()) "I couldn't find readable text on this screen." else text)
    }

    private fun collectText(node: AccessibilityNodeInfo, output: MutableList<String>, depth: Int) {
        if (depth > 18 || output.size >= 60) return
        val label = node.text?.toString()?.trim().orEmpty()
        val description = node.contentDescription?.toString()?.trim().orEmpty()
        val chosen = if (label.isNotBlank()) label else description
        if (chosen.isNotBlank()) output.add(chosen)
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collectText(child, output, depth + 1)
            child.recycle()
        }
    }

    private fun speakOnce(message: String) {
        if (message.isBlank()) return
        val now = System.currentTimeMillis()
        if (message == lastAnnouncement && now - lastAnnouncementAt < 1500L) return
        lastAnnouncement = message
        lastAnnouncementAt = now
        speaker?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "dsb-screen-reading")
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
        if (activeService === this) activeService = null
        speaker?.stop()
        speaker?.shutdown()
        super.onDestroy()
    }
}
