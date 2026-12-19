package com.voiceex.app

import java.util.Locale
import kotlin.math.roundToInt

data class Phrase(
    val prompt: String,
    val translation: String,
    val acceptedTranslations: List<String> = listOf(translation),
    val questionId: Long? = null,
    val cefr: String = CefrEstimator.estimate(translation),
    val isWord: Boolean = false,
    val frequency: Int = 0,
    val errorCount: Int = 0,
    val passiveErrorCount: Int = 0,
    val hierarchyId: Long? = null,
    val active: Boolean = true,
    val assetPath: String = "",
    val promptLanguageCode: String = "RU",
    val answerLanguageCode: String = "EN",
) {
    fun acceptsTranslation(answer: String): Boolean {
        val normalizedAnswer = normalizeAnswer(answer)
        return acceptedTranslations.any { normalizeAnswer(it) == normalizedAnswer }
    }
}

fun Phrase.withDirectionReversed(
    reversed: Boolean,
    studyLanguageCode: String,
    primaryLanguageCode: String = "RU",
): Phrase {
    val studyCode = studyLanguageCode.uppercase(Locale.US)
    val primaryCode = primaryLanguageCode.uppercase(Locale.US)
    if (!reversed) {
        return copy(promptLanguageCode = primaryCode, answerLanguageCode = studyCode)
    }
    return copy(
        prompt = translation,
        translation = prompt,
        acceptedTranslations = listOf(prompt),
        promptLanguageCode = studyCode,
        answerLanguageCode = primaryCode,
    )
}

fun isPassiveRecognitionDirection(phrase: Phrase): Boolean =
    phrase.promptLanguageCode.uppercase(Locale.US) in setOf("EN", "DE") &&
        phrase.answerLanguageCode.equals("RU", ignoreCase = true)

fun questionsFromSelectedAssets(
    assetQuestions: Map<String, List<Phrase>>,
    selectedAssetPaths: Set<String>,
): List<Phrase> = assetQuestions.entries
    .filter { it.key in selectedAssetPaths }
    .flatMap { it.value }

fun shouldStartWorkOnMistakes(
    isWorkingOnMistakes: Boolean,
    uniqueMistakeCount: Int,
    threshold: Int,
    repetitions: Int = 1,
): Boolean = repetitions > 0 &&
    threshold > 0 &&
    !isWorkingOnMistakes &&
    uniqueMistakeCount >= threshold

fun repeatQuestionsForWorkOnMistakes(questions: List<Phrase>, repetitions: Int): List<Phrase> =
    if (repetitions <= 0) emptyList() else questions.flatMap { question -> List(repetitions) { question } }

fun decodeDictionaryAsset(bytes: ByteArray): String = when {
    bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() ->
        String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
    bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() ->
        String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
    bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte() ->
        String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
    else -> String(bytes, Charsets.UTF_8)
}

fun parseAssetQuestions(assetPath: String, content: String): List<Phrase> {
    val firstDataLine = content.removePrefix("\uFEFF")
        .lineSequence()
        .firstOrNull(String::isNotBlank)
        ?.trim()
        ?.removePrefix("\"")
        ?.removeSuffix("\"")
        ?.split(if ('\t' in content) '\t' else '|')
        ?.map(String::trim)
        .orEmpty()
    val hasCefrColumn = firstDataLine.size >= 3 &&
        firstDataLine.last().uppercase(Locale.US) in CefrEstimator.levels
    val hasLargeWordFrequency = firstDataLine.size >= 3 &&
        (firstDataLine.firstOrNull()?.toLongOrNull() ?: 0L) > Int.MAX_VALUE

    return if (hasCefrColumn || hasLargeWordFrequency) {
        WordParser.parse(content)
    } else {
        PhraseParser.parse(content)
    }
}

