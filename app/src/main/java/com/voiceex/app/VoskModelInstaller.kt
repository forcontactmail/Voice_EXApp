package com.voiceex.app

import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

internal class VoskModelInstaller(
    private val modelsDirectory: File,
    private val onProgress: (Float?) -> Unit,
) {
    fun install(model: VoskModelOption) {
        val downloadUrl = requireNotNull(model.downloadUrl) {
            "The bundled Vosk model cannot be downloaded."
        }
        modelsDirectory.mkdirs()
        val target = File(modelsDirectory, model.id)
        if (isInstalled(target)) return

        val archive = File(modelsDirectory, "${model.id}.zip.part")
        val staging = File(modelsDirectory, "${model.id}.installing")
        var connection: HttpURLConnection? = null
        try {
            archive.delete()
            staging.deleteRecursively()
            connection = URL(downloadUrl).openConnection() as HttpURLConnection
            connection.connectTimeout = 20_000
            connection.readTimeout = 60_000
            connection.instanceFollowRedirects = true
            check(connection.responseCode == HttpURLConnection.HTTP_OK) {
                "Сервер Vosk ответил HTTP ${connection.responseCode}."
            }

            val totalBytes = connection.contentLengthLong
            connection.inputStream.use { input ->
                archive.outputStream().buffered().use { output ->
                    val buffer = ByteArray(128 * 1024)
                    var downloadedBytes = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        downloadedBytes += count
                        onProgress(if (totalBytes > 0) {
                            (downloadedBytes.toFloat() / totalBytes).coerceIn(0f, 1f)
                        } else {
                            null
                        })
                    }
                }
            }
            check(archive.length() >= MINIMUM_ARCHIVE_BYTES) {
                "Скачанный архив Vosk слишком мал или пуст."
            }

            staging.mkdirs()
            extractSafely(archive, staging)
            val modelRoot = staging.walkTopDown()
                .firstOrNull { directory ->
                    directory.isDirectory && File(directory, "am/final.mdl").isFile
                }
                ?: error("В архиве не найдена модель Vosk (am/final.mdl).")
            if (target.exists()) check(target.deleteRecursively()) {
                "Не удалось удалить повреждённую модель Vosk ${target.name}."
            }
            check(modelRoot.renameTo(target)) {
                "Не удалось установить модель Vosk в ${target.name}."
            }
            check(isInstalled(target)) { "Установленная модель Vosk не прошла проверку." }
        } finally {
            connection?.disconnect()
            archive.delete()
            staging.deleteRecursively()
            onProgress(null)
        }
    }

    private fun extractSafely(archive: File, staging: File) {
        val canonicalRoot = staging.canonicalFile
        var extractedBytes = 0L
        var entryCount = 0
        ZipInputStream(archive.inputStream().buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entryCount++
                check(entryCount <= MAX_ARCHIVE_ENTRIES) { "Архив Vosk содержит слишком много файлов." }
                val output = File(canonicalRoot, entry.name)
                check(output.canonicalPath.startsWith(canonicalRoot.path + File.separator)) {
                    "Архив Vosk содержит недопустимый путь."
                }
                if (entry.isDirectory) {
                    output.mkdirs()
                } else {
                    output.parentFile?.mkdirs()
                    FileOutputStream(output).buffered().use { stream ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val count = zip.read(buffer)
                            if (count < 0) break
                            extractedBytes += count
                            check(extractedBytes <= MAX_EXTRACTED_BYTES) {
                                "Распакованный архив Vosk превышает допустимый размер."
                            }
                            stream.write(buffer, 0, count)
                        }
                    }
                }
                zip.closeEntry()
            }
        }
    }

    companion object {
        private const val MINIMUM_ARCHIVE_BYTES = 1_000_000L
        private const val MAX_EXTRACTED_BYTES = 2L * 1024 * 1024 * 1024
        private const val MAX_ARCHIVE_ENTRIES = 100_000

        fun isInstalled(directory: File): Boolean =
            directory.isDirectory && File(directory, "am/final.mdl").isFile
    }
}
