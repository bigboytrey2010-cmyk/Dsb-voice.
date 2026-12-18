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
    private var lastSpokenPhrase = ""
    private val screenItems = mutableListOf<String>()
    private var currentItem = 0
    private var paused = false

    companion object {
        @Volatile private var activeService: DsbAccessibilityService? = null
        fun readCurrentScreen() { activeService?.readVisibleScreen() }
        fun readAllCurrentScreen() { activeService?.readEntireScreen() }
        fun stopSpeaking() { activeService?.stopReading() }
        fun pauseReading() { activeService?.pauseReadingInternal() }
        fun resumeReading() { activeService?.resumeReadingInternal() }
        fun nextItem() { activeService?.moveItem(1) }
        fun previousItem() { activeService?.moveItem(-1) }
        fun copyLastSpokenPhrase() { activeService?.copyLastSpokenPhraseInternal() }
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
            AccessibilityEvent.TYPE_VIEW_FOCUSED,
            AccessibilityEvent.TYPE_VIEW_HOVER_ENTER,
            AccessibilityEvent.TYPE_VIEW_CLICKED,
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED -> announceEvent(event)
            // Finger exploration announces the item directly under the user's finger.
            // Scrolling changes the viewport; it must not trigger a full-screen reread.
            AccessibilityEvent.TYPE_VIEW_HOVER_EXIT,
            AccessibilityEvent.TYPE_VIEW_SCROLLED -> Unit
            AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED -> announceTypedText(event)
        }
    }

    private fun isScreenReadingEnabled(): Boolean =
        getSharedPreferences("dsb_voice_settings", MODE_PRIVATE)
            .getBoolean("screen_reading_enabled", true)

    private fun announceEvent(event: AccessibilityEvent) {
        val pieces = mutableListOf<String>()
        val source = event.source
        try {
            val nodeText = source?.text?.toString()?.trim().orEmpty()
            val nodeDescription = source?.contentDescription?.toString()?.trim().orEmpty()
            val eventText = event.text
                ?.mapNotNull { it?.toString()?.trim()?.takeIf(String::isNotBlank) }
                ?.distinct()
                .orEmpty()

            // Prefer the focused node's accessible name. Event text is a fallback,
            // so the same label is not spoken twice.
            val label = when {
                nodeText.isNotBlank() -> nodeText
                nodeDescription.isNotBlank() -> nodeDescription
                eventText.isNotEmpty() -> eventText.joinToString(" ")
                !event.contentDescription.isNullOrBlank() -> event.contentDescription.toString().trim()
                else -> ""
            }
            if (label.isNotBlank()) pieces.add(label)

            source?.let { node ->
                val role = when {
                    node.isPassword -> "password field"
                    node.isCheckable && node.isChecked -> "checked"
                    node.isCheckable -> "not checked"
                    node.isEditable -> "edit field"
                    node.isClickable && node.className?.toString()?.contains("Button", true) == true -> "button"
                    node.isClickable -> "button"
                    node.className?.toString()?.contains("Switch", true) == true -> "switch"
                    else -> ""
                }
                if (role.isNotBlank() && !label.equals(role, true)) pieces.add(role)
                if (node.isSelected) pieces.add("selected")
                if (!node.isEnabled) pieces.add("disabled")
            }
        } finally {
            source?.recycle()
        }
        speakOnce(pieces.distinct().joinToString(". ").trim())
    }

    private fun announceTypedText(event: AccessibilityEvent) {
        // Never speak password fields or password entry events.
        if (event.isPassword) return
        val fullText = event.text?.lastOrNull()?.toString().orEmpty()
        if (fullText.isBlank()) return
        val start = event.fromIndex.coerceAtLeast(0)
        val count = event.addedCount.coerceAtLeast(0)
        val inserted = if (count > 0 && start < fullText.length) {
            fullText.substring(start, (start + count).coerceAtMost(fullText.length))
        } else {
            fullText
        }
        if (inserted.isNotBlank()) speakOnce(inserted)
    }

    private fun readVisibleScreen() {
        if (!isScreenReadingEnabled()) return
        val root = rootInActiveWindow ?: run {
            speakOnce("I can't read this screen.")
            return
        }
        screenItems.clear()
        collectText(root, screenItems, 0)
        root.recycle()
        val unique = screenItems.distinct().take(60)
        screenItems.clear()
        screenItems.addAll(unique)
        currentItem = 0
        paused = false
        if (screenItems.isEmpty()) {
            speakOnce("I couldn't find readable text or image descriptions on this screen.")
        } else {
            speakCurrentItem()
        }
    }

    private fun readEntireScreen() {
        if (!isScreenReadingEnabled()) return
        val root = rootInActiveWindow ?: run {
            speakOnce("I can't read this screen.")
            return
        }
        val allText = mutableListOf<String>()
        collectText(root, allText, 0)
        root.recycle()
        val content = allText.distinct().take(60).joinToString(". ")
        if (content.isBlank()) {
            speakOnce("I couldn't find readable text or image descriptions on this screen.")
        } else {
            paused = false
            lastSpokenPhrase = content
            speaker?.speak(content, TextToSpeech.QUEUE_FLUSH, null, "dsb-read-all")
        }
    }

    private fun collectText(node: AccessibilityNodeInfo, output: MutableList<String>, depth: Int) {
        if (depth > 18 || output.size >= 60) return
        val label = node.text?.toString()?.trim().orEmpty()
        val description = node.contentDescription?.toString()?.trim().orEmpty()
        val chosen = when {
            label.isNotBlank() && description.isNotBlank() && !label.equals(description, true) -> "$label. $description"
            label.isNotBlank() -> label
            else -> description
        }
        if (chosen.isNotBlank()) output.add(chosen)
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collectText(child, output, depth + 1)
            child.recycle()
        }
    }

    private fun speakCurrentItem() {
        if (paused || screenItems.isEmpty()) return
        val item = screenItems.getOrNull(currentItem) ?: return
        lastSpokenPhrase = "Item ${currentItem + 1} of ${screenItems.size}. $item"
        speaker?.speak(lastSpokenPhrase, TextToSpeech.QUEUE_FLUSH, null, "dsb-item")
    }

    private fun pauseReadingInternal() {
        if (screenItems.isEmpty()) return
        paused = true
        speaker?.stop()
        speaker?.speak("Reading paused.", TextToSpeech.QUEUE_FLUSH, null, "dsb-pause")
    }

    private fun resumeReadingInternal() {
        if (screenItems.isEmpty()) {
            readVisibleScreen()
            return
        }
        paused = false
        speakCurrentItem()
    }

    private fun moveItem(direction: Int) {
        if (screenItems.isEmpty()) {
            readVisibleScreen()
            return
        }
        currentItem = (currentItem + direction).coerceIn(0, screenItems.lastIndex)
        paused = false
        speakCurrentItem()
    }

    private fun stopReading() {
        paused = true
        screenItems.clear()
        currentItem = 0
        speaker?.stop()
    }

    private fun copyLastSpokenPhraseInternal() {
        if (lastSpokenPhrase.isBlank()) {
            speaker?.speak("There is no recent phrase to copy.", TextToSpeech.QUEUE_FLUSH, null, "dsb-copy-empty")
            return
        }
        val clipboard = getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("DSB Voice spoken phrase", lastSpokenPhrase))
        speaker?.speak("Copied the last spoken phrase.", TextToSpeech.QUEUE_FLUSH, null, "dsb-copy")
    }

    private fun speakOnce(message: String) {
        if (message.isBlank() || paused) return
        val now = System.currentTimeMillis()
        if (message == lastAnnouncement && now - lastAnnouncementAt < 1500L) return
        lastAnnouncement = message
        lastAnnouncementAt = now
        lastSpokenPhrase = message
        speaker?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "dsb-screen-reading")
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            speaker?.language = Locale.getDefault()
            val prefs = getSharedPreferences("dsb_voice_settings", MODE_PRIVATE)
            speaker?.setSpeechRate(prefs.getFloat("speech_rate", 1.0f))
            speaker?.setPitch(prefs.getFloat("speech_pitch", 1.0f))
            val selectedVoiceName = prefs.getString("selected_voice_name", null)
            speaker?.voices?.firstOrNull { it.name == selectedVoiceName }?.let { selected ->
                speaker?.voice = selected
            }
        }
    }

    override fun onInterrupt() { speaker?.stop() }

    override fun onDestroy() {
        if (activeService === this) activeService = null
        speaker?.stop()
        speaker?.shutdown()
        super.onDestroy()
    }
}
