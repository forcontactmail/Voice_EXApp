package com.voiceex.app

import java.io.Closeable

private const val WHISPER_SAMPLES_PER_AUDIO_TOKEN = 320
private const val WHISPER_TAIL_PADDING_TOKENS = 50
private const val WHISPER_MAX_AUDIO_CONTEXT_TOKENS = 1_500

internal fun interface WhisperProgressListener {
    fun onProgress(progress: Int)
}

internal class WhisperEngine : Closeable {
    private var contextHandle = 0L
    private var loadedModelPath: String? = null

    @Synchronized
    fun loadModel(modelPath: String) {
        require(modelPath.isNotBlank()) { "Whisper model path is empty." }
        if (!libraryLoaded) {
            System.loadLibrary("voice_whisper")
            libraryLoaded = true
        }
        if (contextHandle != 0L && loadedModelPath == modelPath) return

        releaseModel()
        val loadedContext = nativeLoadModel(modelPath)
        check(loadedContext != 0L) { "Could not load the selected Whisper model." }
        contextHandle = loadedContext
        loadedModelPath = modelPath
    }

    @Synchronized
    fun isModelLoaded(modelPath: String): Boolean =
        contextHandle != 0L && loadedModelPath == modelPath

    @Synchronized
    fun transcribe(
        attemptId: Long,
        modelPath: String,
        audio: FloatArray,
        language: String,
        initialPrompt: String,
        onProgress: (Int) -> Unit,
    ): String {
        require(audio.isNotEmpty()) { "No audio was recorded." }
        check(contextHandle != 0L && loadedModelPath == modelPath) {
            "The selected Whisper model is not loaded."
        }
        return checkNotNull(
            nativeTranscribe(
                contextHandle,
                attemptId,
                audio,
                language,
                initialPrompt,
                whisperAudioContextTokens(audio.size),
                WhisperProgressListener(onProgress),
            ),
        ).trim()
    }

    @Synchronized
    override fun close() {
        releaseModel()
    }

    private fun releaseModel() {
        if (contextHandle != 0L) {
            nativeFreeModel(contextHandle)
            contextHandle = 0L
            loadedModelPath = null
        }
    }

    private external fun nativeLoadModel(modelPath: String): Long
    private external fun nativeFreeModel(contextHandle: Long)
    private external fun nativeTranscribe(
        contextHandle: Long,
        attemptId: Long,
        audio: FloatArray,
        language: String,
        initialPrompt: String,
        audioContextTokens: Int,
        progressListener: WhisperProgressListener,
    ): String?

    fun cancelTranscription(attemptId: Long) {
        if (libraryLoaded) nativeCancelTranscription(attemptId)
    }

    private external fun nativeCancelTranscription(attemptId: Long)

    companion object {
        @Volatile
        private var libraryLoaded = false
    }
}

internal fun whisperInitialPrompt(phrase: Phrase?): String =
    phrase?.acceptedTranslations?.joinToString(", ").orEmpty()

internal fun whisperAudioContextTokens(audioSampleCount: Int): Int {
    require(audioSampleCount > 0) { "No audio was recorded." }
    val audioTokens =
        (audioSampleCount.toLong() + WHISPER_SAMPLES_PER_AUDIO_TOKEN - 1) /
            WHISPER_SAMPLES_PER_AUDIO_TOKEN
    return (audioTokens + WHISPER_TAIL_PADDING_TOKENS)
        .coerceAtMost(WHISPER_MAX_AUDIO_CONTEXT_TOKENS.toLong())
        .toInt()
}
