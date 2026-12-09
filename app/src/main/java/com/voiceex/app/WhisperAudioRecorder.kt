package com.voiceex.app

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.Closeable
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.sqrt

private const val WHISPER_SAMPLE_RATE = 16_000
internal const val WHISPER_MIN_SPEECH_DURATION_MILLIS = 250L
internal const val WHISPER_SPEECH_RMS_THRESHOLD = 600.0
private const val WHISPER_DIAGNOSTICS_TAG = "VoiceExWhisperDiag"

internal class WhisperAudioRecorder(
    private val endOfSpeechSilenceMillis: Long,
    private val onRecorded: (FloatArray) -> Unit,
    private val onError: (String) -> Unit,
) : Closeable {
    private val cancelled = AtomicBoolean(false)
    @Volatile
    private var audioRecord: AudioRecord? = null

    fun start() {
        Thread({ record() }, "WhisperAudioRecorder").start()
    }

    override fun close() {
        cancelled.set(true)
        try {
            audioRecord?.stop()
        } catch (_: IllegalStateException) {
            Unit
        }
    }

    @SuppressLint("MissingPermission")
    private fun record() {
        val minimumBuffer = AudioRecord.getMinBufferSize(
            WHISPER_SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minimumBuffer <= 0) {
            onError("Could not initialize the microphone for Whisper.")
            return
        }

        var recorder: AudioRecord? = null
        try {
            val activeRecorder = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                WHISPER_SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minimumBuffer * 2,
            )
            recorder = activeRecorder
            audioRecord = activeRecorder
            check(activeRecorder.state == AudioRecord.STATE_INITIALIZED) {
                "Could not initialize the microphone for Whisper."
            }
            activeRecorder.startRecording()
            val buffer = ShortArray((minimumBuffer / 2).coerceAtLeast(512))
            val samples = ArrayList<Short>(WHISPER_SAMPLE_RATE * MAX_RECORDING_SECONDS)
            var speechDetected = false
            var speechCandidateSamples = 0
            var speechStartIndex = -1
            var speechEndIndex = -1
            var silenceSamples = 0
            var recordedSamples = 0
            var maximumRms = 0.0
            val requiredSilenceSamples = whisperSilenceDurationSamples(endOfSpeechSilenceMillis)
            val minimumSpeechSamples = whisperSpeechDurationSamples(WHISPER_MIN_SPEECH_DURATION_MILLIS)

            while (!cancelled.get() && recordedSamples < WHISPER_SAMPLE_RATE * MAX_RECORDING_SECONDS) {
                val count = activeRecorder.read(buffer, 0, buffer.size)
                check(count > 0) { "Could not read audio from the microphone." }
                val chunkStartIndex = samples.size
                var squareSum = 0.0
                for (index in 0 until count) {
                    val sample = buffer[index]
                    samples.add(sample)
                    squareSum += sample.toDouble() * sample
                }
                recordedSamples += count
                val rms = sqrt(squareSum / count)
                maximumRms = maxOf(maximumRms, rms)
                if (rms >= WHISPER_SPEECH_RMS_THRESHOLD) {
                    speechEndIndex = samples.size
                    if (!speechDetected) {
                        if (speechCandidateSamples == 0) speechStartIndex = chunkStartIndex
                        speechCandidateSamples = whisperSpeechRunSamples(speechCandidateSamples, rms, count)
                        if (speechCandidateSamples >= minimumSpeechSamples) {
                            speechDetected = true
                            silenceSamples = 0
                            android.util.Log.d(
                                WHISPER_DIAGNOSTICS_TAG,
                                "phase=voice_detected durationMs=${speechCandidateSamples * 1000L / WHISPER_SAMPLE_RATE} rms=$rms",
                            )
                        }
                    } else {
                        silenceSamples = 0
                    }
                } else if (speechDetected) {
                    silenceSamples += count
                    if (silenceSamples >= requiredSilenceSamples) break
                } else {
                    speechCandidateSamples = whisperSpeechRunSamples(speechCandidateSamples, rms, count)
                    speechStartIndex = -1
                    speechEndIndex = -1
                    if (recordedSamples >= WHISPER_SAMPLE_RATE * NO_SPEECH_TIMEOUT_SECONDS) {
                        android.util.Log.d(
                            WHISPER_DIAGNOSTICS_TAG,
                            "phase=no_speech_timeout durationMs=${recordedSamples * 1000L / WHISPER_SAMPLE_RATE} maxRms=$maximumRms threshold=$WHISPER_SPEECH_RMS_THRESHOLD",
                        )
                        throw IllegalStateException("No speech detected. Listening again...")
                    }
                }
            }

            if (!cancelled.get()) {
                check(speechDetected) { "No speech detected. Listening again..." }
                check(speechStartIndex >= 0 && speechEndIndex > speechStartIndex) {
                    "Could not locate the recorded speech."
                }
                val speechSamples = samples.subList(speechStartIndex, speechEndIndex)
                onRecorded(FloatArray(speechSamples.size) { speechSamples[it] / Short.MAX_VALUE.toFloat() })
            }
        } catch (error: Exception) {
            if (!cancelled.get()) {
                onError(error.message ?: "Whisper microphone recording failed.")
            }
        } finally {
            audioRecord = null
            recorder?.let {
                try {
                    it.stop()
                } catch (_: IllegalStateException) {
                    Unit
                }
                it.release()
            }
        }
    }

    companion object {
        private const val MAX_RECORDING_SECONDS = 12
        private const val NO_SPEECH_TIMEOUT_SECONDS = 5
    }
}

internal fun whisperSpeechDurationSamples(durationMillis: Long): Int =
    (durationMillis.coerceAtLeast(0L) * WHISPER_SAMPLE_RATE / 1_000L)
        .coerceAtMost(Int.MAX_VALUE.toLong())
        .toInt()

internal fun whisperSpeechRunSamples(
    currentRunSamples: Int,
    rms: Double,
    sampleCount: Int,
): Int {
    require(sampleCount > 0) { "Audio sample count must be positive." }
    return if (rms >= WHISPER_SPEECH_RMS_THRESHOLD) currentRunSamples + sampleCount else 0
}

internal fun whisperSilenceDurationSamples(silenceMillis: Long): Int =
    (silenceMillis.coerceAtLeast(0L) * WHISPER_SAMPLE_RATE / 1_000L)
        .coerceAtMost(Int.MAX_VALUE.toLong())
        .toInt()