class FirstTryRating private constructor(
    val attemptedPhraseIndexes: Set<Int>,
    val correctFirstTryPhraseIndexes: Set<Int>,
) {
    constructor() : this(emptySet(), emptySet())

    val phraseCount: Int
        get() = attemptedPhraseIndexes.size

    val correctPhraseCount: Int
        get() = correctFirstTryPhraseIndexes.size

    val percentage: Int
        get() = if (phraseCount == 0) 0 else (correctPhraseCount * 100f / phraseCount).roundToInt()

    fun recordAnswer(phraseIndex: Int, isCorrect: Boolean): FirstTryRating {
        if (phraseIndex in attemptedPhraseIndexes) return this
        return FirstTryRating(
            attemptedPhraseIndexes = attemptedPhraseIndexes + phraseIndex,
            correctFirstTryPhraseIndexes = if (isCorrect) {
                correctFirstTryPhraseIndexes + phraseIndex
            } else {
                correctFirstTryPhraseIndexes
            },
        )
    }

}

object PhraseParser {
    fun parse(content: String): List<Phrase> {
        val lines = content.removePrefix("\uFEFF").lines()
        return lines.mapIndexedNotNull { index, line ->
            val delimiter = when {
                '\t' in line -> '\t'
                '|' in line -> '|'
                else -> null
            }
            if (delimiter == null) {
                if (line.isBlank()) null
                else throw IllegalArgumentException("Line ${index + 1} is missing a | or tab separator")
            } else {
                val rawFields = line.split(delimiter).map(String::trim)
                val hasFrequency = rawFields.size >= 3 && rawFields.first().toIntOrNull() != null
                val frequency = if (hasFrequency) rawFields.first().toInt() else 0
                require(frequency >= 0) { "Frequency on line ${index + 1} cannot be negative" }
                val fields = if (hasFrequency) rawFields.drop(1) else rawFields
                if (fields.size < 2 || fields.any(String::isEmpty)) {
                    throw IllegalArgumentException("Check the source phrase and translation on line ${index + 1}")
                }
                Phrase(fields.first(), fields[1], fields.drop(1), frequency = frequency)
            }
        }
    }

    fun format(phrases: List<Phrase>): String = phrases.joinToString("\n") { phrase ->
        (listOf(phrase.frequency.toString(), phrase.prompt) + phrase.acceptedTranslations).joinToString(" | ")
    }
}

object WordParser {
    fun parse(content: String): List<Phrase> =
        content.removePrefix("\uFEFF").lines().mapIndexedNotNull { index, line ->
            if (line.isBlank()) return@mapIndexedNotNull null
            val delimiter = if ('\t' in line) '\t' else '|'
            val normalizedLine = line.trim()
                .removePrefix("\"")
                .removeSuffix("\"")
                .trim()
            val rawFields = normalizedLine.split(delimiter).map(String::trim)
            val largeFrequencyFields = rawFields.first().toLongOrNull() != null &&
                rawFields.size != 4
            val hasFrequency = rawFields.size == 4 && rawFields.first().toIntOrNull() != null
            val frequency = if (largeFrequencyFields) {
                (rawFields.first().toLong().coerceAtLeast(0L) / 1000L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            } else if (hasFrequency) rawFields.first().toInt() else 0
            require(frequency >= 0) { "Frequency on line ${index + 1} cannot be negative" }
            val fields = if (largeFrequencyFields || hasFrequency) rawFields.drop(1) else rawFields
            if (largeFrequencyFields) {
                val meaningfulFields = fields.filter(String::isNotEmpty)
                if (meaningfulFields.size < 2) {
                    throw IllegalArgumentException("Line ${index + 1} must contain a Russian word and translation")
                }
                return@mapIndexedNotNull Phrase(
                    prompt = meaningfulFields[0],
                    translation = meaningfulFields[1],
                    cefr = CefrEstimator.estimate(fields[1]),
                    isWord = true,
                    frequency = frequency,
                )
            }
            if (fields.size != 3 || fields.any(String::isEmpty)) {
                throw IllegalArgumentException("Line ${index + 1} must contain a Russian word, translation, and CEFR level")
            }
            val cefr = fields[2].uppercase(Locale.US)
            if (cefr !in CefrEstimator.levels) {
                throw IllegalArgumentException("Line ${index + 1} has an invalid CEFR level")
            }
            Phrase(
                prompt = fields[0],
                translation = fields[1],
                cefr = cefr,
                isWord = true,
                frequency = frequency,
            )
        }

    fun format(words: List<Phrase>): String = words.joinToString("\n") { word ->
        "${word.frequency} | ${word.prompt} | ${word.translation} | ${word.cefr}"
    }
}

object CefrEstimator {
    val levels = listOf("A1", "A2", "B1", "B2", "C1", "C2")
    private val irregularParticiples =
        "built|made|sent|written|given|known|seen|done|taken|told|found|bought|brought|caught|held|left|lost|paid|sold|thought|won|put|read|cut"
    private val passivePattern =
        Regex("\\b(?:am|is|are|was|were|be|been|being)\\s+(?:\\w+(?:ed|en)|$irregularParticiples)\\b")
    private val perfectPattern =
        Regex("\\b(?:have|has|had)\\s+(?:been\\s+\\w+ing|\\w+(?:ed|en)|$irregularParticiples)\\b")
    private val modalPerfectPattern =
        Regex("\\b(?:could|would|should|might|must|can't|cannot)\\s+have\\s+\\w+")

