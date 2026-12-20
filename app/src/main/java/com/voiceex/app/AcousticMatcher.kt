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

internal data class AlignedSpectrogram(
    val referenceFrames: List<DoubleArray>,
    val comparisonFrames: List<DoubleArray>,
    val frameDurationSeconds: Double,
    val timeScale: Double,
    val offsetFrames: Int,
    val overlapArea: Double,
    val distance: Double,
)

internal data class AcousticCalibrationProfile(
    val mfccOffsets: List<Double>,
    val spectrumOffsets: List<Double>,
) {
    init {
        require(mfccOffsets.size == 13 && mfccOffsets.all(Double::isFinite))
        require(spectrumOffsets.size == 257 && spectrumOffsets.all(Double::isFinite))
    }

    fun serialize(): String =
        mfccOffsets.joinToString(",") + ";" + spectrumOffsets.joinToString(",")

    companion object {
        fun parse(serialized: String): AcousticCalibrationProfile? = runCatching {
            val parts = serialized.split(';')
            require(parts.size == 2)
            AcousticCalibrationProfile(
                mfccOffsets = parts[0].split(',').map(String::toDouble),
                spectrumOffsets = parts[1].split(',').map(String::toDouble),
            )
        }.getOrNull()
    }
}

internal object AcousticMatcher {
    private const val TARGET_SAMPLE_RATE = 16_000
    private const val FRAME_SIZE = 400
    private const val FRAME_STEP = 160
    private const val FFT_SIZE = 512
    private const val MEL_FILTER_COUNT = 26
    private const val CEPSTRAL_COUNT = 13
    private const val MIN_CEPSTRAL_VARIATION_FOR_NORMALIZATION = 0.25
    private const val SPECTRUM_DYNAMIC_RANGE_DB = 80.0
    private const val SPECTRUM_FLOOR_RATIO = 0.0001
    private const val MIN_TIME_SCALE = 0.125
    private const val MAX_TIME_SCALE = 8.0

    fun distance(first: PcmAudio, second: PcmAudio): Double {
        val referenceFeatures = normalizeCepstralFeatures(features(resampleAndTrim(first)))
        val comparisonFeatures = normalizeCepstralFeatures(features(resampleAndTrim(second)))
        return alignFeatures(referenceFeatures, comparisonFeatures)
    }

    fun distance(
        reference: PcmAudio,
        comparison: PcmAudio,
        calibrationProfile: AcousticCalibrationProfile,
    ): Double {
        val referenceFeatures = features(resampleAndTrim(reference))
        val comparisonFeatures = applyMfccCalibration(
            features(resampleAndTrim(comparison)),
            calibrationProfile.mfccOffsets,
        )
        return alignFeatures(referenceFeatures, comparisonFeatures)
    }

    fun calibrationProfile(reference: PcmAudio, recording: PcmAudio): AcousticCalibrationProfile {
        val referenceFeatures = features(resampleAndTrim(reference))
        val recordingFeatures = features(resampleAndTrim(recording))
        val referenceSpectrum = normalizeFramesPeak(spectrumFrames(resampleAndTrim(reference)))
        val recordingSpectrum = normalizeFramesPeak(spectrumFrames(resampleAndTrim(recording)))
        val referenceMfccMean = meanFeatureValues(referenceFeatures)
        val recordingMfccMean = meanFeatureValues(recordingFeatures)
        val referenceSpectrumMean = meanFeatureValues(referenceSpectrum)
        val recordingSpectrumMean = meanFeatureValues(recordingSpectrum)
        return AcousticCalibrationProfile(
            mfccOffsets = referenceMfccMean.indices.map {
                referenceMfccMean[it] - recordingMfccMean[it]
            },
            spectrumOffsets = referenceSpectrumMean.indices.map {
                referenceSpectrumMean[it] - recordingSpectrumMean[it]
            },
        )
    }

