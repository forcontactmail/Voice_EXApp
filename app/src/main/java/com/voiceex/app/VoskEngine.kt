package com.voiceex.app

import org.vosk.Model
import org.vosk.Recognizer
import java.io.Closeable

internal class VoskEngine : Closeable {
    private var model: Model? = null
    private var loadedModelPath: String? = null

    @Synchronized
    fun loadModel(modelPath: String) {
        require(modelPath.isNotBlank()) { "Vosk model path is empty." }
        if (loadedModelPath == modelPath && model != null) return
        closeModel()
        model = Model(modelPath)
        loadedModelPath = modelPath
    }

    @Synchronized
    fun isModelLoaded(modelPath: String): Boolean =
        model != null && loadedModelPath == modelPath

    @Synchronized
    fun createRecognizer(grammar: String?): Recognizer {
        val activeModel = checkNotNull(model) { "Vosk model is not loaded." }
        return if (grammar == null) {
            Recognizer(activeModel, SAMPLE_RATE)
        } else {
            Recognizer(activeModel, SAMPLE_RATE, grammar)
        }
    }

    @Synchronized
    override fun close() {
        closeModel()
    }

    private fun closeModel() {
        model?.close()
        model = null
        loadedModelPath = null
    }

    companion object {
        const val SAMPLE_RATE = 16_000.0f
    }
}
