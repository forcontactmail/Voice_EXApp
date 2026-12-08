package com.voiceex.app

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.Closeable
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.sqrt

internal class WhisperAudioRecorder(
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
            SAMPLE_RATE,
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
                SAMPLE_RATE,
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
            val samples = ArrayList<Short>(SAMPLE_RATE * MAX_RECORDING_SECONDS)
            var speechDetected = false
            var silenceSamples = 0
            var recordedSamples = 0

            while (!cancelled.get() && recordedSamples < SAMPLE_RATE * MAX_RECORDING_SECONDS) {
                val count = activeRecorder.read(buffer, 0, buffer.size)
                check(count > 0) { "Could not read audio from the microphone." }
                var squareSum = 0.0
                for (index in 0 until count) {
                    val sample = buffer[index]
                    samples.add(sample)
                    squareSum += sample.toDouble() * sample
                }
                recordedSamples += count
                val rms = sqrt(squareSum / count)
                if (rms >= SPEECH_RMS_THRESHOLD) {
                    speechDetected = true
                    silenceSamples = 0
                } else if (speechDetected) {
                    silenceSamples += count
                    if (silenceSamples >= SAMPLE_RATE * END_OF_SPEECH_SECONDS) break
                } else if (recordedSamples >= SAMPLE_RATE * NO_SPEECH_TIMEOUT_SECONDS) {
                    throw IllegalStateException("No speech detected. Listening again...")
                }
            }

            if (!cancelled.get()) {
                check(speechDetected) { "No speech detected. Listening again..." }
                onRecorded(FloatArray(samples.size) { samples[it] / Short.MAX_VALUE.toFloat() })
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
        private const val SAMPLE_RATE = 16_000
        private const val MAX_RECORDING_SECONDS = 20
        private const val END_OF_SPEECH_SECONDS = 1
        private const val NO_SPEECH_TIMEOUT_SECONDS = 5
        private const val SPEECH_RMS_THRESHOLD = 600.0
    }
}