    fun alignSpectrograms(
        first: PcmAudio,
        second: PcmAudio,
        calibrationProfile: AcousticCalibrationProfile? = null,
    ): AlignedSpectrogram {
        val referenceFrames = normalizeFramesPeak(spectrumFrames(resampleAndTrim(first)))
        val comparisonFrames = normalizeFramesPeak(spectrumFrames(resampleAndTrim(second)))
        val correctedComparisonFrames = calibrationProfile?.let {
            applySpectrumCalibration(comparisonFrames, it.spectrumOffsets)
        } ?: comparisonFrames
        return alignNormalizedSpectrogramFrames(referenceFrames, correctedComparisonFrames)
    }

    internal fun alignSpectrogramFrames(
        reference: List<DoubleArray>,
        comparison: List<DoubleArray>,
    ): AlignedSpectrogram {
        require(reference.isNotEmpty() && comparison.isNotEmpty()) {
            "Cannot align an empty spectrogram."
        }
        val frequencyBins = reference.first().size
        require(frequencyBins > 0 && reference.all { it.size == frequencyBins } &&
            comparison.all { it.size == frequencyBins }
        ) {
            "Spectrogram frames must have the same frequency bins."
        }
        require(reference.all { frame -> frame.all { it.isFinite() && it >= 0.0 } } &&
            comparison.all { frame -> frame.all { it.isFinite() && it >= 0.0 } }
        ) {
            "Spectrogram magnitudes must be finite and non-negative."
        }

        return alignNormalizedSpectrogramFrames(
            normalizeFramesPeak(reference),
            normalizeFramesPeak(comparison),
        )
    }

    private fun alignNormalizedSpectrogramFrames(
        normalizedReference: List<DoubleArray>,
        normalizedComparison: List<DoubleArray>,
    ): AlignedSpectrogram {
        require(normalizedReference.isNotEmpty() && normalizedComparison.isNotEmpty()) {
            "Cannot align an empty spectrogram."
        }
        val frequencyBins = normalizedReference.first().size
        require(frequencyBins > 0 && normalizedReference.all { it.size == frequencyBins } &&
            normalizedComparison.all { it.size == frequencyBins }
        ) {
            "Spectrogram frames must have the same frequency bins."
        }
        require(normalizedReference.all { frame -> frame.all { it.isFinite() && it >= 0.0 } } &&
            normalizedComparison.all { frame -> frame.all { it.isFinite() && it >= 0.0 } }
        ) {
            "Spectrogram magnitudes must be finite and non-negative."
        }
        val durationScale = (normalizedReference.size.toDouble() / normalizedComparison.size)
            .coerceIn(MIN_TIME_SCALE, MAX_TIME_SCALE)

        var best = findBestOffset(normalizedReference, normalizedComparison, 1.0)
        val ratioCandidate = findBestOffset(normalizedReference, normalizedComparison, durationScale)
        if (isBetterAlignment(ratioCandidate, best, durationScale)) best = ratioCandidate

        var scaleStep = 2.0
        for (iteration in 0 until 32) {
            if (scaleStep < 1.002) break
            val candidates = listOf(
                (best.timeScale / scaleStep).coerceIn(MIN_TIME_SCALE, MAX_TIME_SCALE),
                (best.timeScale * scaleStep).coerceIn(MIN_TIME_SCALE, MAX_TIME_SCALE),
            ).distinct().map { scale ->
                findBestOffset(normalizedReference, normalizedComparison, scale)
            }
            val improved = candidates.filter { isBetterAlignment(it, best, durationScale) }
                .maxWithOrNull(
                    compareBy<AlignmentCandidate> { it.overlapScore }
                        .thenBy { -kotlin.math.abs(it.timeScale - durationScale) },
                )
            if (improved != null) {
                best = improved
            } else {
                scaleStep = sqrt(scaleStep)
            }
        }

        val alignedComparison = alignFramesToReference(
            normalizedComparison,
            normalizedReference.size,
            best.offsetFrames,
            best.timeScale,
        )
        val alignedComparisonNormalized = scaleFramesPeak(alignedComparison)
        var overlapArea = 0.0
        var unionArea = 0.0
        for (frameIndex in normalizedReference.indices) {
            for (bin in 0 until frequencyBins) {
                val referenceMagnitude = normalizedReference[frameIndex][bin]
                val comparisonMagnitude = alignedComparisonNormalized[frameIndex][bin]
                overlapArea += min(referenceMagnitude, comparisonMagnitude)
                unionArea += maxOf(referenceMagnitude, comparisonMagnitude)
            }
        }
        val distance = if (unionArea > 0.0) {
            (1.0 - overlapArea / unionArea).coerceIn(0.0, 1.0)
        } else {
            1.0
        }
        return AlignedSpectrogram(
            referenceFrames = normalizedReference,
            comparisonFrames = alignedComparisonNormalized,
            frameDurationSeconds = FRAME_STEP.toDouble() / TARGET_SAMPLE_RATE,
            timeScale = best.timeScale,
            offsetFrames = best.offsetFrames,
            overlapArea = overlapArea,
            distance = distance,
        )
    }

