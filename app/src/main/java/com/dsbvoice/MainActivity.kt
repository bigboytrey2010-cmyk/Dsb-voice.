package com.dsbvoice

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private var recognizer: SpeechRecognizer? = null
    private var speaker: TextToSpeech? = null
    private lateinit var status: TextView
    private lateinit var heardText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        speaker = TextToSpeech(this, this)
        buildScreen()
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 10)
        }
    }

    private fun buildScreen() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(28, 36, 28, 36)
        }
        val heading = TextView(this).apply {
            text = "DSB Voice"
            textSize = 32f
            gravity = Gravity.CENTER
            contentDescription = "DSB Voice"
        }
        status = TextView(this).apply {
            text = "Ready. Press Start Listening."
            textSize = 20f
            gravity = Gravity.CENTER
            setPadding(8, 24, 8, 24)
        }
        heardText = TextView(this).apply {
            text = "Your words will appear here."
            textSize = 22f
            gravity = Gravity.CENTER
            setPadding(8, 20, 8, 20)
        }
        val listen = Button(this).apply {
            text = "Start Listening"
            textSize = 20f
            minHeight = 64
            contentDescription = "Start listening for speech"
            setOnClickListener { startListening() }
        }
        val stop = Button(this).apply {
            text = "Stop Listening"
            textSize = 20f
            minHeight = 64
            contentDescription = "Stop listening"
            setOnClickListener {
                recognizer?.stopListening()
                status.text = "Listening stopped."
            }
        }
        val speak = Button(this).apply {
            text = "Speak My Last Words"
            textSize = 20f
            minHeight = 64
            contentDescription = "Read aloud the recognized words"
            setOnClickListener {
                speaker?.speak(heardText.text.toString(), TextToSpeech.QUEUE_FLUSH, null, "dsb-last-words")
            }
        }
        layout.addView(heading)
        layout.addView(status)
        layout.addView(heardText)
        layout.addView(listen)
        layout.addView(stop)
        layout.addView(speak)
        setContentView(layout)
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
                        status.text = "I heard you."
                        speaker?.speak(words, TextToSpeech.QUEUE_FLUSH, null, "dsb-repeat")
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

    override fun onInit(statusCode: Int) {
        if (statusCode == TextToSpeech.SUCCESS) speaker?.language = Locale.getDefault()
    }

    override fun onDestroy() {
        recognizer?.destroy()
        speaker?.stop()
        speaker?.shutdown()
        super.onDestroy()
    }
}
