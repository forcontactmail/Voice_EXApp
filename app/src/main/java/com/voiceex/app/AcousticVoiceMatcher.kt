package com.voiceex.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaPlayer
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
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.sqrt

internal class AcousticVoiceMatcher(context: Context, engineName: String? = null) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()
    private val initialized = CountDownLatch(1)
    private val busy = AtomicBoolean(false)
    private val playbackAttemptId = AtomicLong()
    @Volatile private var closed = false
    @Volatile private var cancelled = false
    @Volatile private var recorder: AudioRecord? = null
    @Volatile private var playbackPlayer: MediaPlayer? = null
    @Volatile private var playbackFile: File? = null
    @Volatile private var initializationStatus = TextToSpeech.ERROR
    private val onTtsInitialized = TextToSpeech.OnInitListener { status ->
        initializationStatus = status
        initialized.countDown()
    }
    private val textToSpeech = engineName?.let { selectedEngine ->
        TextToSpeech(appContext, onTtsInitialized, selectedEngine)
    } ?: TextToSpeech(appContext, onTtsInitialized)

    data class AudioComparison(
        val referenceAudio: PcmAudio,
        val comparisonAudio: PcmAudio,
        val distance: Double,
        val normalizedSpectrogramDistance: Double,
    )

    data class Result(val comparisons: List<AudioComparison>) {
        val distances: List<Double>
            get() = comparisons.map(AudioComparison::distance)
    }

    data class CalibrationData(
        val profile: AcousticCalibrationProfile,
        val comparison: Result,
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
        calibrationProfile: AcousticCalibrationProfile? = null,
        onReadyToRecord: (() -> Unit)? = null,
        onComplete: (kotlin.Result<Result>) -> Unit,
    ) {
        enqueueComparison(
            referenceTexts,
            language,
            voiceName,
            true,
            calibrationProfile,
            onReadyToRecord,
            onComplete,
        )
    }

    fun compareReferences(
        referenceTexts: List<String>,
        language: String,
        voiceName: String?,
        onComplete: (kotlin.Result<Result>) -> Unit,
    ) {
        require(referenceTexts.size == 2) { "Exactly two reference words are needed for calibration." }
        enqueueComparison(referenceTexts, language, voiceName, false, null, null, onComplete)
    }

    fun synthesizeReference(
        text: String,
        language: String,
        voiceName: String?,
        onComplete: (kotlin.Result<PcmAudio>) -> Unit,
    ) {
        if (closed || !busy.compareAndSet(false, true)) {
            mainHandler.post {
                onComplete(kotlin.Result.failure(IllegalStateException("Audio comparison is already running.")))
            }
            return
        }
        cancelled = false
        executor.execute {
            var file: File? = null
            try {
                configureVoice(language, voiceName)
                check(!closed && !cancelled) { "Audio comparison was cancelled." }
                file = File.createTempFile("voiceex-audio-preview-", ".wav", appContext.cacheDir)
                synthesize(text, file)
                val audio = AcousticMatcher.readWav(file.readBytes())
                mainHandler.post { onComplete(kotlin.Result.success(audio)) }
            } catch (error: Exception) {
                if (!closed && !cancelled) {
                    mainHandler.post { onComplete(kotlin.Result.failure(error)) }
                }
            } finally {
                file?.delete()
                busy.set(false)
            }
        }
    }

    fun compareSamples(
        referenceAudio: PcmAudio,
        comparisonAudio: PcmAudio,
        calibrationProfile: AcousticCalibrationProfile? = null,
        onComplete: (kotlin.Result<Result>) -> Unit,
    ) {
        enqueueAudioOperation(onComplete) {
            resultFor(listOf(referenceAudio to comparisonAudio), calibrationProfile)
        }
    }

    fun createCalibrationData(
        referenceAudio: PcmAudio,
        recording: PcmAudio,
        onComplete: (kotlin.Result<CalibrationData>) -> Unit,
    ) {
        enqueueAudioOperation(onComplete) {
            val profile = AcousticMatcher.calibrationProfile(referenceAudio, recording)
            CalibrationData(
                profile = profile,
                comparison = resultFor(listOf(referenceAudio to recording)),
            )
        }
    }

    fun compareWithMicrophone(
        referenceAudio: PcmAudio,
        calibrationProfile: AcousticCalibrationProfile? = null,
        onReadyToRecord: (() -> Unit)? = null,
        onComplete: (kotlin.Result<Result>) -> Unit,
    ) {
        enqueueAudioOperation(onComplete) {
            val ready = CountDownLatch(1)
            mainHandler.post {
                try {
                    if (!closed && !cancelled) onReadyToRecord?.invoke()
                } finally {
                    ready.countDown()
                }
            }
            check(ready.await(3, TimeUnit.SECONDS)) { "Could not start microphone recording." }
            val recorded = recordUtterance()
            resultFor(listOf(referenceAudio to recorded), calibrationProfile)
        }
    }

    fun recordAudio(
        onReadyToRecord: (() -> Unit)? = null,
        onComplete: (kotlin.Result<PcmAudio>) -> Unit,
    ) {
        if (closed || !busy.compareAndSet(false, true)) {
            mainHandler.post {
                onComplete(kotlin.Result.failure(IllegalStateException("Audio comparison is already running.")))
            }
            return
        }
        cancelled = false
        executor.execute {
            var recordingResult: kotlin.Result<PcmAudio>? = null
            try {
                check(!closed && !cancelled) { "Audio recording was cancelled." }
                val ready = CountDownLatch(1)
                mainHandler.post {
                    try {
                        if (!closed && !cancelled) onReadyToRecord?.invoke()
                    } finally {
                        ready.countDown()
                    }
                }
                check(ready.await(3, TimeUnit.SECONDS)) { "Could not start microphone recording." }
                val audio = recordUtterance()
                if (!cancelled) recordingResult = kotlin.Result.success(audio)
            } catch (error: Exception) {
                if (!closed && !cancelled) {
                    recordingResult = kotlin.Result.failure(error)
                }
            } finally {
                recorder?.let { audioRecord ->
                    runCatching { audioRecord.release() }
                    recorder = null
                }
                busy.set(false)
            }
            recordingResult?.let { result ->
                if (!closed) mainHandler.post { if (!closed) onComplete(result) }
            }
        }
    }

    fun playAudio(audio: PcmAudio, onComplete: (kotlin.Result<Unit>) -> Unit) {
        if (closed) {
            mainHandler.post { onComplete(kotlin.Result.failure(IllegalStateException("Audio comparison is closed."))) }
            return
        }
        val attemptId = playbackAttemptId.incrementAndGet()
        stopPlaybackResources()
        val file = try {
            File.createTempFile("voiceex-playback-", ".wav", appContext.cacheDir)
        } catch (error: Exception) {
            mainHandler.post {
                if (!closed && playbackAttemptId.get() == attemptId) onComplete(kotlin.Result.failure(error))
            }
            return
        }
        val player = try {
            MediaPlayer()
        } catch (error: Exception) {
            file.delete()
            mainHandler.post {
                if (!closed && playbackAttemptId.get() == attemptId) onComplete(kotlin.Result.failure(error))
            }
            return
        }
        playbackFile = file
        playbackPlayer = player
        val completed = AtomicBoolean(false)
        fun finish(result: kotlin.Result<Unit>) {
            if (!completed.compareAndSet(false, true)) return
            if (playbackPlayer === player) playbackPlayer = null
            if (playbackFile === file) playbackFile = null
            runCatching { player.release() }
            file.delete()
            if (!closed && playbackAttemptId.get() == attemptId) {
                mainHandler.post {
                    if (!closed && playbackAttemptId.get() == attemptId) onComplete(result)
                }
            }
        }
        try {
            file.writeBytes(AcousticMatcher.toWavBytes(audio))
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            player.setDataSource(file.absolutePath)
            player.setOnPreparedListener { prepared ->
                if (!closed && playbackAttemptId.get() == attemptId && playbackPlayer === player) {
                    try {
                        prepared.start()
                    } catch (error: Exception) {
                        finish(kotlin.Result.failure(error))
                    }
                }
            }
            player.setOnCompletionListener {
                finish(kotlin.Result.success(Unit))
            }
            player.setOnErrorListener { _, what, extra ->
                finish(kotlin.Result.failure(IllegalStateException("Media playback failed (what=$what, extra=$extra).")))
                true
            }
            player.prepareAsync()
        } catch (error: Exception) {
            finish(kotlin.Result.failure(error))
        }
    }

    private fun enqueueComparison(
        referenceTexts: List<String>,
        language: String,
        voiceName: String?,
        recordFromMicrophone: Boolean,
        calibrationProfile: AcousticCalibrationProfile?,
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
                configureVoice(language, voiceName)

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
                val audioPairs = if (recordFromMicrophone) {
                    val recorded = requireNotNull(spokenAudio)
                    referenceAudio.map { it to recorded }
                } else {
                    listOf(referenceAudio[0] to referenceAudio[1])
                }
                mainHandler.post {
                    onComplete(kotlin.Result.success(resultFor(audioPairs, calibrationProfile)))
                }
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
        playbackAttemptId.incrementAndGet()
        stopPlaybackResources()
        recorder?.let { audioRecord ->
            runCatching { audioRecord.stop() }
        }
    }

    fun close() {
        closed = true
        cancel()
        executor.shutdownNow()
        textToSpeech.stop()
        textToSpeech.shutdown()
    }

    private fun stopPlaybackResources() {
        val player = playbackPlayer
        playbackPlayer = null
        val file = playbackFile
        playbackFile = null
        if (player != null) {
            runCatching { player.stop() }
            runCatching { player.release() }
        }
        file?.delete()
    }

    private fun configureVoice(language: String, voiceName: String?) {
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
    }

    private fun <T> enqueueAudioOperation(
        onComplete: (kotlin.Result<T>) -> Unit,
        operation: () -> T,
    ) {
        if (closed || !busy.compareAndSet(false, true)) {
            mainHandler.post {
                onComplete(kotlin.Result.failure(IllegalStateException("Audio comparison is already running.")))
            }
            return
        }
        cancelled = false
        executor.execute {
            var operationResult: kotlin.Result<T>? = null
            try {
                check(!closed && !cancelled) { "Audio comparison was cancelled." }
                val result = operation()
                if (!cancelled) operationResult = kotlin.Result.success(result)
            } catch (error: Exception) {
                if (!closed && !cancelled) {
                    operationResult = kotlin.Result.failure(error)
                }
            } finally {
                recorder?.let { audioRecord ->
                    runCatching { audioRecord.release() }
                    recorder = null
                }
                busy.set(false)
            }
            operationResult?.let { result ->
                if (!closed) mainHandler.post { if (!closed) onComplete(result) }
            }
        }
    }

    private fun resultFor(
        audioPairs: List<Pair<PcmAudio, PcmAudio>>,
        calibrationProfile: AcousticCalibrationProfile? = null,
    ): Result =
        Result(
            audioPairs.map { (reference, comparison) ->
                AudioComparison(
                    referenceAudio = reference,
                    comparisonAudio = comparison,
                    distance = calibrationProfile?.let {
                        AcousticMatcher.distance(reference, comparison, it)
                    } ?: AcousticMatcher.distance(reference, comparison),
                    normalizedSpectrogramDistance =
                        AcousticMatcher.alignSpectrograms(reference, comparison, calibrationProfile).distance,
                )
            },
        )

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
