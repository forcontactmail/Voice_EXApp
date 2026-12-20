package com.voiceex.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechCalibrationTest {
    @Test
    fun calibrationMatchesIgnoreCaseAndPunctuation() {
        assertTrue(speechCalibrationMatches("Good morning!", "good morning"))
        assertFalse(speechCalibrationMatches("Good morning", "Good evening"))
        assertFalse(speechCalibrationMatches("", "anything"))
    }

    @Test
    fun calibrationMetricsIgnoreNonFiniteValuesAndHandleEmptyInput() {
        assertEquals(
            SpeechCalibrationMetrics(2f, 5f),
            speechCalibrationMetrics(listOf(-1f, 5f, Float.NaN, Float.POSITIVE_INFINITY)),
        )
        assertEquals(SpeechCalibrationMetrics(null, null), speechCalibrationMetrics(emptyList()))
    }
}
