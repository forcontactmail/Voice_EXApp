package com.voiceex.app

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

internal data class PcmAudio(
    val sampleRate: Int,
    val samples: ShortArray,
)

internal data class AcousticWaveform(
    val amplitudes: DoubleArray,
    val durationSeconds: Double,
    val area: Double,
    val frameDurationSeconds: Double,
)

internal data class AlignedAcousticWaveform(
    val amplitudes: DoubleArray,
    val durationSeconds: Double,
    val area: Double,
    val timeScale: Double,
    val amplitudeScale: Double,
    val frameDurationSeconds: Double,
)

internal object AcousticMatcher {
    private const val TARGET_SAMPLE_RATE = 16_000
    private const val FRAME_SIZE = 400
    private const val FRAME_STEP = 160
    private const val WAVEFORM_FRAME_SIZE = TARGET_SAMPLE_RATE / 100
    private const val FFT_SIZE = 512
    private const val MEL_FILTER_COUNT = 26
    private const val CEPSTRAL_COUNT = 13

    fun distance(first: PcmAudio, second: PcmAudio): Double {
        val firstFeatures = features(resampleAndTrim(first))
        val secondFeatures = features(resampleAndTrim(second))
        require(firstFeatures.isNotEmpty() && secondFeatures.isNotEmpty()) {
            "Audio must contain a voiced utterance."
        }
        return alignFeatures(firstFeatures, secondFeatures)
    }

    fun waveform(audio: PcmAudio): AcousticWaveform {
        val samples = trimWaveformSilence(resample(audio))
        val frameCount = (samples.size + WAVEFORM_FRAME_SIZE - 1) / WAVEFORM_FRAME_SIZE
        val amplitudes = DoubleArray(frameCount) { frame ->
            val start = frame * WAVEFORM_FRAME_SIZE
            val end = minOf(start + WAVEFORM_FRAME_SIZE, samples.size)
            var sumSquares = 0.0
            for (index in start until end) sumSquares += samples[index] * samples[index]
            sqrt(sumSquares / (end - start))
        }
        val durationSeconds = samples.size.toDouble() / TARGET_SAMPLE_RATE
        val area = amplitudes.indices.sumOf { frame ->
            val frameSamples = minOf(WAVEFORM_FRAME_SIZE, samples.size - frame * WAVEFORM_FRAME_SIZE)
            amplitudes[frame] * frameSamples / TARGET_SAMPLE_RATE
        }
        return AcousticWaveform(
            amplitudes = amplitudes,
            durationSeconds = durationSeconds,
            area = area,
            frameDurationSeconds = WAVEFORM_FRAME_SIZE.toDouble() / TARGET_SAMPLE_RATE,
        )
    }

