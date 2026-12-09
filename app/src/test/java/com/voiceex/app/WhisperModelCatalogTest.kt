package com.voiceex.app

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WhisperModelCatalogTest {
    @Test
    fun providesBundledMultilingualDefaultAndDownloadableAlternatives() {
        val defaultModel = WhisperModelCatalog.find(WhisperModelCatalog.DEFAULT_MODEL_ID)

        assertNotNull(defaultModel)
        assertTrue(defaultModel!!.bundled)
        assertEquals("ggml-base.bin", defaultModel.fileName)
        assertTrue(defaultModel.title.contains("мультиязычная"))

        val downloads = WhisperModelCatalog.models.filter { it.isDownloadable }
        assertEquals(3, downloads.size)
        assertTrue(downloads.all { it.downloadUrl?.startsWith("https://") == true })
        assertTrue(downloads.all { !it.fileName.contains(".en") })
    }

    @Test
    fun calculatesModelChecksumWithoutLoadingWholeFileIntoMemory() {
        val file = File.createTempFile("whisper-model-checksum", ".bin")
        try {
            file.writeText("abc")

            assertEquals(
                "a9993e364706816aba3e25717850c26c9cd0d89d",
                whisperModelSha1(file),
            )
        } finally {
            file.delete()
        }
    }
}
