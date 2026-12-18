package com.voiceex.app

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class AcousticMatcherTest {
    @Test
    fun identicalAudioHasZeroDistance() {
        val audio = PcmAudio(16_000, voicedSignal(intArrayOf(320, 620, 410)))

        assertEquals(0.0, AcousticMatcher.distance(audio, audio), 0.000001)
    }

    @Test
    fun differentPhoneticPatternsHaveGreaterDistance() {
        val first = PcmAudio(16_000, voicedSignal(intArrayOf(320, 620, 410)))
        val second = PcmAudio(16_000, voicedSignal(intArrayOf(620, 320, 410)))

        assertTrue(AcousticMatcher.distance(first, second) > 0.05)
    }

    @Test
    fun steadyDifferentFrequenciesRetainTheirSpectralDifference() {
        val first = PcmAudio(16_000, voicedSignal(intArrayOf(320)))
        val second = PcmAudio(16_000, voicedSignal(intArrayOf(620)))

        val distance = AcousticMatcher.distance(first, second)
        assertTrue(distance > 0.05)
    }

    @Test
    fun spectraShareFrequencyBinsAndLocateDifferentTones() {
        val first = AcousticMatcher.spectrum(PcmAudio(16_000, voicedSignal(intArrayOf(320))))
        val second = AcousticMatcher.spectrum(PcmAudio(16_000, voicedSignal(intArrayOf(620))))

        assertEquals(first.size, second.size)
        assertTrue(first.indices.maxBy { first[it] } != second.indices.maxBy { second[it] })
    }

    @Test
    fun areaMatchingExpandsShorterSpokenWaveform() {
        val reference = AcousticMatcher.waveform(
            PcmAudio(16_000, voicedSignal(intArrayOf(320), durationSeconds = 2)),
        )
        val spoken = AcousticMatcher.waveform(
            PcmAudio(16_000, voicedSignal(intArrayOf(320), durationSeconds = 1)),
        )

        val scale = AcousticMatcher.areaMatchedDurationScale(reference, spoken)

        assertTrue("Expected stretching scale, got $scale", scale > 1.5)
        assertEquals(reference.area, spoken.area * scale, 0.000001)
    }

    @Test
    fun areaMatchingCompressesLongerSpokenWaveform() {
        val reference = AcousticMatcher.waveform(
            PcmAudio(16_000, voicedSignal(intArrayOf(320), durationSeconds = 1)),
        )
        val spoken = AcousticMatcher.waveform(
            PcmAudio(16_000, voicedSignal(intArrayOf(320), durationSeconds = 2)),
        )

        val scale = AcousticMatcher.areaMatchedDurationScale(reference, spoken)

        assertTrue("Expected compression scale, got $scale", scale < 0.75)
        assertEquals(reference.area, spoken.area * scale, 0.000001)
    }

    @Test
    fun sameSteadyToneRemainsSimilarAtDifferentDurations() {
        val first = PcmAudio(16_000, voicedSignal(intArrayOf(320), durationSeconds = 1))
        val second = PcmAudio(16_000, voicedSignal(intArrayOf(320), durationSeconds = 2))
        val differentTone = PcmAudio(16_000, voicedSignal(intArrayOf(620), durationSeconds = 2))

        val distance = AcousticMatcher.distance(first, second)
        assertTrue(distance < AcousticMatcher.distance(first, differentTone))
    }

    @Test
    fun wavSerializationPreservesPcmSamples() {
        val audio = PcmAudio(22_050, shortArrayOf(-12_000, -1, 0, 1, 12_000))

        val restored = AcousticMatcher.readWav(AcousticMatcher.toWavBytes(audio))

        assertEquals(audio.sampleRate, restored.sampleRate)
        assertArrayEquals(audio.samples, restored.samples)
    }

    @Test
    fun toleranceAppliesToScaledErrorScore() {
        assertEquals(9.3, AcousticMatcher.errorScore(0.93), 0.000001)
        assertEquals(10.2, AcousticMatcher.errorScore(1.02), 0.000001)
        assertTrue(AcousticMatcher.isMatch(0.93, 10))
        assertFalse(AcousticMatcher.isMatch(0.93, 9))
        assertFalse(AcousticMatcher.isMatch(1.02, 10))
        assertFalse(AcousticMatcher.isMatch(0.08, 0))
        assertTrue(AcousticMatcher.isMatch(0.08, 1))
        assertTrue(AcousticMatcher.isMatch(0.0, 0))
        assertFalse(AcousticMatcher.isMatch(0.01, 0))
    }

    private fun voicedSignal(frequencies: IntArray, durationSeconds: Int = 1): ShortArray {
        val sampleCount = 16_000 * durationSeconds
        val segmentSize = sampleCount / frequencies.size
        return ShortArray(sampleCount) { index ->
            val frequency = frequencies[(index / segmentSize).coerceAtMost(frequencies.lastIndex)]
            (sin(2.0 * PI * frequency * index / 16_000) * 12_000).toInt().toShort()
        }
    }
}
