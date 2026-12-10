package com.voiceex.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class WordCefrReportTest {
    @Test
    fun neverAnsweredCounterUsesNineDigitSentinel() {
        assertEquals(999_999_999, PracticeDatabase.UNANSWERED_ERROR_COUNT)
    }

    @Test
    fun activeScaleUsesCumulativeLevelBoundaries() {
        assertEquals("A1", WordCefrReport.WORDS_ACTIVE.levelFor(585))
        assertEquals("A2", WordCefrReport.WORDS_ACTIVE.levelFor(586))
        assertEquals("B1", WordCefrReport.WORDS_ACTIVE.levelFor(1_106))
        assertEquals("B2", WordCefrReport.WORDS_ACTIVE.levelFor(1_561))
        assertEquals("C1", WordCefrReport.WORDS_ACTIVE.levelFor(3_249))
        assertEquals("C2+", WordCefrReport.WORDS_ACTIVE.levelFor(3_250))
    }

    @Test
    fun passiveScaleUsesItsOwnCumulativeLevelBoundaries() {
        assertEquals("A1", WordCefrReport.WORDS_PASSIVE.levelFor(900))
        assertEquals("A2", WordCefrReport.WORDS_PASSIVE.levelFor(901))
        assertEquals("B1", WordCefrReport.WORDS_PASSIVE.levelFor(1_701))
        assertEquals("B2", WordCefrReport.WORDS_PASSIVE.levelFor(2_401))
        assertEquals("C1", WordCefrReport.WORDS_PASSIVE.levelFor(4_999))
        assertEquals("C2+", WordCefrReport.WORDS_PASSIVE.levelFor(5_000))
    }

    @Test
    fun phraseReportsHaveSeparateNamesAndCurrentlyReuseDirectionThresholds() {
        assertEquals("Phrases Active CEFR", WordCefrReport.PHRASES_ACTIVE.title)
        assertEquals("Phrases Passive CEFR", WordCefrReport.PHRASES_PASSIVE.title)
        assertEquals(WordCefrReport.WORDS_ACTIVE.thresholds, WordCefrReport.PHRASES_ACTIVE.thresholds)
        assertEquals(WordCefrReport.WORDS_PASSIVE.thresholds, WordCefrReport.PHRASES_PASSIVE.thresholds)
        assertNotEquals(
            WordCefrReport.WORDS_ACTIVE.dictionaryPreferenceKey,
            WordCefrReport.PHRASES_ACTIVE.dictionaryPreferenceKey,
        )
        assertNotEquals(
            WordCefrReport.WORDS_PASSIVE.dictionaryPreferenceKey,
            WordCefrReport.PHRASES_PASSIVE.dictionaryPreferenceKey,
        )
    }

    @Test
    fun passiveCounterIsUsedOnlyForEnglishOrGermanToRussianDirection() {
        assertEquals(
            true,
            isPassiveRecognitionDirection(
                Phrase("house", "дом").copy(promptLanguageCode = "EN", answerLanguageCode = "RU"),
            ),
        )
        assertEquals(
            true,
            isPassiveRecognitionDirection(
                Phrase("Haus", "дом").copy(promptLanguageCode = "DE", answerLanguageCode = "RU"),
            ),
        )
        assertEquals(
            false,
            isPassiveRecognitionDirection(
                Phrase("дом", "house").copy(promptLanguageCode = "RU", answerLanguageCode = "EN"),
            ),
        )
    }
}