    private fun applyMfccCalibration(
        frames: List<DoubleArray>,
        offsets: List<Double>,
    ): List<DoubleArray> =
        frames.map { frame ->
            DoubleArray(frame.size) { coefficient -> frame[coefficient] + offsets[coefficient] }
        }

    private fun applySpectrumCalibration(
        frames: List<DoubleArray>,
        offsets: List<Double>,
    ): List<DoubleArray> =
        frames.map { frame ->
            DoubleArray(frame.size) { bin -> (frame[bin] + offsets[bin]).coerceIn(0.0, 1.0) }
        }

    private fun meanFeatureValues(frames: List<DoubleArray>): DoubleArray {
        require(frames.isNotEmpty())
        val featureCount = frames.first().size
        require(frames.all { it.size == featureCount })
        return DoubleArray(featureCount) { feature ->
            frames.sumOf { it[feature] } / frames.size
        }
    }

    fun errorScore(distance: Double): Double {
        require(distance >= 0.0)
        return distance * 10.0
    }

    fun isMatch(distance: Double, tolerance: Int): Boolean {
        require(tolerance in 0..10)
        return errorScore(distance) <= tolerance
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
        require(samples.size >= FRAME_SIZE) { "Audio is too short to compare." }
        val filters = melFilters()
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
            val power = DoubleArray(FFT_SIZE / 2 + 1) { bin ->
                (real[bin] * real[bin] + imaginary[bin] * imaginary[bin]) / FFT_SIZE
            }
            val logMels = DoubleArray(MEL_FILTER_COUNT) { filterIndex ->
                var sum = 0.0
                for (bin in power.indices) sum += power[bin] * filters[filterIndex][bin]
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

    private fun normalizeCepstralFeatures(frames: List<DoubleArray>): List<DoubleArray> {
        require(frames.isNotEmpty()) { "Audio must contain a voiced utterance." }
        val means = DoubleArray(CEPSTRAL_COUNT) { coefficient ->
            frames.sumOf { it[coefficient] } / frames.size
        }
        val variance = (1 until CEPSTRAL_COUNT).sumOf { coefficient ->
            frames.sumOf { (it[coefficient] - means[coefficient]).pow(2) }
        } / (frames.size * (CEPSTRAL_COUNT - 1))
        if (sqrt(variance) < MIN_CEPSTRAL_VARIATION_FOR_NORMALIZATION) return frames

        return frames.map { frame ->
            DoubleArray(CEPSTRAL_COUNT) { coefficient ->
                if (coefficient == 0) frame[coefficient]
                else frame[coefficient] - means[coefficient]
            }
        }
    }

    private fun alignFeatures(first: List<DoubleArray>, second: List<DoubleArray>): Double {
        val rows = first.size
        val columns = second.size
        val costs = Array(rows + 1) { DoubleArray(columns + 1) { Double.POSITIVE_INFINITY } }
        val pathLengths = Array(rows + 1) { IntArray(columns + 1) }
        costs[0][0] = 0.0
        for (row in 1..rows) {
            for (column in 1..columns) {
                val firstProgress = (row - 1).toDouble() / (rows - 1).coerceAtLeast(1)
                val secondProgress = (column - 1).toDouble() / (columns - 1).coerceAtLeast(1)
                if (kotlin.math.abs(firstProgress - secondProgress) > 0.25) continue

                val predecessors = listOf(
                    costs[row - 1][column - 1] to pathLengths[row - 1][column - 1],
                    costs[row - 1][column] to pathLengths[row - 1][column],
                    costs[row][column - 1] to pathLengths[row][column - 1],
                )
                val (previousCost, previousLength) = predecessors.minBy { it.first }
                if (!previousCost.isFinite()) continue
                costs[row][column] = previousCost +
                    frameDistance(first[row - 1], second[column - 1])
                pathLengths[row][column] = previousLength + 1
            }
        }
        val pathLength = pathLengths[rows][columns]
        require(pathLength > 0) { "Could not align the speech features." }
        return costs[rows][columns] / pathLength
    }

    private fun frameDistance(first: DoubleArray, second: DoubleArray): Double {
        val squaredDifference = (1 until CEPSTRAL_COUNT).sumOf { coefficient ->
            (first[coefficient] - second[coefficient]).pow(2)
        }
        return sqrt(squaredDifference / (CEPSTRAL_COUNT - 1))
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
            val magnitudes = DoubleArray(FFT_SIZE / 2 + 1) { bin ->
                sqrt(real[bin] * real[bin] + imaginary[bin] * imaginary[bin])
            }
            frames += DoubleArray(magnitudes.size) { bin ->
                var smoothedMagnitude = 0.0
                var weightTotal = 0
                for (offset in -2..2) {
                    val weight = 3 - kotlin.math.abs(offset)
                    val neighboringBin = (bin + offset).coerceIn(0, magnitudes.lastIndex)
                    smoothedMagnitude += magnitudes[neighboringBin] * weight
                    weightTotal += weight
                }
                smoothedMagnitude / weightTotal
            }
            offset += FRAME_STEP
        }
        require(frames.isNotEmpty()) { "Audio is too short to calculate a spectrum." }
        return frames
    }

    private data class AlignmentCandidate(
        val timeScale: Double,
        val offsetFrames: Int,
        val overlapArea: Double,
        val overlapScore: Double,
    )

    private fun normalizeFramesPeak(frames: List<DoubleArray>): List<DoubleArray> {
        require(frames.isNotEmpty()) { "Cannot normalize an empty spectrogram." }
        val peak = frames.maxOf { frame -> frame.maxOrNull() ?: 0.0 }
        require(peak.isFinite() && peak > 0.0) {
            "Cannot normalize a spectrogram with zero peak magnitude."
        }
        val logarithmicFrames = frames.map { frame ->
            DoubleArray(frame.size) { bin ->
                val relativeMagnitude = (frame[bin] / peak).coerceAtLeast(SPECTRUM_FLOOR_RATIO)
                ((20.0 * log10(relativeMagnitude) + SPECTRUM_DYNAMIC_RANGE_DB) /
                    SPECTRUM_DYNAMIC_RANGE_DB).coerceIn(0.0, 1.0)
            }
        }
        val smoothedFrames = logarithmicFrames.indices.map { frameIndex ->
            val previous = logarithmicFrames[(frameIndex - 1).coerceAtLeast(0)]
            val current = logarithmicFrames[frameIndex]
            val next = logarithmicFrames[(frameIndex + 1).coerceAtMost(logarithmicFrames.lastIndex)]
            DoubleArray(current.size) { bin ->
                (previous[bin] + 2.0 * current[bin] + next[bin]) / 4.0
            }
        }
        return scaleFramesPeak(smoothedFrames)
    }

    private fun scaleFramesPeak(frames: List<DoubleArray>): List<DoubleArray> {
        val peak = frames.maxOf { frame -> frame.maxOrNull() ?: 0.0 }
        require(peak.isFinite() && peak > 0.0) {
            "Cannot normalize an aligned spectrogram with zero peak magnitude."
        }
        return frames.map { frame -> DoubleArray(frame.size) { frame[it] / peak } }
    }

    private fun findBestOffset(
        reference: List<DoubleArray>,
        comparison: List<DoubleArray>,
        timeScale: Double,
    ): AlignmentCandidate {
        val referenceArea = reference.sumOf { frame -> frame.sum() }
        val scaledComparisonArea = comparison.sumOf { frame -> frame.sum() } * timeScale
        val maxOffset = (reference.size + ceil(comparison.size * timeScale))
            .toInt()
            .coerceAtMost(20_000)
        fun candidateAt(offset: Int): AlignmentCandidate {
            var commonArea = 0.0
            for (referenceIndex in reference.indices) {
                val comparisonPosition = (referenceIndex - offset) / timeScale
                if (comparisonPosition !in 0.0..comparison.lastIndex.toDouble()) continue
                val left = comparisonPosition.toInt()
                val right = (left + 1).coerceAtMost(comparison.lastIndex)
                val fraction = comparisonPosition - left
                for (bin in reference[referenceIndex].indices) {
                    val comparisonMagnitude = comparison[left][bin] * (1.0 - fraction) +
                        comparison[right][bin] * fraction
                    commonArea += min(reference[referenceIndex][bin], comparisonMagnitude)
                }
            }
            val unionArea = referenceArea + scaledComparisonArea - commonArea
            val overlapScore = if (unionArea > 0.0) commonArea / unionArea else 0.0
            return AlignmentCandidate(timeScale, offset, commonArea, overlapScore)
        }

        var best = candidateAt(-maxOffset)
        for (offset in -maxOffset..reference.lastIndex step 8) {
            val candidate = candidateAt(offset)
            if (isBetterAlignment(candidate, best, timeScale)) best = candidate
        }
        val refineStart = (best.offsetFrames - 8).coerceAtLeast(-maxOffset)
        val refineEnd = (best.offsetFrames + 8).coerceAtMost(reference.lastIndex)
        for (offset in refineStart..refineEnd) {
            val candidate = candidateAt(offset)
            if (isBetterAlignment(candidate, best, timeScale)) best = candidate
        }
        return best
    }

    private fun isBetterAlignment(
        candidate: AlignmentCandidate,
        current: AlignmentCandidate,
        durationScale: Double,
    ): Boolean {
        if (candidate.overlapScore > current.overlapScore + 1e-9) return true
        if (kotlin.math.abs(candidate.overlapScore - current.overlapScore) > 1e-9) return false
        val candidateScaleDistance = kotlin.math.abs(candidate.timeScale - durationScale)
        val currentScaleDistance = kotlin.math.abs(current.timeScale - durationScale)
        return candidateScaleDistance < currentScaleDistance - 1e-9 ||
            (kotlin.math.abs(candidateScaleDistance - currentScaleDistance) <= 1e-9 &&
                kotlin.math.abs(candidate.offsetFrames) < kotlin.math.abs(current.offsetFrames))
    }

    private fun alignFramesToReference(
        comparison: List<DoubleArray>,
        referenceFrameCount: Int,
        offsetFrames: Int,
        timeScale: Double,
    ): List<DoubleArray> = List(referenceFrameCount) { referenceIndex ->
        val comparisonPosition = (referenceIndex - offsetFrames) / timeScale
        if (comparisonPosition !in 0.0..comparison.lastIndex.toDouble()) {
            DoubleArray(comparison.first().size)
        } else {
            val left = comparisonPosition.toInt()
            val right = (left + 1).coerceAtMost(comparison.lastIndex)
            val fraction = comparisonPosition - left
            DoubleArray(comparison.first().size) { bin ->
                comparison[left][bin] * (1.0 - fraction) + comparison[right][bin] * fraction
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
