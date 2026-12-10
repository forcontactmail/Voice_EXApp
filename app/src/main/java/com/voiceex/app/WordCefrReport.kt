package com.voiceex.app

internal enum class WordCefrReport(
    val title: String,
    val passive: Boolean,
    val words: Boolean,
    val thresholds: List<Int>,
) {
    WORDS_ACTIVE(
        title = "Words Active CEFR",
        passive = false,
        words = true,
        thresholds = listOf(585, 1_105, 1_560, 2_406, 3_249),
    ),
    WORDS_PASSIVE(
        title = "Words Passive CEFR",
        passive = true,
        words = true,
        thresholds = listOf(900, 1_700, 2_400, 3_701, 4_999),
    ),
    PHRASES_ACTIVE(
        title = "Phrases Active CEFR",
        passive = false,
        words = false,
        thresholds = listOf(585, 1_105, 1_560, 2_406, 3_249),
    ),
    PHRASES_PASSIVE(
        title = "Phrases Passive CEFR",
        passive = true,
        words = false,
        thresholds = listOf(900, 1_700, 2_400, 3_701, 4_999),
    );

    fun levelFor(wordCount: Int): String {
        val index = thresholds.indexOfFirst { wordCount <= it }
        return when (index) {
            0 -> "A1"
            1 -> "A2"
            2 -> "B1"
            3 -> "B2"
            4 -> "C1"
            else -> "C2+"
        }
    }

    fun lowerBound(index: Int): Int = if (index == 0) 0 else thresholds[index - 1]

    val dictionaryPreferenceKey: String
        get() = "voicePractice.reportDictionary.$name"

    companion object {
        val levelNames = listOf("A1", "A2", "B1", "B2", "C1")
    }
}
