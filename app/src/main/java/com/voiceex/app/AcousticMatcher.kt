package com.voiceex.app

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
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

internal data class AlignedSpectra(
    val referenceSpectrum: DoubleArray,
    val comparisonSpectrum: DoubleArray,
    val comparisonTimeScale: Double,
)

internal object AcousticMatcher {
    private const val TARGET_SAMPLE_RATE = 16_000
    private const val FRAME_SIZE = 400
    private const val FRAME_STEP = 160
    private const val FFT_SIZE = 512
    private const val MEL_FILTER_COUNT = 26
    private const val CEPSTRAL_COUNT = 13

    fun distance(first: PcmAudio, second: PcmAudio): Double {
        val aligned = alignedSpectra(first, second)
        val normalizedFirst = normalizeSpectrumPeak(aligned.referenceSpectrum)
        val normalizedSecond = normalizeSpectrumPeak(aligned.comparisonSpectrum)
        var sumSquares = 0.0
        for (index in normalizedFirst.indices) {
            sumSquares += (normalizedFirst[index] - normalizedSecond[index]).pow(2)
        }
        return sqrt(sumSquares / normalizedFirst.size)
    }

    fun alignedSpectra(first: PcmAudio, second: PcmAudio): AlignedSpectra {
        val firstSamples = resampleAndTrim(first)
        val secondSamples = resampleAndTrim(second)
        val firstFeatures = features(firstSamples)
        val secondFeatures = features(secondSamples)
        require(firstFeatures.isNotEmpty() && secondFeatures.isNotEmpty()) {
            "Audio must contain a voiced utterance."
        }

        val timeScale = firstFeatures.size.toDouble() / secondFeatures.size
        val alignedSecondFeatures = resampleFrames(secondFeatures, firstFeatures.size)
        val firstFrames = spectrumFrames(firstSamples)
        val secondFrames = resampleFrames(spectrumFrames(secondSamples), firstFrames.size)
        val alignment = alignFeatures(firstFeatures, alignedSecondFeatures).path
        val firstSpectrum = DoubleArray(FFT_SIZE / 2 + 1)
        val secondSpectrum = DoubleArray(FFT_SIZE / 2 + 1)
        alignment.forEach { (firstIndex, secondIndex) ->
            for (bin in firstSpectrum.indices) {
                firstSpectrum[bin] += firstFrames[firstIndex][bin]
                secondSpectrum[bin] += secondFrames[secondIndex][bin]
            }
        }
        for (bin in firstSpectrum.indices) {
            firstSpectrum[bin] /= alignment.size
            secondSpectrum[bin] /= alignment.size
        }
        return AlignedSpectra(firstSpectrum, secondSpectrum, timeScale)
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

    fun normalizeSpectrumPeak(spectrum: DoubleArray): DoubleArray {
        require(spectrum.isNotEmpty() && spectrum.all { it.isFinite() && it >= 0.0 }) {
            "Spectrum must contain finite, non-negative magnitudes."
        }
        val peak = spectrum.maxOrNull() ?: 0.0
        require(peak > 0.0) { "Cannot normalize a spectrum with zero peak magnitude." }
        return DoubleArray(spectrum.size) { spectrum[it] / peak }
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

    private fun resampleFrames(frames: List<DoubleArray>, targetSize: Int): List<DoubleArray> {
        require(frames.isNotEmpty() && targetSize > 0) {
            "Cannot align an empty spectral frame sequence."
        }
        if (frames.size == targetSize) return frames
        return List(targetSize) { targetIndex ->
            val sourcePosition = targetIndex.toDouble() * (frames.size - 1) /
                (targetSize - 1).coerceAtLeast(1)
            val left = sourcePosition.toInt().coerceIn(0, frames.lastIndex)
            val right = (left + 1).coerceAtMost(frames.lastIndex)
            val fraction = sourcePosition - left
            DoubleArray(frames.first().size) { bin ->
                frames[left][bin] * (1.0 - fraction) + frames[right][bin] * fraction
            }
        }
    }

    private data class FeatureAlignment(
        val path: List<Pair<Int, Int>>,
    )

    private fun alignFeatures(first: List<DoubleArray>, second: List<DoubleArray>): FeatureAlignment {
        val rows = first.size
        val columns = second.size
        val costs = Array(rows + 1) { DoubleArray(columns + 1) { Double.POSITIVE_INFINITY } }
        val directions = Array(rows + 1) { ByteArray(columns + 1) }
        costs[0][0] = 0.0
        for (row in 1..rows) {
            for (column in 1..columns) {
                val diagonal = costs[row - 1][column - 1]
                val vertical = costs[row - 1][column]
                val horizontal = costs[row][column - 1]
                val (previous, direction) = when {
                    diagonal <= vertical && diagonal <= horizontal -> diagonal to 0
                    vertical <= horizontal -> vertical to 1
                    else -> horizontal to 2
                }
                costs[row][column] = frameDistance(first[row - 1], second[column - 1]) + previous
                directions[row][column] = direction.toByte()
            }
        }

        val path = mutableListOf<Pair<Int, Int>>()
        var row = rows
        var column = columns
        while (row > 0 && column > 0) {
            path += (row - 1) to (column - 1)
            when (directions[row][column].toInt()) {
                0 -> {
                    row--
                    column--
                }
                1 -> row--
                else -> column--
            }
        }
        path.reverse()
        return FeatureAlignment(path)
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
