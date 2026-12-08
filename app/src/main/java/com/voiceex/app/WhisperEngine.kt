package com.voiceex.app

import java.io.Closeable

internal class WhisperEngine : Closeable {
    private var contextHandle = 0L
    private var loadedModelPath: String? = null

    @Synchronized
    fun transcribe(
        modelPath: String,
        audio: FloatArray,
        language: String,
        initialPrompt: String,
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
        return checkNotNull(nativeTranscribe(contextHandle, audio, language, initialPrompt)).trim()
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
        audio: FloatArray,
        language: String,
        initialPrompt: String,
    ): String?

    companion object {
        private var libraryLoaded = false
    }
}

internal fun whisperInitialPrompt(phrase: Phrase?): String =
    phrase?.acceptedTranslations?.joinToString(", ").orEmpty()
