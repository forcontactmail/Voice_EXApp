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
        thresholds = listOf(500, 1_000, 1_800, 3_000, 5_000, 8_000),
    ),
    WORDS_PASSIVE(
        title = "Words Passive CEFR",
        passive = true,
        words = true,
        thresholds = listOf(800, 1_500, 3_000, 5_000, 10_000, 20_000),
    ),
    PHRASES_ACTIVE(
        title = "Phrases Active CEFR",
        passive = false,
        words = false,
        thresholds = listOf(100, 300, 500, 1_000, 2_000, 3_500),
    ),
    PHRASES_PASSIVE(
        title = "Phrases Passive CEFR",
        passive = true,
        words = false,
        thresholds = listOf(200, 500, 1_000, 2_000, 4_000, 7_000),
    );

    fun levelFor(wordCount: Int): String {
        val index = thresholds.indexOfFirst { wordCount <= it }
        return when (index) {
            0 -> "A1"
            1 -> "A2"
            2 -> "B1"
            3 -> "B2"
            4 -> "C1"
            5 -> "C2"
            else -> "C2+"
        }
    }

    fun lowerBound(index: Int): Int = if (index == 0) 0 else thresholds[index - 1]

    val dictionaryPreferenceKey: String
        get() = "voicePractice.reportDictionary.$name"

    companion object {
        val levelNames = listOf("A1", "A2", "B1", "B2", "C1", "C2")
    }
}