    fun estimate(translation: String): String {
        val text = translation.lowercase(Locale.US)
        val words = normalizeSpeech(text).split(" ").filter(String::isNotEmpty)
        val baseLevel = when {
            words.size <= 5 -> 0
            words.size <= 9 -> 1
            words.size <= 15 -> 2
            words.size <= 22 -> 3
            else -> 4
        }
        var level = baseLevel
        if (perfectPattern.containsMatchIn(text) ||
            Regex("\\b(?:because|although|while|before|after|unless|since|whereas|when)\\b").containsMatchIn(text) ||
            Regex("\\b(?:who|which|that)\\b").containsMatchIn(text) ||
            passivePattern.containsMatchIn(text)
        ) {
            level = maxOf(level, 2)
        }
        if (modalPerfectPattern.containsMatchIn(text) ||
            Regex("\\bif\\b.*\\b(?:would|could|might)\\b").containsMatchIn(text) ||
            Regex("\\b(?:looking forward to|used to|in order to)\\b").containsMatchIn(text)
        ) {
            level = maxOf(level, 3)
        }
        if (Regex("\\b(?:wish|if)\\b.*\\b(?:had|were)\\b.*\\b(?:would|could|might|wish)\\b").containsMatchIn(text) ||
            Regex("\\b(?:would|could|should|might) have been \\w+ing\\b").containsMatchIn(text)
        ) {
            level = maxOf(level, 4)
        }
        val longWordRatio = words.count { it.length >= 10 }.toFloat() / words.size.coerceAtLeast(1)
        if (words.size >= 30 && longWordRatio >= 0.2f &&
            (passivePattern.containsMatchIn(text) || perfectPattern.containsMatchIn(text))
        ) {
            level = 5
        }
        return levels[level]
    }
}

fun normalizeSpeech(value: String): String =
    value.lowercase(Locale.US)
        .replace(Regex("[’‘]"), "'")
        .replace(Regex("[^\\p{L}\\p{N}']+"), " ")
        .trim()
        .replace(Regex("\\s+"), " ")

fun normalizeAnswer(value: String): String =
    normalizeSpeech(formatRecognizedAnswer(value))
        .split(" ")
        .filterNot { it == "o'clock" }
        .joinToString(" ")

fun formatRecognizedAnswer(value: String): String =
    value.replace(Regex("\\b(\\d{1,2})\\s*:\\s*00\\b"), "$1")

data class VoiceCommandDescription(
    val id: String,
    val englishName: String,
    val synonymsByLanguage: Map<String, List<String>>,
)

val voiceCommandDescriptions = listOf(
    VoiceCommandDescription(
        "start_phrases",
        "Start Phrases",
        mapOf("EN" to listOf("Start Phrases"), "DE" to listOf("Phrasen starten", "Sätze starten")),
    ),
    VoiceCommandDescription(
        "start_words",
        "Start Words",
        mapOf("EN" to listOf("Start Words"), "DE" to listOf("Wörter starten", "Worte starten")),
    ),
    VoiceCommandDescription(
        "repeat",
        "Repeat the current question",
        mapOf("EN" to listOf("Repeat"), "DE" to listOf("Frage wiederholen", "Wiederholen")),
    ),
    VoiceCommandDescription(
        "skip",
        "Skip the current question",
        mapOf("EN" to listOf("Skip"), "DE" to listOf("Frage überspringen", "Überspringen")),
    ),
    VoiceCommandDescription(
        "previous",
        "Go back one question",
        mapOf("EN" to listOf("Previous questions", "Go back one"), "DE" to listOf("Vorherige Fragen", "Eine zurück")),
    ),
    VoiceCommandDescription(
        "first",
        "Return to the first question",
        mapOf("EN" to listOf("First", "Start from the beginning"), "DE" to listOf("Von Anfang an")),
    ),
    VoiceCommandDescription(
        "rating",
        "Hear your first-try rating",
        mapOf("EN" to listOf("Rating"), "DE" to listOf("Bewertung", "Meine Bewertung")),
    ),
    VoiceCommandDescription(
        "clear_rating",
        "Clear your first-try rating",
        mapOf("EN" to listOf("Clear rating"), "DE" to listOf("Bewertung löschen")),
    ),
    VoiceCommandDescription(
        "restart",
        "Restart practice with the current filter",
        mapOf("EN" to listOf("Restart"), "DE" to listOf("Neu starten")),
    ),
    VoiceCommandDescription(
        "errors",
        "Hear the current question's error count",
        mapOf("EN" to listOf("Errors"), "DE" to listOf("Fehler")),
    ),
)

private fun commandBody(value: String): String? {
    val normalized = normalizeSpeech(value)
    val body = when {
        normalized.startsWith("questions ") -> normalized.removePrefix("questions ")
        normalized.startsWith("question ") -> normalized.removePrefix("question ")
        else -> return null
    }
    return body.takeIf(String::isNotBlank)
}

private fun commandSynonyms(commandId: String, languageCode: String): Set<String> =
    voiceCommandDescriptions.first { it.id == commandId }
        .synonymsByLanguage[languageCode.uppercase(Locale.US)]
        .orEmpty()
        .map(::normalizeSpeech)
        .toSet()

private fun matchesCommand(value: String, commandId: String, languageCode: String): Boolean =
    commandBody(value)?.let { it in commandSynonyms(commandId, languageCode) } == true

fun isRepeatCommand(value: String, languageCode: String = "EN"): Boolean =
    commandBody(value)?.let { body ->
        body in (commandSynonyms("repeat", languageCode) + if (languageCode == "EN") setOf(
            "повтори вопрос",
            "повтори",
            "повторить вопрос",
            "повторить",
        ) else emptySet())
    } == true

fun isStartPhrasesCommand(value: String, languageCode: String = "EN"): Boolean =
    matchesCommand(value, "start_phrases", languageCode)

fun isStartWordsCommand(value: String, languageCode: String = "EN"): Boolean =
    matchesCommand(value, "start_words", languageCode)

fun isSkipCommand(value: String, languageCode: String = "EN"): Boolean =
    matchesCommand(value, "skip", languageCode)

fun isRestartQuestionsCommand(value: String, languageCode: String = "EN"): Boolean =
    matchesCommand(value, "restart", languageCode)

fun isQuestionsErrorsCommand(value: String, languageCode: String = "EN"): Boolean =
    matchesCommand(value, "errors", languageCode)

private val ratingCommandWords = setOf("rating", "my", "the", "what", "what's", "is", "show", "me", "tell", "please")

fun isRatingCommand(value: String, languageCode: String = "EN"): Boolean {
    val body = commandBody(value) ?: return false
    if (body in commandSynonyms("rating", languageCode)) return true
    if (languageCode == "DE") return body in setOf("zeige bewertung", "zeig mir meine bewertung")
    return body.split(" ").let { words ->
        "rating" in words &&
            words.size <= 5 &&
            words.all { it in ratingCommandWords }
    }
}

fun isClearRatingCommand(value: String, languageCode: String = "EN"): Boolean =
    matchesCommand(value, "clear_rating", languageCode)

fun isOnDeviceLanguageAvailable(language: String, installedLanguages: Set<String>): Boolean {
    val selectedLocale = Locale.forLanguageTag(language)
    val selectedLanguage = selectedLocale.toLanguageTag()
    return installedLanguages.any { installed ->
        val installedLocale = Locale.forLanguageTag(installed)
        installedLocale.toLanguageTag().equals(selectedLanguage, ignoreCase = true) ||
            installedLocale.language.equals(selectedLocale.language, ignoreCase = true) &&
            (installedLocale.country.isEmpty() || selectedLocale.country.isEmpty()) &&
            (installedLocale.script.isEmpty() || selectedLocale.script.isEmpty() ||
                installedLocale.script.equals(selectedLocale.script, ignoreCase = true))
    }
}

sealed interface PhraseNavigationCommand {
    data object FirstPhrase : PhraseNavigationCommand
    data class PreviousPhrases(val count: Int) : PhraseNavigationCommand
    data class NextPhrases(val count: Int) : PhraseNavigationCommand
}

private val spokenPhraseCounts = mapOf(
    "one" to 1,
    "two" to 2,
    "three" to 3,
    "four" to 4,
    "five" to 5,
    "six" to 6,
    "seven" to 7,
    "eight" to 8,
    "nine" to 9,
    "ten" to 10,
)

private val englishPreviousPhrasesPattern =
    Regex("^(?:(?:go )?skip|go back|back|previous|go to previous|return to previous) (.+?)(?: questions)?$")

fun parsePhraseNavigationCommand(value: String, languageCode: String = "EN"): PhraseNavigationCommand? {
    val normalized = commandBody(value) ?: return null
    if (languageCode == "DE") {
        if (normalized in commandSynonyms("first", languageCode) + setOf("zur ersten frage", "zum anfang")) {
            return PhraseNavigationCommand.FirstPhrase
        }
        if (normalized in commandSynonyms("previous", languageCode) + setOf("zurück", "eine zurück")) {
            return PhraseNavigationCommand.PreviousPhrases(1)
        }
        if (normalized in setOf("nächste fragen", "weiter")) {
            return PhraseNavigationCommand.NextPhrases(1)
        }
        val germanCountWords = mapOf(
            "eins" to 1, "ein" to 1, "eine" to 1, "zwei" to 2, "drei" to 3, "vier" to 4,
            "fünf" to 5, "sechs" to 6, "sieben" to 7, "acht" to 8, "neun" to 9, "zehn" to 10,
        )
        val match = Regex("^(?:gehe|geh|springe|überspringe) (?:zurück |vor )?(.+) fragen$")
            .matchEntire(normalized) ?: return null
        val countText = match.groupValues[1]
        val count = countText.toIntOrNull() ?: germanCountWords[countText] ?: return null
        if (count <= 0) return null
        return if ("zurück" in normalized) {
            PhraseNavigationCommand.PreviousPhrases(count)
        } else {
            PhraseNavigationCommand.NextPhrases(count)
        }
    }
    if (normalized in setOf("first", "start from the beginning")
    ) {
        return PhraseNavigationCommand.FirstPhrase
    }

    if (normalized in setOf(
            "previous",
            "previous questions",
            "go back",
            "back",
            "back one",
        )
    ) {
        return PhraseNavigationCommand.PreviousPhrases(1)
    }

    val countText = englishPreviousPhrasesPattern.matchEntire(normalized)?.groupValues?.get(1)
        ?: return null
    val count = countText.toIntOrNull() ?: spokenPhraseCounts[countText] ?: return null
    if (count <= 0) return null
    return if (normalized.startsWith("skip ")) {
        PhraseNavigationCommand.NextPhrases(count)
    } else {
        PhraseNavigationCommand.PreviousPhrases(count)
    }
}
