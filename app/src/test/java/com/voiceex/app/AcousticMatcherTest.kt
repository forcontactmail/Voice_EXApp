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
    fun waveformStartsAtSpeechOnsetInsteadOfRecordingStart() {
        val noiseSignal = voicedSignal(intArrayOf(320))
        val backgroundNoise = ShortArray(8_000) {
            (noiseSignal[it] * 0.04).toInt().toShort()
        }
        val speech = voicedSignal(intArrayOf(320), durationSeconds = 1)
        val recording = ShortArray(8_000 + speech.size)
        backgroundNoise.copyInto(recording)
        speech.copyInto(recording, destinationOffset = 8_000)

        val waveform = AcousticMatcher.waveform(PcmAudio(16_000, recording))

        assertEquals(1.0, waveform.durationSeconds, 0.03)
        assertEquals(0.01, waveform.frameDurationSeconds, 0.000001)
        assertTrue(waveform.amplitudes.first() > 0.0)
    }

    @Test
    fun waveformIgnoresBriefPeakBeforeSpeechOnset() {
        val transient = voicedSignal(intArrayOf(320)).copyOf(320)
        val speech = voicedSignal(intArrayOf(320), durationSeconds = 1)
        val speechOffset = transient.size + 3_200
        val recording = ShortArray(speechOffset + speech.size)
        transient.copyInto(recording)
        speech.copyInto(recording, destinationOffset = speechOffset)

        val waveform = AcousticMatcher.waveform(PcmAudio(16_000, recording))

        assertEquals(1.02, waveform.durationSeconds, 0.02)
        assertEquals(0.0, waveform.amplitudes[0], 0.000001)
        assertTrue(waveform.amplitudes[2] > waveform.amplitudes[0])
    }

    @Test
    fun waveformAlignmentCompressesToReferenceDurationAndMatchesPeak() {
        val reference = AcousticWaveform(
            amplitudes = doubleArrayOf(0.1, 0.8),
            durationSeconds = 0.02,
            area = 0.009,
            frameDurationSeconds = 0.01,
        )
        val comparison = AcousticWaveform(
            amplitudes = doubleArrayOf(0.2, 0.3, 0.4, 0.6),
            durationSeconds = 0.04,
            area = 0.015,
            frameDurationSeconds = 0.01,
        )

        val aligned = AcousticMatcher.alignWaveformToReference(reference, comparison)

        assertEquals(reference.durationSeconds, aligned.durationSeconds, 0.000001)
        assertEquals(0.5, aligned.timeScale, 0.000001)
        assertEquals(
            reference.amplitudes.maxOrNull() ?: 0.0,
            aligned.amplitudes.maxOrNull() ?: 0.0,
            0.000001,
        )
        assertEquals(2.0, aligned.amplitudeScale, 0.000001)
    }

    @Test
    fun waveformAlignmentStretchesToReferenceDurationAndMatchesPeak() {
        val reference = AcousticWaveform(
            amplitudes = doubleArrayOf(0.1, 0.8, 0.4, 0.2),
            durationSeconds = 0.04,
            area = 0.015,
            frameDurationSeconds = 0.01,
        )
        val comparison = AcousticWaveform(
            amplitudes = doubleArrayOf(0.2, 0.4),
            durationSeconds = 0.02,
            area = 0.006,
            frameDurationSeconds = 0.01,
        )

        val aligned = AcousticMatcher.alignWaveformToReference(reference, comparison)

        assertEquals(reference.durationSeconds, aligned.durationSeconds, 0.000001)
        assertEquals(2.0, aligned.timeScale, 0.000001)
        assertEquals(4, aligned.amplitudes.size)
        assertEquals(
            reference.amplitudes.maxOrNull() ?: 0.0,
            aligned.amplitudes.maxOrNull() ?: 0.0,
            0.000001,
        )
    }

    @Test
    fun waveformPreservesNaturalDurationAfterOnsetTrimming() {
        val short = AcousticMatcher.waveform(
            PcmAudio(16_000, voicedSignal(intArrayOf(320), durationSeconds = 1)),
        )
        val long = AcousticMatcher.waveform(
            PcmAudio(16_000, voicedSignal(intArrayOf(320), durationSeconds = 2)),
        )

        assertEquals(2.0, long.durationSeconds / short.durationSeconds, 0.02)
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
