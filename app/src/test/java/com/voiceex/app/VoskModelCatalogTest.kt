package com.voiceex.app

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoskModelCatalogTest {
    @Test
    fun defaultsToTheRequestedEnglishLookaheadModel() {
        val model = VoskModelCatalog.find(VoskModelCatalog.DEFAULT_MODEL_ID)

        assertEquals("en-us-0.22-lgraph", model?.id)
        assertEquals("EN", model?.languageCode)
        assertTrue(model?.bundled == true)
        assertEquals("vosk/vosk-model-en-us-0.22-lgraph", model?.bundledAssetPath)
        assertNull(model?.downloadUrl)
        assertTrue(VoskModelCatalog.models.filterNot { it.bundled }.all { it.downloadUrl != null })
    }

    @Test
    fun onlyOffersModelsMatchingEnglishGermanAndRussianPractice() {
        assertTrue(VoskModelCatalog.models.any { it.languageCode == "EN" })
        assertTrue(VoskModelCatalog.models.any { it.languageCode == "DE" })
        assertTrue(VoskModelCatalog.models.any { it.languageCode == "RU" })
        assertTrue(VoskModelCatalog.supportsLanguage("small-de-0.15", "de-DE"))
        assertFalse(VoskModelCatalog.supportsLanguage("small-de-0.15", "en-US"))
    }

    @Test
    fun hintGrammarContainsAcceptedAnswersAndVoiceCommandsButCleanModeHasNone() {
        val phrase = Phrase("дом", "house", listOf("house", "a home"))

        val grammar = voskGrammar(
            phrase = phrase,
            languageCode = "RU",
            enabled = true,
            commandLanguageCode = "EN",
        )

        assertTrue(grammar.orEmpty().startsWith("["))
        assertTrue(grammar.orEmpty().contains("\"house\""))
        assertTrue(grammar.orEmpty().contains("\"a home\""))
        assertTrue(grammar.orEmpty().contains("\"Repeat\""))
        assertTrue(grammar.orEmpty().contains("\"[unk]\""))
        assertNull(voskGrammar(phrase, "EN", enabled = false))
    }

    @Test
    fun modelIsInstalledOnlyWhenExpectedAcousticModelFileExists() {
        val modelDirectory = Files.createTempDirectory("vosk-model-check").toFile()
        try {
            assertFalse(VoskModelInstaller.isInstalled(modelDirectory))
            val acousticModel = File(modelDirectory, "am/final.mdl")
            acousticModel.parentFile?.mkdirs()
            acousticModel.writeText("model")
            assertTrue(VoskModelInstaller.isInstalled(modelDirectory))
        } finally {
            modelDirectory.deleteRecursively()
        }
    }
}