    fun alignWaveformToReference(
        reference: AcousticWaveform,
        comparison: AcousticWaveform,
    ): AlignedAcousticWaveform {
        require(reference.area.isFinite() && comparison.area.isFinite()) {
            "Cannot align waveforms with invalid area."
        }
        require(reference.area > 0.0 && comparison.area > 0.0 &&
            reference.durationSeconds > 0.0 && comparison.durationSeconds > 0.0
        ) {
            "Cannot align waveforms with zero area or duration."
        }
        require(reference.frameDurationSeconds > 0.0 && comparison.frameDurationSeconds > 0.0) {
            "Cannot align waveforms with zero frame duration."
        }
        val referencePeak = reference.amplitudes.maxOrNull() ?: 0.0
        val comparisonPeak = comparison.amplitudes.maxOrNull() ?: 0.0
        require(referencePeak.isFinite() && comparisonPeak.isFinite() &&
            referencePeak > 0.0 && comparisonPeak > 0.0
        ) {
            "Cannot align waveforms with zero or invalid peak amplitude."
        }
        val timeScale = reference.durationSeconds / comparison.durationSeconds
        val frameDurationSeconds = reference.frameDurationSeconds
        val frameCount = ceil(reference.durationSeconds / frameDurationSeconds)
            .toInt()
            .coerceAtLeast(1)
        val timeAlignedAmplitudes = DoubleArray(frameCount) { index ->
            val comparisonTime = index * frameDurationSeconds / timeScale
            val sourcePosition = comparisonTime / comparison.frameDurationSeconds
            val left = sourcePosition.toInt().coerceIn(0, comparison.amplitudes.lastIndex)
            val right = (left + 1).coerceAtMost(comparison.amplitudes.lastIndex)
            val fraction = (sourcePosition - left).coerceIn(0.0, 1.0)
            comparison.amplitudes[left] * (1.0 - fraction) +
                comparison.amplitudes[right] * fraction
        }
        val timeAlignedPeak = timeAlignedAmplitudes.maxOrNull() ?: 0.0
        require(timeAlignedPeak.isFinite() && timeAlignedPeak > 0.0) {
            "Cannot align waveforms with zero or invalid peak amplitude."
        }
        val amplitudeScale = referencePeak / timeAlignedPeak
        val alignedAmplitudes = DoubleArray(timeAlignedAmplitudes.size) {
            timeAlignedAmplitudes[it] * amplitudeScale
        }
        val area = alignedAmplitudes.indices.sumOf { index ->
            val frameDuration = minOf(
                frameDurationSeconds,
                (reference.durationSeconds - index * frameDurationSeconds).coerceAtLeast(0.0),
            )
            alignedAmplitudes[index] * frameDuration
        }
        return AlignedAcousticWaveform(
            amplitudes = alignedAmplitudes,
            durationSeconds = reference.durationSeconds,
            area = area,
            timeScale = timeScale,
            amplitudeScale = amplitudeScale,
            frameDurationSeconds = frameDurationSeconds,
        )
    }

    fun errorScore(distance: Double): Double {
        require(distance >= 0.0)
        return distance * 10.0
    }

    fun isMatch(distance: Double, tolerance: Int): Boolean {
        require(tolerance in 0..10)
        return errorScore(distance) <= tolerance
    }

    fun spectrum(audio: PcmAudio): DoubleArray {
        val samples = resampleAndTrim(audio)
        val frames = spectrumFrames(samples)
        val spectrum = DoubleArray(FFT_SIZE / 2 + 1)
        frames.forEach { frame ->
            for (bin in spectrum.indices) spectrum[bin] += frame[bin]
        }
        for (bin in spectrum.indices) spectrum[bin] /= frames.size
        return spectrum
    }

    fun toWavBytes(audio: PcmAudio): ByteArray {
        require(audio.sampleRate > 0) { "Audio sample rate must be positive." }
        val dataLength = audio.samples.size.toLong() * 2
        require(dataLength <= Int.MAX_VALUE - 44L) { "Audio is too large to save as WAV." }
        val bytes = ByteArray(44 + dataLength.toInt())
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        fun putAscii(value: String) {
            buffer.put(value.toByteArray(Charsets.US_ASCII))
        }

        putAscii("RIFF")
        buffer.putInt(36 + dataLength.toInt())
        putAscii("WAVE")
        putAscii("fmt ")
        buffer.putInt(16)
        buffer.putShort(1)
        buffer.putShort(1)
        buffer.putInt(audio.sampleRate)
        buffer.putInt(audio.sampleRate * 2)
        buffer.putShort(2)
        buffer.putShort(16)
        putAscii("data")
        buffer.putInt(dataLength.toInt())
        audio.samples.forEach(buffer::putShort)
        return bytes
    }

