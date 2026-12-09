package com.voiceex.app

import java.io.File
import java.security.MessageDigest

internal data class WhisperModelOption(
    val id: String,
    val title: String,
    val size: String,
    val description: String,
    val fileName: String,
    val sha1: String,
    val minimumBytes: Long,
    val downloadUrl: String?,
    val bundled: Boolean = false,
) {
    val isDownloadable: Boolean
        get() = downloadUrl != null
}

internal object WhisperModelCatalog {
    const val DEFAULT_MODEL_ID = "base"
    const val CUSTOM_MODEL_ID = "custom"

    val models = listOf(
        WhisperModelOption(
            id = "base",
            title = "Base · мультиязычная",
            size = "142 МиБ",
            description = "Включена в приложение; при первом запуске займёт ещё 142 МиБ. Баланс скорости и качества.",
            fileName = "ggml-base.bin",
            sha1 = "465707469ff3a37a2b9b8d8f89f2f99de7299dac",
            minimumBytes = 140L * 1024 * 1024,
            downloadUrl = null,
            bundled = true,
        ),
        WhisperModelOption(
            id = "tiny",
            title = "Tiny · мультиязычная",
            size = "75 МиБ",
            description = "Быстрее, но распознаёт менее точно.",
            fileName = "ggml-tiny.bin",
            sha1 = "bd577a113a864445d4c299885e0cb97d4ba92b5f",
            minimumBytes = 74L * 1024 * 1024,
            downloadUrl = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-tiny.bin?download=true",
        ),
        WhisperModelOption(
            id = "small",
            title = "Small · мультиязычная",
            size = "466 МиБ",
            description = "Точнее, но требует больше памяти и места.",
            fileName = "ggml-small.bin",
            sha1 = "55356645c2b361a969dfd0ef2c5a50d530afd8d5",
            minimumBytes = 460L * 1024 * 1024,
            downloadUrl = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-small.bin?download=true",
        ),
        WhisperModelOption(
            id = "medium-q5_0",
            title = "Medium Q5 · мультиязычная",
            size = "514 МиБ",
            description = "Выше точность; нужно много свободной памяти.",
            fileName = "ggml-medium-q5_0.bin",
            sha1 = "7718d4c1ec62ca96998f058114db98236937490e",
            minimumBytes = 500L * 1024 * 1024,
            downloadUrl = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-medium-q5_0.bin?download=true",
        ),
    )

    fun find(id: String): WhisperModelOption? = models.firstOrNull { it.id == id }
}

internal fun whisperModelSha1(file: File): String {
    val digest = MessageDigest.getInstance("SHA-1")
    file.inputStream().buffered().use { input ->
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            digest.update(buffer, 0, count)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
}
