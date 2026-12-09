package com.voiceex.app

import java.io.Closeable

internal fun interface WhisperProgressListener {
    fun onProgress(progress: Int)
}

internal class WhisperEngine : Closeable {
    private var contextHandle = 0L
    private var loadedModelPath: String? = null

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
        if (!libraryLoaded) {
            System.loadLibrary("voice_whisper")
            libraryLoaded = true
        }
        if (loadedModelPath != modelPath || contextHandle == 0L) {
            releaseModel()
            contextHandle = nativeLoadModel(modelPath)
            check(contextHandle != 0L) { "Could not load the selected Whisper model." }
            loadedModelPath = modelPath
        }
        return checkNotNull(
            nativeTranscribe(
                contextHandle,
                attemptId,
                audio,
                language,
                initialPrompt,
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