    fun readWav(bytes: ByteArray): PcmAudio {
        require(bytes.size >= 44 && ascii(bytes, 0, 4) == "RIFF" && ascii(bytes, 8, 4) == "WAVE") {
            "Synthesized audio is not a valid WAV file."
        }
        var offset = 12
        var channels = 0
        var sampleRate = 0
        var bitsPerSample = 0
        var audioFormat = 0
        var dataOffset = -1
        var dataLength = 0
        while (offset + 8 <= bytes.size) {
            val chunkName = ascii(bytes, offset, 4)
            val chunkLength = littleEndianInt(bytes, offset + 4)
            val chunkStart = offset + 8
            require(chunkLength >= 0 && chunkStart + chunkLength <= bytes.size) {
                "Synthesized audio contains an invalid WAV chunk."
            }
            when (chunkName) {
                "fmt " -> {
                    require(chunkLength >= 16) { "Synthesized WAV format header is incomplete." }
                    audioFormat = littleEndianShort(bytes, chunkStart)
                    channels = littleEndianShort(bytes, chunkStart + 2)
                    sampleRate = littleEndianInt(bytes, chunkStart + 4)
                    bitsPerSample = littleEndianShort(bytes, chunkStart + 14)
                }
                "data" -> {
                    dataOffset = chunkStart
                    dataLength = chunkLength
                }
            }
            offset = chunkStart + chunkLength + (chunkLength and 1)
        }
        require(audioFormat == 1 && channels in 1..2 && bitsPerSample == 16 && sampleRate > 0) {
            "Only mono/stereo 16-bit PCM synthesized audio is supported."
        }
        require(dataOffset >= 0 && dataLength >= channels * 2) {
            "Synthesized WAV file contains no audio samples."
        }
        val frameCount = dataLength / (channels * 2)
        val samples = ShortArray(frameCount)
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        for (frame in 0 until frameCount) {
            var sum = 0
            for (channel in 0 until channels) {
                sum += buffer.getShort(dataOffset + (frame * channels + channel) * 2).toInt()
            }
            samples[frame] = (sum / channels).toShort()
        }
        return PcmAudio(sampleRate, samples)
    }

    private fun resampleAndTrim(
        audio: PcmAudio,
        leadingAndTrailingPaddingSamples: Int = TARGET_SAMPLE_RATE / 20,
    ): DoubleArray {
        require(leadingAndTrailingPaddingSamples >= 0)
        val resampled = resample(audio)
        val peak = resampled.maxOf { kotlin.math.abs(it) }
        require(peak > 0.002) { "No speech was detected in the audio." }
        val threshold = peak * 0.035
        var start = resampled.indexOfFirst { kotlin.math.abs(it) >= threshold }
        var end = resampled.indexOfLast { kotlin.math.abs(it) >= threshold } + 1
        if (start < 0 || end <= start) return resampled
        start = (start - leadingAndTrailingPaddingSamples).coerceAtLeast(0)
        end = (end + leadingAndTrailingPaddingSamples).coerceAtMost(resampled.size)
        return resampled.copyOfRange(start, end)
    }

    private fun resample(audio: PcmAudio): DoubleArray {
        require(audio.sampleRate > 0 && audio.samples.isNotEmpty())
        return if (audio.sampleRate == TARGET_SAMPLE_RATE) {
            DoubleArray(audio.samples.size) { audio.samples[it].toDouble() / Short.MAX_VALUE }
        } else {
            val outputSize = (audio.samples.size * TARGET_SAMPLE_RATE.toDouble() / audio.sampleRate)
                .toInt()
                .coerceAtLeast(1)
            DoubleArray(outputSize) { outputIndex ->
                val sourcePosition = outputIndex * audio.sampleRate.toDouble() / TARGET_SAMPLE_RATE
                val left = sourcePosition.toInt().coerceIn(0, audio.samples.lastIndex)
                val right = (left + 1).coerceAtMost(audio.samples.lastIndex)
                val fraction = sourcePosition - left
                ((audio.samples[left] * (1.0 - fraction) + audio.samples[right] * fraction) / Short.MAX_VALUE)
            }
        }
    }

