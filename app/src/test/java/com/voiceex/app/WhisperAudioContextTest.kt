package com.voiceex.app

import org.junit.Assert.assertEquals
import org.junit.Test

class WhisperAudioContextTest {
    @Test
    fun audioContextCoversRecordedAudioAndOneSecondTail() {
        assertEquals(100, whisperAudioContextTokens(16_000))
        assertEquals(650, whisperAudioContextTokens(12 * 16_000))
    }

    @Test
    fun audioContextDoesNotExceedWhisperMaximum() {
        assertEquals(1_500, whisperAudioContextTokens(30 * 16_000))
    }
}
