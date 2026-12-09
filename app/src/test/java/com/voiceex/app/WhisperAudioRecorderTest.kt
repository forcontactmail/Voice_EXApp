package com.voiceex.app

import org.junit.Assert.assertEquals
import org.junit.Test

class WhisperAudioRecorderTest {
    @Test
    fun requiresSustainedVoiceActivityInsteadOfAOneBufferNoiseSpike() {
        val shortNoiseSpike = whisperSpeechRunSamples(
            currentRunSamples = 0,
            rms = WHISPER_SPEECH_RMS_THRESHOLD,
            sampleCount = 1_600,
        )
        val silenceBreaksTheVoiceRun = whisperSpeechRunSamples(
            currentRunSamples = shortNoiseSpike,
            rms = WHISPER_SPEECH_RMS_THRESHOLD - 1,
            sampleCount = 1_600,
        )
        val sustainedSpeech = whisperSpeechRunSamples(
            currentRunSamples = shortNoiseSpike,
            rms = WHISPER_SPEECH_RMS_THRESHOLD,
            sampleCount = 2_400,
        )

        assertEquals(1_600, shortNoiseSpike)
        assertEquals(0, silenceBreaksTheVoiceRun)
        assertEquals(whisperSpeechDurationSamples(WHISPER_MIN_SPEECH_DURATION_MILLIS), sustainedSpeech)
    }

    @Test
    fun convertsConfiguredSilenceIntervalToPcmSampleCount() {
        assertEquals(0, whisperSilenceDurationSamples(0))
        assertEquals(8_000, whisperSilenceDurationSamples(500))
        assertEquals(80_000, whisperSilenceDurationSamples(5_000))
        assertEquals(0, whisperSilenceDurationSamples(-500))
    }
}
