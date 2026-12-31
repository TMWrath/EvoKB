package com.tmwrath.evokb.speech

interface SpeechEngine {
    interface Listener {
        fun onResult(transcript: String)
        fun onError(code: Int)
        fun onListeningStarted() {}
        fun onListeningStopped() {}
        fun onProcessingChanged(active: Boolean) {}
        /** Real-time microphone loudness in dB (Android RMS, roughly -2..10). */
        fun onRmsChanged(rmsDb: Float) {}
    }

    fun startListening()
    fun stopListening()
    fun cancel()
    fun isListening(): Boolean
}
