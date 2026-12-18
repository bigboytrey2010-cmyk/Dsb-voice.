package com.dsbvoice

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Switch
import android.widget.Spinner
import android.widget.ArrayAdapter
import android.widget.AdapterView
import android.widget.TextView
import java.util.Locale

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private var recognizer: SpeechRecognizer? = null
    private var speaker: TextToSpeech? = null
    private lateinit var status: TextView
    private lateinit var heardText: TextView
    private lateinit var serviceStatus: TextView
    private val prefs by lazy { getSharedPreferences("dsb_voice_settings", MODE_PRIVATE) }
    private var speechRate = 1.0f
    private var speechPitch = 1.0f
    private var screenReadingEnabled = true
    private var voicePicker: Spinner? = null
    private var availableVoices: List<Voice> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        speechRate = prefs.getFloat("speech_rate", 1.0f)
        speechPitch = prefs.getFloat("speech_pitch", 1.0f)
        screenReadingEnabled = prefs.getBoolean("screen_reading_enabled", true)
        speaker = TextToSpeech(this, this)
        buildScreen()
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 10)
        }
    }

    override fun onResume() {
        super.onResume()
        if (::serviceStatus.isInitialized) updateServiceStatus()
    }

    private fun buildScreen() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), dp(28), dp(24), dp(32))
            contentDescription = "DSB Voice main screen"
        }
        val heading = TextView(this).apply {
            text = "DSB Voice"
            textSize = 32f
            gravity = Gravity.CENTER
            contentDescription = "DSB Voice"
        }
        val intro = TextView(this).apply {
            text = "Your accessible voice assistant"
            textSize = 18f
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(20))
        }
        serviceStatus = TextView(this).apply {
            textSize = 18f
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(12), dp(8), dp(12))
        }
        val readingSwitch = Switch(this).apply {
            text = "DSB Voice screen reading"
            textSize = 18f
            isChecked = screenReadingEnabled
            contentDescription = "Turn DSB Voice screen reading on or off"
            setOnCheckedChangeListener { _, checked ->
                screenReadingEnabled = checked
                prefs.edit().putBoolean("screen_reading_enabled", checked).apply()
                status.text = if (checked) "Screen reading is on." else "Screen reading is off."
                if (!checked) DsbAccessibilityService.stopSpeaking()
            }
        }
        val readAllScreen = makeButton("Read entire screen") {
            if (!screenReadingEnabled) {
                status.text = "Turn on DSB Voice screen reading first."
            } else {
                DsbAccessibilityService.readAllCurrentScreen()
                status.text = "Reading the entire screen."
            }
        }
        val readScreen = makeButton("Read current screen") {
            if (!screenReadingEnabled) {
                status.text = "Turn on DSB Voice screen reading first."
            } else {
                DsbAccessibilityService.readCurrentScreen()
                status.text = "Reading the current screen."
            }
        }
        val readFromTop = makeButton("Read from the top") {
            if (screenReadingEnabled) {
                DsbAccessibilityService.readCurrentScreen()
                status.text = "Reading from the top."
            } else {
                status.text = "Turn on DSB Voice screen reading first."
            }
        }
        val copyPhrase = makeButton("Copy last spoken phrase") {
            DsbAccessibilityService.copyLastSpokenPhrase()
            status.text = "Copying the last spoken phrase."
        }
        val moreVoices = makeButton("Install or manage voices") {
            try {
                startActivity(Intent(Settings.ACTION_TEXT_TO_SPEECH_SETTINGS))
            } catch (_: Exception) {
                status.text = "Open Android Settings, then Text-to-speech output, to install more voices."
            }
        }
        val pauseReading = makeButton("Pause reading") { DsbAccessibilityService.pauseReading(); status.text = "Reading paused." }
        val resumeReading = makeButton("Resume reading") { DsbAccessibilityService.resumeReading(); status.text = "Reading resumed." }
        val nextItem = makeButton("Next item") { DsbAccessibilityService.nextItem(); status.text = "Moving to the next item." }
        val previousItem = makeButton("Previous item") { DsbAccessibilityService.previousItem(); status.text = "Moving to the previous item." }
        val enableService = makeButton("Set up screen reading") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }.apply {
            contentDescription = "Open Android Accessibility settings to turn on DSB Voice screen reading"
        }
        status = TextView(this).apply {
            text = "Voice input is ready."
            textSize = 18f
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(16), dp(8), dp(12))
        }
        heardText = TextView(this).apply {
            text = "Your spoken words will appear here."
            textSize = 22f
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(12), dp(8), dp(16))
        }
        val listen = makeButton("Start listening") { startListening() }
        val stop = makeButton("Stop listening") {
            recognizer?.stopListening()
            status.text = "Listening stopped."
        }
        val speak = makeButton("Speak my last words") {
            speaker?.speak(heardText.text.toString(), TextToSpeech.QUEUE_FLUSH, null, "dsb-last-words")
        }

        val rateLabel = TextView(this).apply {
            textSize = 18f
            text = "Speech speed"
            setPadding(0, dp(18), 0, dp(4))
        }
        val rateValue = TextView(this).apply { textSize = 16f }
        val rateSlider = SeekBar(this).apply {
            max = 15
            progress = ((speechRate - 0.5f) * 10).toInt().coerceIn(0, 15)
            contentDescription = "Speech speed, from slower to faster"
            setOnSeekBarChangeListener(sliderListener { value ->
                speechRate = 0.5f + value / 10f
                prefs.edit().putFloat("speech_rate", speechRate).apply()
                rateValue.text = String.format(Locale.US, "%.1fx", speechRate)
                speaker?.setSpeechRate(speechRate)
            })
        }
        rateValue.text = String.format(Locale.US, "%.1fx", speechRate)

        val pitchLabel = TextView(this).apply {
            textSize = 18f
            text = "Voice pitch"
            setPadding(0, dp(14), 0, dp(4))
        }
        val pitchValue = TextView(this).apply { textSize = 16f }
        val pitchSlider = SeekBar(this).apply {
            max = 15
            progress = ((speechPitch - 0.5f) * 10).toInt().coerceIn(0, 15)
            contentDescription = "Voice pitch, from lower to higher"
            setOnSeekBarChangeListener(sliderListener { value ->
                speechPitch = 0.5f + value / 10f
                prefs.edit().putFloat("speech_pitch", speechPitch).apply()
                pitchValue.text = String.format(Locale.US, "%.1fx", speechPitch)
                speaker?.setPitch(speechPitch)
            })
        }
        pitchValue.text = String.format(Locale.US, "%.1fx", speechPitch)

        val testVoice = makeButton("Test voice settings") {
            speaker?.speak("Hello. This is DSB Voice.", TextToSpeech.QUEUE_FLUSH, null, "dsb-test")
        }
        val voiceLabel = TextView(this).apply {
            text = "Choose a speech voice"
            textSize = 18f
            setPadding(0, dp(18), 0, dp(6))
        }
        voicePicker = Spinner(this).apply {
            contentDescription = "Choose the voice DSB Voice uses to speak"
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onNothingSelected(parent: AdapterView<*>?) {}
                override fun onItemSelected(parent: AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                    val selected = availableVoices.getOrNull(position) ?: return
                    prefs.edit().putString("selected_voice_name", selected.name).apply()
                    speaker?.voice = selected
                    status.text = "Voice changed to ${selected.name}."
                }
            }
        }

        layout.addView(heading, matchWrap())
        layout.addView(intro, matchWrap())
        layout.addView(serviceStatus, matchWrap())
        layout.addView(readingSwitch, matchWrap())
        layout.addView(readScreen, matchWrap())
        layout.addView(readFromTop, matchWrap())
        layout.addView(copyPhrase, matchWrap())
        layout.addView(moreVoices, matchWrap())
        layout.addView(readAllScreen, matchWrap())
        layout.addView(pauseReading, matchWrap())
        layout.addView(resumeReading, matchWrap())
        layout.addView(nextItem, matchWrap())
        layout.addView(previousItem, matchWrap())
        layout.addView(enableService, matchWrap())
        layout.addView(status, matchWrap())
        layout.addView(heardText, matchWrap())
        layout.addView(listen, matchWrap())
        layout.addView(stop, matchWrap())
        layout.addView(speak, matchWrap())
        layout.addView(rateLabel, matchWrap())
        layout.addView(rateSlider, matchWrap())
        layout.addView(rateValue, matchWrap())
        layout.addView(pitchLabel, matchWrap())
        layout.addView(pitchSlider, matchWrap())
        layout.addView(pitchValue, matchWrap())
        layout.addView(testVoice, matchWrap())
        layout.addView(voiceLabel, matchWrap())
        layout.addView(voicePicker, matchWrap())
        setContentView(layout)
        updateServiceStatus()
    }

    private fun makeButton(label: String, action: () -> Unit) = Button(this).apply {
        text = label
        textSize = 18f
        minHeight = dp(60)
        isAllCaps = false
        setOnClickListener { action() }
    }

    private fun sliderListener(onChange: (Int) -> Unit) = object : SeekBar.OnSeekBarChangeListener {
        override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
            if (fromUser) onChange(progress)
        }
        override fun onStartTrackingTouch(seekBar: SeekBar?) {}
        override fun onStopTrackingTouch(seekBar: SeekBar?) {}
    }

    private fun matchWrap() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT
    )

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun updateServiceStatus() {
        val enabled = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ).orEmpty().split(':').any {
            ComponentName.unflattenFromString(it)?.className == DsbAccessibilityService::class.java.name
        }
        serviceStatus.text = if (enabled) {
            "Screen reading is ON."
        } else {
            "Screen reading is OFF. Use the setup button to enable it."
        }
    }

    private fun startListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            status.text = "Speech recognition is not available on this device."
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 10)
            return
        }
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(this).also { speech ->
            speech.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) { status.text = "Listening..." }
                override fun onBeginningOfSpeech() { status.text = "I hear you." }
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() { status.text = "Processing..." }
                override fun onError(error: Int) { status.text = "I couldn't hear that. Please try again." }
                override fun onResults(results: Bundle?) {
                    val words = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    if (words != null) {
                        heardText.text = words
                        handleVoiceCommand(words)
                    } else {
                        status.text = "No speech was detected."
                    }
                }
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to DSB Voice")
            }
            speech.startListening(intent)
        }
    }

    private fun handleVoiceCommand(spoken: String) {
        val command = spoken.lowercase(Locale.getDefault()).trim()
        when {
            command.contains("read all screen") || command.contains("read entire screen") -> {
                if (screenReadingEnabled) {
                    status.text = "Reading the entire screen."
                    DsbAccessibilityService.readAllCurrentScreen()
                } else {
                    status.text = "Screen reading is off. Turn it on first."
                    speaker?.speak(status.text.toString(), TextToSpeech.QUEUE_FLUSH, null, "dsb-command")
                }
            }
            command.contains("read screen") || command.contains("read this screen") -> {
                if (screenReadingEnabled) {
                    status.text = "Reading the current screen."
                    DsbAccessibilityService.readCurrentScreen()
                } else {
                    status.text = "Screen reading is off. Turn it on first."
                    speaker?.speak(status.text.toString(), TextToSpeech.QUEUE_FLUSH, null, "dsb-command")
                }
            }
            command == "pause reading" || command == "pause" -> {
                DsbAccessibilityService.pauseReading()
                status.text = "Reading paused."
                speaker?.speak(status.text.toString(), TextToSpeech.QUEUE_FLUSH, null, "dsb-command")
            }
            command == "resume reading" || command == "resume" -> {
                DsbAccessibilityService.resumeReading()
                status.text = "Reading resumed."
            }
            command == "next item" || command == "next" -> {
                DsbAccessibilityService.nextItem()
                status.text = "Moving to the next item."
            }
            command == "previous item" || command == "previous" -> {
                DsbAccessibilityService.previousItem()
                status.text = "Moving to the previous item."
            }
            command == "stop reading" || command == "be quiet" || command == "stop speaking" -> {
                DsbAccessibilityService.stopSpeaking()
                speaker?.stop()
                status.text = "Speech stopped."
            }
            command.contains("turn screen reading on") || command == "start reading" -> {
                screenReadingEnabled = true
                prefs.edit().putBoolean("screen_reading_enabled", true).apply()
                status.text = "Screen reading is on."
                speaker?.speak(status.text.toString(), TextToSpeech.QUEUE_FLUSH, null, "dsb-command")
            }
            command.contains("turn screen reading off") || command == "stop screen reading" -> {
                screenReadingEnabled = false
                prefs.edit().putBoolean("screen_reading_enabled", false).apply()
                status.text = "Screen reading is off."
                DsbAccessibilityService.stopSpeaking()
                speaker?.speak(status.text.toString(), TextToSpeech.QUEUE_FLUSH, null, "dsb-command")
            }
            command.contains("open accessibility settings") -> {
                status.text = "Opening accessibility settings."
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
            else -> {
                status.text = "I heard you."
                speaker?.speak(spoken, TextToSpeech.QUEUE_FLUSH, null, "dsb-repeat")
            }
        }
    }

    override fun onInit(statusCode: Int) {
        if (statusCode == TextToSpeech.SUCCESS) {
            speaker?.language = Locale.getDefault()
            speaker?.setSpeechRate(speechRate)
            speaker?.setPitch(speechPitch)
            populateVoicePicker()
        }
    }

    private fun populateVoicePicker() {
        val engine = speaker ?: return
        val voices = engine.voices
            ?.filter { it.locale.language == Locale.getDefault().language }
            ?.sortedBy { it.name }
            .orEmpty()
            .ifEmpty {
                engine.voices?.sortedBy { it.name }.orEmpty()
            }
        availableVoices = voices
        val labels = voices.map { voice ->
            "${voice.name} — ${voice.locale.displayName}"
        }
        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, labels).apply {
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
        voicePicker?.adapter = adapter
        val savedName = prefs.getString("selected_voice_name", null)
        val selectedIndex = voices.indexOfFirst { it.name == savedName }.let { if (it >= 0) it else 0 }
        if (voices.isNotEmpty()) {
            voicePicker?.setSelection(selectedIndex, false)
            engine.voice = voices[selectedIndex]
        }
        if (voices.isEmpty()) {
            status.text = "No additional installed voices were found. Add voices in Android text-to-speech settings."
        }
    }

    override fun onDestroy() {
        recognizer?.destroy()
        speaker?.stop()
        speaker?.shutdown()
        super.onDestroy()
    }
}
