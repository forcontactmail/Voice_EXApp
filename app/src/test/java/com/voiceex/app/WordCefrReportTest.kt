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
        assertEquals("A1", WordCefrReport.WORDS_ACTIVE.levelFor(500))
        assertEquals("A2", WordCefrReport.WORDS_ACTIVE.levelFor(501))
        assertEquals("B1", WordCefrReport.WORDS_ACTIVE.levelFor(1_800))
        assertEquals("B2", WordCefrReport.WORDS_ACTIVE.levelFor(3_000))
        assertEquals("C1", WordCefrReport.WORDS_ACTIVE.levelFor(5_000))
        assertEquals("C2", WordCefrReport.WORDS_ACTIVE.levelFor(8_000))
        assertEquals("C2+", WordCefrReport.WORDS_ACTIVE.levelFor(8_001))
    }

    @Test
    fun passiveScaleUsesItsOwnCumulativeLevelBoundaries() {
        assertEquals("A1", WordCefrReport.WORDS_PASSIVE.levelFor(800))
        assertEquals("A2", WordCefrReport.WORDS_PASSIVE.levelFor(801))
        assertEquals("B1", WordCefrReport.WORDS_PASSIVE.levelFor(3_000))
        assertEquals("B2", WordCefrReport.WORDS_PASSIVE.levelFor(5_000))
        assertEquals("C1", WordCefrReport.WORDS_PASSIVE.levelFor(10_000))
        assertEquals("C2", WordCefrReport.WORDS_PASSIVE.levelFor(20_000))
        assertEquals("C2+", WordCefrReport.WORDS_PASSIVE.levelFor(20_001))
    }

    @Test
    fun phraseReportsHaveSeparateNamesAndDirectionThresholds() {
        assertEquals("Phrases Active CEFR", WordCefrReport.PHRASES_ACTIVE.title)
        assertEquals("Phrases Passive CEFR", WordCefrReport.PHRASES_PASSIVE.title)
        assertEquals(listOf(100, 300, 500, 1_000, 2_000, 3_500), WordCefrReport.PHRASES_ACTIVE.thresholds)
        assertEquals(listOf(200, 500, 1_000, 2_000, 4_000, 7_000), WordCefrReport.PHRASES_PASSIVE.thresholds)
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
