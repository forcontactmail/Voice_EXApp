package com.voiceex.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.content.ContextCompat
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.sqrt

internal class AcousticVoiceMatcher(context: Context) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()
    private val initialized = CountDownLatch(1)
    private val busy = AtomicBoolean(false)
    @Volatile private var closed = false
    @Volatile private var cancelled = false
    @Volatile private var recorder: AudioRecord? = null
    @Volatile private var initializationStatus = TextToSpeech.ERROR
    private val textToSpeech = TextToSpeech(appContext) { status ->
        initializationStatus = status
        initialized.countDown()
    }

    data class Result(
        val distances: List<Double>,
    )

    init {
        textToSpeech.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit

            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                utteranceId?.let { synthesisLatches.remove(it)?.countDown() }
            }

            override fun onDone(utteranceId: String?) {
                utteranceId?.let { synthesisLatches.remove(it)?.countDown() }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                utteranceId?.let { synthesisLatches.remove(it)?.countDown() }
            }

            override fun onError(utteranceId: String?, errorCode: Int) = onError(utteranceId)
        })
    }

    private val synthesisLatches = java.util.concurrent.ConcurrentHashMap<String, CountDownLatch>()

    fun compare(
        referenceTexts: List<String>,
        language: String,
        voiceName: String?,
        onReadyToRecord: (() -> Unit)? = null,
        onComplete: (kotlin.Result<Result>) -> Unit,
    ) {
        enqueueComparison(referenceTexts, language, voiceName, true, onReadyToRecord, onComplete)
    }

    fun compareReferences(
        referenceTexts: List<String>,
        language: String,
        voiceName: String?,
        onComplete: (kotlin.Result<Result>) -> Unit,
    ) {
        require(referenceTexts.size == 2) { "Exactly two reference words are needed for calibration." }
        enqueueComparison(referenceTexts, language, voiceName, false, null, onComplete)
    }

    private fun enqueueComparison(
        referenceTexts: List<String>,
        language: String,
        voiceName: String?,
        recordFromMicrophone: Boolean,
        onReadyToRecord: (() -> Unit)?,
        onComplete: (kotlin.Result<Result>) -> Unit,
    ) {
        require(referenceTexts.isNotEmpty())
        if (closed || !busy.compareAndSet(false, true)) {
            mainHandler.post {
                onComplete(kotlin.Result.failure(IllegalStateException("Audio comparison is already running.")))
            }
            return
        }
        cancelled = false
        executor.execute {
            val files = mutableListOf<File>()
            try {
                check(initialized.await(10, TimeUnit.SECONDS)) { "Text-to-speech did not initialize in time." }
                check(initializationStatus == TextToSpeech.SUCCESS) { "Text-to-speech is not available." }
                check(!closed && !cancelled) { "Audio comparison was cancelled." }

                val locale = Locale.forLanguageTag(language)
                val availableVoice = textToSpeech.voices.orEmpty().firstOrNull { it.name == voiceName }
                if (availableVoice != null) {
                    textToSpeech.voice = availableVoice
                } else {
                    val languageResult = textToSpeech.setLanguage(locale)
                    check(languageResult != TextToSpeech.LANG_MISSING_DATA &&
                        languageResult != TextToSpeech.LANG_NOT_SUPPORTED
                    ) { "No text-to-speech voice is available for $language." }
                }

                val spokenAudio = if (recordFromMicrophone) {
                    val ready = CountDownLatch(1)
                    mainHandler.post {
                        try {
                            if (!closed && !cancelled) onReadyToRecord?.invoke()
                        } finally {
                            ready.countDown()
                        }
                    }
                    check(ready.await(3, TimeUnit.SECONDS)) { "Could not start microphone recording." }
                    recordUtterance()
                } else {
                    null
                }
                val referenceAudio = referenceTexts.map { text ->
                    check(!closed && !cancelled) { "Audio comparison was cancelled." }
                    val file = File.createTempFile("voiceex-audio-", ".wav", appContext.cacheDir)
                    files += file
                    synthesize(text, file)
                    AcousticMatcher.readWav(file.readBytes())
                }
                val distances = if (recordFromMicrophone) {
                    val recorded = requireNotNull(spokenAudio)
                    referenceAudio.map { AcousticMatcher.distance(it, recorded) }
                } else {
                    listOf(AcousticMatcher.distance(referenceAudio[0], referenceAudio[1]))
                }
                mainHandler.post { onComplete(kotlin.Result.success(Result(distances))) }
            } catch (error: Exception) {
                if (!closed && !cancelled) {
                    mainHandler.post { onComplete(kotlin.Result.failure(error)) }
                }
            } finally {
                files.forEach(File::delete)
                recorder?.let { audioRecord ->
                    runCatching { audioRecord.release() }
                    recorder = null
                }
                busy.set(false)
            }
        }
    }

    fun cancel() {
        cancelled = true
        textToSpeech.stop()
        recorder?.let { audioRecord ->
            runCatching { audioRecord.stop() }
        }
    }

    fun close() {
        cancel()
        executor.shutdownNow()
        textToSpeech.stop()
        textToSpeech.shutdown()
    }

    private fun synthesize(text: String, file: File) {
        val id = UUID.randomUUID().toString()
        val latch = CountDownLatch(1)
        synthesisLatches[id] = latch
        val result = textToSpeech.synthesizeToFile(text, Bundle(), file, id)
        check(result != TextToSpeech.ERROR) { "Could not synthesize the reference word." }
        check(latch.await(20, TimeUnit.SECONDS)) { "Timed out synthesizing the reference word." }
        check(file.length() > 44) { "Text-to-speech produced no audio for the reference word." }
    }

    private fun recordUtterance(): PcmAudio {
        if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            throw SecurityException("Microphone permission is not granted.")
        }
        val sampleRate = 16_000
        val minimumBuffer = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        check(minimumBuffer > 0) { "This device cannot record 16 kHz audio." }
        val audioRecord = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            maxOf(minimumBuffer, sampleRate / 5),
        )
        check(audioRecord.state == AudioRecord.STATE_INITIALIZED) {
            audioRecord.release()
            "Could not initialize the microphone for audio comparison."
        }
        recorder = audioRecord
        val samples = ArrayList<Short>()
        val buffer = ShortArray(sampleRate / 10)
        var speechStarted = false
        var voicedSamples = 0
        var silenceSamples = 0
        val maximumSamples = sampleRate * 8
        try {
            audioRecord.startRecording()
            while (!closed && samples.size < maximumSamples) {
                val count = audioRecord.read(buffer, 0, buffer.size)
                check(count > 0) { "Microphone recording failed (code $count)." }
                var energy = 0.0
                for (index in 0 until count) {
                    val sample = buffer[index].toDouble()
                    energy += sample * sample
                }
                val rms = sqrt(energy / count)
                if (rms > 450.0) {
                    speechStarted = true
                    voicedSamples += count
                    silenceSamples = 0
                } else if (speechStarted) {
                    silenceSamples += count
                }
                for (index in 0 until count) samples += buffer[index]
                if (speechStarted && voicedSamples >= sampleRate / 5 && silenceSamples >= sampleRate * 3 / 4) {
                    break
                }
            }
        } finally {
            runCatching { audioRecord.stop() }
            recorder = null
            audioRecord.release()
        }
        check(!closed && !cancelled) { "Audio comparison was cancelled." }
        check(speechStarted && voicedSamples >= sampleRate / 5) { "No speech was detected. Try speaking closer to the microphone." }
        return PcmAudio(sampleRate, samples.toShortArray())
    }
}