    private fun trimWaveformSilence(samples: DoubleArray): DoubleArray {
        require(samples.maxOf { kotlin.math.abs(it) } > 0.002) {
            "No speech was detected in the audio."
        }
        val frameCount = (samples.size + WAVEFORM_FRAME_SIZE - 1) / WAVEFORM_FRAME_SIZE
        val frameRms = DoubleArray(frameCount) { frame ->
            val start = frame * WAVEFORM_FRAME_SIZE
            val end = minOf(start + WAVEFORM_FRAME_SIZE, samples.size)
            var sumSquares = 0.0
            for (index in start until end) sumSquares += samples[index] * samples[index]
            sqrt(sumSquares / (end - start))
        }
        val peakRms = frameRms.maxOrNull() ?: return samples
        val initialFrameCount = minOf(frameCount, 10)
        val initialNoiseFloor = frameRms.take(initialFrameCount).sorted()[initialFrameCount / 2]
        val threshold = max(
            peakRms * 0.06,
            minOf(initialNoiseFloor * 3.0, peakRms * 0.5),
        )
        val onsetFrame = (0 until frameCount - 2).firstOrNull { frame ->
            frameRms[frame] >= threshold &&
                frameRms[frame + 1] >= threshold &&
                frameRms[frame + 2] >= threshold
        } ?: return samples
        val endFrame = frameRms.indexOfLast { it >= threshold }
        if (endFrame < onsetFrame) return samples
        val startFrame = (onsetFrame - 2).coerceAtLeast(0)
        val start = startFrame * WAVEFORM_FRAME_SIZE
        val end = minOf((endFrame + 1) * WAVEFORM_FRAME_SIZE, samples.size)
        return samples.copyOfRange(start, end)
    }

    private fun features(samples: DoubleArray): List<DoubleArray> {
        if (samples.size < FRAME_SIZE) return emptyList()
        val filters = melFilters()
        val frames = mutableListOf<DoubleArray>()
        var offset = 0
        while (offset + FRAME_SIZE <= samples.size) {
            val real = DoubleArray(FFT_SIZE)
            val imaginary = DoubleArray(FFT_SIZE)
            for (index in 0 until FRAME_SIZE) {
                val sample = samples[offset + index]
                real[index] = sample * (0.54 - 0.46 * cos(2.0 * PI * index / (FRAME_SIZE - 1)))
            }
            fft(real, imaginary)
            val power = DoubleArray(FFT_SIZE / 2 + 1) { bin ->
                (real[bin] * real[bin] + imaginary[bin] * imaginary[bin]) / FFT_SIZE
            }
            val logMels = DoubleArray(MEL_FILTER_COUNT) { filterIndex ->
                val filter = filters[filterIndex]
                var sum = 0.0
                for (bin in filter.indices) sum += power[bin] * filter[bin]
                ln(max(sum, 1e-12))
            }
            frames += DoubleArray(CEPSTRAL_COUNT) { coefficient ->
                var value = 0.0
                for (filterIndex in logMels.indices) {
                    value += logMels[filterIndex] *
                        cos(PI * coefficient * (filterIndex + 0.5) / MEL_FILTER_COUNT)
                }
                value / MEL_FILTER_COUNT
            }
            offset += FRAME_STEP
        }
        return frames
    }

    private fun spectrumFrames(samples: DoubleArray): List<DoubleArray> {
        val frames = mutableListOf<DoubleArray>()
        var offset = 0
        while (offset + FRAME_SIZE <= samples.size) {
            val real = DoubleArray(FFT_SIZE)
            val imaginary = DoubleArray(FFT_SIZE)
            for (index in 0 until FRAME_SIZE) {
                real[index] = samples[offset + index] *
                    (0.54 - 0.46 * cos(2.0 * PI * index / (FRAME_SIZE - 1)))
            }
            fft(real, imaginary)
            frames += DoubleArray(FFT_SIZE / 2 + 1) { bin ->
                sqrt(real[bin] * real[bin] + imaginary[bin] * imaginary[bin])
            }
            offset += FRAME_STEP
        }
        require(frames.isNotEmpty()) { "Audio is too short to calculate a spectrum." }
        return frames
    }

