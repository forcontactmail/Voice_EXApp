package com.voiceex.app

import org.junit.Assert.assertEquals
import org.junit.Test

class WordCefrReportTest {
    @Test
    fun activeScaleUsesCumulativeLevelBoundaries() {
        assertEquals("A1", WordCefrReport.ACTIVE.levelFor(585))
        assertEquals("A2", WordCefrReport.ACTIVE.levelFor(586))
        assertEquals("B1", WordCefrReport.ACTIVE.levelFor(1_106))
        assertEquals("B2", WordCefrReport.ACTIVE.levelFor(1_561))
        assertEquals("C1", WordCefrReport.ACTIVE.levelFor(3_249))
        assertEquals("C2+", WordCefrReport.ACTIVE.levelFor(3_250))
    }

    @Test
    fun passiveScaleUsesItsOwnCumulativeLevelBoundaries() {
        assertEquals("A1", WordCefrReport.PASSIVE.levelFor(900))
        assertEquals("A2", WordCefrReport.PASSIVE.levelFor(901))
        assertEquals("B1", WordCefrReport.PASSIVE.levelFor(1_701))
        assertEquals("B2", WordCefrReport.PASSIVE.levelFor(2_401))
        assertEquals("C1", WordCefrReport.PASSIVE.levelFor(4_999))
        assertEquals("C2+", WordCefrReport.PASSIVE.levelFor(5_000))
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
