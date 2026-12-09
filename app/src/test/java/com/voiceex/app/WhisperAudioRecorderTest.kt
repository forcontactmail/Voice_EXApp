package com.voiceex.app

import org.junit.Assert.assertEquals
import org.junit.Test

class WhisperAudioRecorderTest {
    @Test
    fun convertsConfiguredSilenceIntervalToPcmSampleCount() {
        assertEquals(0, whisperSilenceDurationSamples(0))
        assertEquals(8_000, whisperSilenceDurationSamples(500))
        assertEquals(80_000, whisperSilenceDurationSamples(5_000))
        assertEquals(0, whisperSilenceDurationSamples(-500))
    }
}
