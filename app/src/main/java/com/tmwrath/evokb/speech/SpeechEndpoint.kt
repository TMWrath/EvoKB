package com.tmwrath.evokb.speech

/** Sample-counted endpointing for 16 kHz mono audio; independent of thread scheduling. */
internal class SpeechEndpoint {
    enum class Decision { CONTINUE, FINISH, NO_SPEECH }
    private var samples = 0L
    private var lastVoice = 0L
    private var voicedSamples = 0L
    private var speechStarted = false

    fun accept(rms: Double, sampleCount: Int): Decision {
        require(sampleCount > 0)
        samples += sampleCount
        if (rms >= 0.012) {
            voicedSamples += sampleCount
            lastVoice = samples
            if (voicedSamples >= 1600) speechStarted = true
        } else if (!speechStarted) {
            voicedSamples = 0
        }
        return when {
            speechStarted && samples - lastVoice >= 25600 -> Decision.FINISH
            !speechStarted && samples >= 128000 -> Decision.NO_SPEECH
            else -> Decision.CONTINUE
        }
    }
}
