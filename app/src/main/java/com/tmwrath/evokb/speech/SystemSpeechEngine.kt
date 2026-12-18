package com.tmwrath.evokb.speech

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

class SystemSpeechEngine(
    private val context: Context,
    private val listener: SpeechEngine.Listener
) : SpeechEngine {

    private var recognizer: SpeechRecognizer? = null
    private var listening = false

    private val recognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            listening = true
            listener.onListeningStarted()
        }

        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) { listener.onRmsChanged(rmsdB) }
        override fun onBufferReceived(buffer: ByteArray?) {}

        override fun onEndOfSpeech() {
            listening = false
        }

        override fun onError(error: Int) {
            listening = false
            listener.onListeningStopped()
            listener.onError(error)
        }

        override fun onResults(results: Bundle?) {
            listening = false
            listener.onListeningStopped()
            val transcript = results
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                .orEmpty()
            if (transcript.isNotBlank()) listener.onResult(transcript)
        }

        override fun onPartialResults(partialResults: Bundle?) {}
        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    override fun startListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            listener.onError(SpeechRecognizer.ERROR_CLIENT)
            return
        }
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
            setRecognitionListener(recognitionListener)
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_MASK_OFFENSIVE_WORDS, false)
        }
        recognizer?.startListening(intent)
    }

    override fun stopListening() {
        recognizer?.stopListening()
        listening = false
        listener.onListeningStopped()
    }

    override fun cancel() {
        recognizer?.cancel()
        recognizer?.destroy()
        recognizer = null
        listening = false
    }

    override fun isListening(): Boolean = listening
}
