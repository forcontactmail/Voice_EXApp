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
        assertTrue("Different-tone distance was $distance", distance > 0.05)
    }

    @Test
    fun nearbyFrequenciesAreMoreSimilarThanDistantFrequencies() {
        val reference = PcmAudio(16_000, voicedSignal(intArrayOf(320)))
        val nearbyTone = PcmAudio(16_000, voicedSignal(intArrayOf(340)))
        val distantTone = PcmAudio(16_000, voicedSignal(intArrayOf(620)))

        val nearbyDistance = AcousticMatcher.distance(reference, nearbyTone)
        assertTrue("Nearby tone distance was $nearbyDistance", nearbyDistance < 0.5)
        val distantDistance = AcousticMatcher.distance(reference, distantTone)
        assertTrue("Nearby=$nearbyDistance, distant=$distantDistance", nearbyDistance < distantDistance)
    }

    @Test
    fun channelEqualizationDoesNotOutweighPhoneticDifference() {
        val pattern = voicedSignal(intArrayOf(320, 620, 410))
        val filteredPattern = ShortArray(pattern.size) { index ->
            val previous = pattern[(index - 1).coerceAtLeast(0)].toDouble()
            val noise = ((index * 37 % 101) - 50) * 5
            (pattern[index] * 0.55 + previous * 0.45 + noise)
                .toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
        val differentPattern = voicedSignal(intArrayOf(620, 320, 410))

        val sameWordAcrossChannels = AcousticMatcher.distance(
            PcmAudio(16_000, pattern),
            PcmAudio(16_000, filteredPattern),
        )
        val differentWord = AcousticMatcher.distance(
            PcmAudio(16_000, pattern),
            PcmAudio(16_000, differentPattern),
        )

        assertTrue(
            "Same word across channels=$sameWordAcrossChannels, different word=$differentWord",
            sameWordAcrossChannels < 0.1 && differentWord > sameWordAcrossChannels + 0.1,
        )
    }

    @Test
    fun spectrogramAlignmentRetainsFrequencyDifferences() {
        val reference = List(12) { doubleArrayOf(1.0, 0.0) }
        val comparison = List(12) { doubleArrayOf(0.0, 1.0) }

        val aligned = AcousticMatcher.alignSpectrogramFrames(reference, comparison)

        assertEquals(1.0, aligned.distance, 0.000001)
    }

    @Test
    fun quietSpectralBinsRemainVisibleAfterDynamicRangeCompression() {
        val frames = List(12) { doubleArrayOf(1.0, 0.01, 0.0001) }

        val aligned = AcousticMatcher.alignSpectrogramFrames(frames, frames)

        assertEquals(1.0, aligned.referenceFrames[0][0], 0.000001)
        assertEquals(0.5, aligned.referenceFrames[0][1], 0.000001)
        assertEquals(0.0, aligned.referenceFrames[0][2], 0.000001)
    }

    @Test
    fun spectrogramAlignmentFindsFourTimesDurationForShortRecording() {
        val comparisonProfile = doubleArrayOf(0.15, 0.45, 0.9, 0.3, 0.1, 0.7, 0.25, 1.0, 0.55, 0.2)
        val reference = List(40) { index ->
            doubleArrayOf(0.1 + comparisonProfile[index / 4] * 0.9)
        }
        val comparison = comparisonProfile.map { doubleArrayOf(it) }

        val aligned = AcousticMatcher.alignSpectrogramFrames(reference, comparison)

        assertTrue(aligned.timeScale in 3.8..4.6)
        assertEquals(40, aligned.comparisonFrames.size)
        assertEquals(1.0, aligned.referenceFrames.maxOf { it.maxOrNull() ?: 0.0 }, 0.000001)
        assertEquals(1.0, aligned.comparisonFrames.maxOf { it.maxOrNull() ?: 0.0 }, 0.000001)
    }

    @Test
    fun spectrogramAlignmentFindsStartOffset() {
        val profile = doubleArrayOf(0.2, 0.6, 1.0, 0.7, 0.3)
        val reference = List(20) { index ->
            doubleArrayOf(profile.getOrElse(index - 7) { 0.0 })
        }
        val comparison = List(20) { index ->
            doubleArrayOf(profile.getOrElse(index - 10) { 0.0 })
        }

        val aligned = AcousticMatcher.alignSpectrogramFrames(reference, comparison)

        assertEquals(-3, aligned.offsetFrames)
        assertEquals(0.0, aligned.distance, 0.000001)
    }

    @Test
    fun sameSteadyToneRemainsSimilarAtDifferentDurations() {
        val first = PcmAudio(16_000, voicedSignal(intArrayOf(320), durationSeconds = 1))
        val second = PcmAudio(16_000, voicedSignal(intArrayOf(320), durationSeconds = 2))
        val differentTone = PcmAudio(16_000, voicedSignal(intArrayOf(620), durationSeconds = 2))

        val distance = AcousticMatcher.distance(first, second)
        assertTrue("Same-tone distance was $distance", distance < 0.1)
        assertTrue(distance < AcousticMatcher.distance(first, differentTone))
    }

    @Test
    fun samePhoneticSequenceRemainsSimilarAtFourTimesDuration() {
        val reference = PcmAudio(16_000, voicedSignal(intArrayOf(320, 620, 410)))
        val stretched = PcmAudio(
            16_000,
            voicedSignal(intArrayOf(320, 620, 410), durationSeconds = 4),
        )

        assertTrue(AcousticMatcher.distance(reference, stretched) < 0.1)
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

    @Test
    fun calibrationProfileCorrectsMicrophoneFeaturesBeforeComparison() {
        val reference = PcmAudio(16_000, voicedSignal(intArrayOf(320)))
        val calibrationRecording = PcmAudio(16_000, voicedSignal(intArrayOf(620)))
        val profile = AcousticMatcher.calibrationProfile(reference, calibrationRecording)

        val rawMfccDistance = AcousticMatcher.distance(reference, calibrationRecording)
        val correctedMfccDistance = AcousticMatcher.distance(reference, calibrationRecording, profile)
        val rawSpectrumDistance =
            AcousticMatcher.alignSpectrograms(reference, calibrationRecording).distance
        val correctedSpectrumDistance =
            AcousticMatcher.alignSpectrograms(reference, calibrationRecording, profile).distance

        assertTrue(correctedMfccDistance < rawMfccDistance)
        assertTrue(correctedSpectrumDistance < rawSpectrumDistance)
        assertEquals(profile, AcousticCalibrationProfile.parse(profile.serialize()))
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