    private fun alignFeatures(first: List<DoubleArray>, second: List<DoubleArray>): Double {
        val rows = first.size
        val columns = second.size
        val costs = Array(rows + 1) { DoubleArray(columns + 1) { Double.POSITIVE_INFINITY } }
        costs[0][0] = 0.0
        for (row in 1..rows) {
            for (column in 1..columns) {
                costs[row][column] = frameDistance(first[row - 1], second[column - 1]) + minOf(
                    costs[row - 1][column],
                    costs[row][column - 1],
                    costs[row - 1][column - 1],
                )
            }
        }
        return (costs[rows][columns] / (rows + columns)).coerceAtLeast(0.0)
    }

    private fun frameDistance(first: DoubleArray, second: DoubleArray): Double {
        var sum = 0.0
        for (index in 1 until CEPSTRAL_COUNT) {
            sum += (first[index] - second[index]).pow(2)
        }
        return sqrt(sum / (CEPSTRAL_COUNT - 1))
    }

    private fun melFilters(): Array<DoubleArray> {
        fun toMel(hertz: Double) = 2595.0 * log10(1.0 + hertz / 700.0)
        fun toHertz(mel: Double) = 700.0 * (10.0.pow(mel / 2595.0) - 1.0)

        val minimumMel = toMel(80.0)
        val maximumMel = toMel(TARGET_SAMPLE_RATE / 2.0)
        val points = DoubleArray(MEL_FILTER_COUNT + 2) { index ->
            toHertz(minimumMel + (maximumMel - minimumMel) * index / (MEL_FILTER_COUNT + 1))
        }
        return Array(MEL_FILTER_COUNT) { filter ->
            val left = points[filter]
            val center = points[filter + 1]
            val right = points[filter + 2]
            DoubleArray(FFT_SIZE / 2 + 1) { bin ->
                val hertz = bin * TARGET_SAMPLE_RATE.toDouble() / FFT_SIZE
                when {
                    hertz < left || hertz > right -> 0.0
                    hertz <= center -> (hertz - left) / (center - left)
                    else -> (right - hertz) / (right - center)
                }
            }
        }
    }

    private fun fft(real: DoubleArray, imaginary: DoubleArray) {
        val size = real.size
        var reversed = 0
        for (index in 1 until size) {
            var bit = size shr 1
            while (reversed and bit != 0) {
                reversed = reversed xor bit
                bit = bit shr 1
            }
            reversed = reversed xor bit
            if (index < reversed) {
                val realValue = real[index]
                real[index] = real[reversed]
                real[reversed] = realValue
                val imaginaryValue = imaginary[index]
                imaginary[index] = imaginary[reversed]
                imaginary[reversed] = imaginaryValue
            }
        }
        var length = 2
        while (length <= size) {
            val angle = -2.0 * PI / length
            val stepReal = cos(angle)
            val stepImaginary = sin(angle)
            for (start in 0 until size step length) {
                var twiddleReal = 1.0
                var twiddleImaginary = 0.0
                for (index in 0 until length / 2) {
                    val even = start + index
                    val odd = even + length / 2
                    val oddReal = real[odd] * twiddleReal - imaginary[odd] * twiddleImaginary
                    val oddImaginary = real[odd] * twiddleImaginary + imaginary[odd] * twiddleReal
                    real[odd] = real[even] - oddReal
                    imaginary[odd] = imaginary[even] - oddImaginary
                    real[even] += oddReal
                    imaginary[even] += oddImaginary
                    val nextTwiddleReal = twiddleReal * stepReal - twiddleImaginary * stepImaginary
                    twiddleImaginary = twiddleReal * stepImaginary + twiddleImaginary * stepReal
                    twiddleReal = nextTwiddleReal
                }
            }
            length = length shl 1
        }
    }

    private fun ascii(bytes: ByteArray, offset: Int, length: Int): String =
        String(bytes, offset, length, Charsets.US_ASCII)

    private fun littleEndianShort(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or ((bytes[offset + 1].toInt() and 0xFF) shl 8)

    private fun littleEndianInt(bytes: ByteArray, offset: Int): Int =
        littleEndianShort(bytes, offset) or (littleEndianShort(bytes, offset + 2) shl 16)
}
