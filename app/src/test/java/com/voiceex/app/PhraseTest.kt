package com.voiceex.app

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhraseTest {
    @Test
    fun parsesPipeAndTabSeparatedPhrasesAndBom() {
        assertEquals(
            listOf(
                Phrase("Доброе утро.", "Good morning."),
                Phrase("Как дела?", "How are you?"),
            ),
            PhraseParser.parse("\uFEFFДоброе утро. | Good morning.\nКак дела?\tHow are you?\n"),
        )
    }

    @Test
    fun parsesMultipleAcceptedTranslations() {
        val phrase = PhraseParser.parse("Source phrase | First answer | Second answer").single()

        assertEquals("First answer", phrase.translation)
        assertEquals(listOf("First answer", "Second answer"), phrase.acceptedTranslations)
        assertTrue(phrase.acceptsTranslation("First answer."))
        assertTrue(phrase.acceptsTranslation("Second answer"))
        assertFalse(phrase.acceptsTranslation("Unlisted answer"))
    }

    @Test
    fun parsesTabSeparatedAcceptedTranslations() {
        val phrase = PhraseParser.parse("Source phrase\tFirst answer\tSecond answer").single()

        assertEquals(listOf("First answer", "Second answer"), phrase.acceptedTranslations)
        assertTrue(phrase.acceptsTranslation("Second answer"))
    }

    @Test
    fun parsesWordDictionaryWithCefrLevels() {
        val words = WordParser.parse(
            "дом | house | A1\n" +
                "окружающая среда | environment | B1\n" +
                "слово\tword\tA1",
        )

        assertEquals(3, words.size)
        assertEquals("house", words[0].translation)
        assertEquals("A1", words[0].cefr)
        assertTrue(words.all { it.isWord })
        assertEquals(
            "0 | дом | house | A1\n0 | окружающая среда | environment | B1\n0 | слово | word | A1",
            WordParser.format(words),
        )
        assertFalse(PhraseParser.parse("Доброе утро | Good morning").single().isWord)
    }

    @Test
    fun parsesFrequencyAsLeadingColumnAndDefaultsItToZeroWhenMissing() {
        val phraseWithFrequency = PhraseParser.parse("12 | Guten Morgen | Доброе утро | Доброе утро!").single()
        val phraseWithoutFrequency = PhraseParser.parse("Guten Morgen | Доброе утро").single()
        val wordWithFrequency = WordParser.parse("7 | Haus | дом | A1").single()
        val wordWithoutFrequency = WordParser.parse("Haus | дом | A1").single()

        assertEquals(12, phraseWithFrequency.frequency)
        assertEquals(listOf("Доброе утро", "Доброе утро!"), phraseWithFrequency.acceptedTranslations)
        assertEquals(0, phraseWithoutFrequency.frequency)
        assertEquals(7, wordWithFrequency.frequency)
        assertEquals(0, wordWithoutFrequency.frequency)
    }

    @Test
    fun reversesQuestionAndAnswerByStudyLanguageDirection() {
        val germanQuestion = Phrase(prompt = "дом", translation = "Haus")
            .withDirectionReversed(reversed = true, studyLanguageCode = "DE")
        val englishQuestion = Phrase(prompt = "дом", translation = "house")
            .withDirectionReversed(reversed = false, studyLanguageCode = "EN")

        assertEquals("Haus", germanQuestion.prompt)
        assertEquals("дом", germanQuestion.translation)
        assertEquals(listOf("дом"), germanQuestion.acceptedTranslations)
        assertEquals("DE", germanQuestion.promptLanguageCode)
        assertEquals("RU", germanQuestion.answerLanguageCode)
        assertEquals("дом", englishQuestion.prompt)
        assertEquals("EN", englishQuestion.answerLanguageCode)
    }

    @Test
    fun detectsAssetTypeFromContentRatherThanFilename() {
        assertEquals(
            listOf(Phrase("дом", "house", cefr = "A1", isWord = true)),
            parseAssetQuestions("renamed.txt", "дом | house | A1"),
        )
        assertEquals(
            listOf(Phrase("слово", "word", cefr = "A1", isWord = true)),
            parseAssetQuestions("dictionary/EN/renamed.txt", "слово | word | A1"),
        )
        assertEquals(
            listOf(Phrase("A", "B")),
            parseAssetQuestions("dictionary/EN/renamed_B1_B2.txt", "A | B"),
        )
        assertEquals(
            listOf(Phrase("C", "D")),
            parseAssetQuestions("dictionary/EN/renamed.txt", "C | D"),
        )
        assertEquals(
            listOf(Phrase("дом", "Haus", cefr = "A1", isWord = true)),
            parseAssetQuestions("dictionary/DE/renamed.txt", "дом | Haus | A1"),
        )
        assertEquals(
            listOf(
                Phrase(
                    "Когда мы, люди, хотим что-либо узнать или сообщить другим, то обычно говорим.",
                    "Wo wir Menschen gern etwas wissen oder andern bekannt machen wollen: so sprechen wir gewöhnlich.",
                ),
            ),
            parseAssetQuestions(
                "dictionary/DE/renamed.txt",
                "Когда мы, люди, хотим что-либо узнать или сообщить другим, то обычно говорим. | " +
                    "Wo wir Menschen gern etwas wissen oder andern bekannt machen wollen: so sprechen wir gewöhnlich.",
            ),
        )
    }

    @Test
    fun recognizesQuoted50KWordDictionaryRow() {
        val words = parseAssetQuestions(
            "dictionary/EN/words_50K.txt",
            "\"3224347610 | toddler | ребенок, начинающий ходить |  | \"",
        )

        assertEquals("toddler", words.single().prompt)
        assertEquals("ребенок, начинающий ходить", words.single().translation)
        assertEquals(3224347, words.single().frequency)
        assertTrue(words.single().isWord)
    }

    @Test
    fun recognizes50KWordFormatWithoutFilenameHeuristic() {
        val assetPath = "dictionary/EN/words_50K.txt"

        val words = parseAssetQuestions(assetPath, "98721579830 | с | with")
        assertTrue(words.single().isWord)
        assertEquals("с", words.single().prompt)
        assertEquals("with", words.single().translation)
        assertEquals(98721579, words.single().frequency)
    }

    @Test
    fun parsesGermanDictionaryAssets() {
        val phrasePath = "dictionary/DE/DE_phrases.txt"
        val wordPath = "dictionary/DE/DE_words.txt"
        val phrases = parseAssetQuestions(
            phrasePath,
            File("src/main/assets/$phrasePath").readText(),
        )
        val words = parseAssetQuestions(
            wordPath,
            File("src/main/assets/$wordPath").readText(),
        )

        assertEquals(5, phrases.size)
        assertEquals(14, words.size)
        assertTrue(words.all { it.isWord })
    }

    @Test
    fun loadsUtf16GermanWordhoardAsset() {
        val assetPath = "dictionary/DE/DE_wordhoard_70K.txt"
        val content = decodeDictionaryAsset(File("src/main/assets/$assetPath").readBytes())
        val words = parseAssetQuestions(assetPath, content)

        assertEquals(69_877, words.size)
        assertTrue(words.all { it.isWord })
        assertEquals("ich", words.first().translation)
    }

    @Test
    fun includesOnlyQuestionsFromSelectedAssetFiles() {
        val basicPhrases = listOf(Phrase("basic phrase", "translation"))
        val advancedPhrases = listOf(Phrase("advanced phrase", "translation"))
        val words = listOf(Phrase("word", "translation", isWord = true))
        val assetQuestions = mapOf(
            "dictionary/EN/phrases.txt" to basicPhrases,
            "dictionary/EN/phrases_B1_B2.txt" to advancedPhrases,
            "Words.txt" to words,
            "dictionary/EN/words.txt" to emptyList(),
        )

        assertEquals(
            listOf(advancedPhrases.single()),
            questionsFromSelectedAssets(assetQuestions, setOf("dictionary/EN/phrases_B1_B2.txt")),
        )
        assertEquals(
            listOf(basicPhrases.single(), words.single()),
            questionsFromSelectedAssets(assetQuestions, setOf("Words.txt", "dictionary/EN/phrases.txt")),
        )
        assertTrue(questionsFromSelectedAssets(assetQuestions, emptySet()).isEmpty())
    }

    @Test
    fun workOnMistakesStartsAtUniqueQuestionThresholdButNotDuringItsRounds() {
        assertFalse(shouldStartWorkOnMistakes(false, 100, 0))
        assertFalse(shouldStartWorkOnMistakes(false, 0, 1))
        assertTrue(shouldStartWorkOnMistakes(false, 1, 1))
        assertFalse(shouldStartWorkOnMistakes(false, 1, 2))
        assertTrue(shouldStartWorkOnMistakes(false, 2, 2))
        assertFalse(shouldStartWorkOnMistakes(true, 100, 1))
        assertFalse(shouldStartWorkOnMistakes(false, 100, 1, repetitions = 0))
    }

    @Test
    fun repeatsEachUniqueMistakeOnlyConfiguredNumberOfTimes() {
        val questions = listOf(Phrase("A", "a"), Phrase("B", "b"))

        assertEquals(6, repeatQuestionsForWorkOnMistakes(questions, 3).size)
        assertEquals(listOf("A", "A", "A", "B", "B", "B"),
            repeatQuestionsForWorkOnMistakes(questions, 3).map { it.prompt })
        assertTrue(repeatQuestionsForWorkOnMistakes(questions, 0).isEmpty())
    }

    @Test
    fun firstWrongAttemptIncrementsErrorCountByMistakeMultiplierOnlyOnce() {
        assertEquals(3, errorCountIncrementForMistake(multiplier = 3, firstWrongAttempt = true))
        assertEquals(0, errorCountIncrementForMistake(multiplier = 3, firstWrongAttempt = false))
        assertEquals(0, errorCountIncrementForMistake(multiplier = 0, firstWrongAttempt = true))
    }

    @Test
    fun firstTryCorrectAnswerDecrementsErrorsOnlyInMainSession() {
        assertEquals(-1, errorCountAdjustmentForCorrectAnswer(firstTry = true, isWorkingOnMistakes = false))
        assertEquals(0, errorCountAdjustmentForCorrectAnswer(firstTry = false, isWorkingOnMistakes = false))
        assertEquals(0, errorCountAdjustmentForCorrectAnswer(firstTry = true, isWorkingOnMistakes = true))
    }

    @Test
    fun dictionaryFilesAreUncheckedByDefault() {
        assertTrue(defaultAssetSelection().isEmpty())
    }

    @Test
    fun assetCheckboxUpdatesSubtreeAndParentIndeterminateState() {
        val tree = listOf(
            HierarchyNode(
                name = "phrases",
                assetPath = "phrases",
                children = listOf(
                    HierarchyNode(name = "one.txt", assetPath = "phrases/one.txt", isFile = true, selected = true),
                    HierarchyNode(name = "two.txt", assetPath = "phrases/two.txt", isFile = true, selected = true),
                ),
                selected = true,
            ),
        )

        val oneUnchecked = setAssetNodeChecked(tree, "phrases/one.txt", checked = false)
        assertTrue(oneUnchecked.single().indeterminate)
        assertEquals(setOf("phrases/two.txt"), selectedAssetPaths(oneUnchecked))

        val allChecked = setAssetNodeChecked(oneUnchecked, "phrases", checked = true)
        assertTrue(allChecked.single().selected)
        assertEquals(setOf("phrases/one.txt", "phrases/two.txt"), selectedAssetPaths(allChecked))

        val allUnchecked = setAssetNodeChecked(allChecked, "phrases", checked = false)
        assertFalse(allUnchecked.single().selected)
        assertFalse(allUnchecked.single().indeterminate)
        assertTrue(selectedAssetPaths(allUnchecked).isEmpty())
    }

    @Test
    fun dictionaryFileSelectionStaysWithinOneLanguageFolder() {
        val tree = listOf(
            HierarchyNode(
                name = "dictionary",
                assetPath = "dictionary",
                children = listOf(
                    HierarchyNode(
                        name = "EN",
                        assetPath = "dictionary/EN",
                        children = listOf(
                            HierarchyNode(
                                name = "phrases.txt",
                                assetPath = "dictionary/EN/phrases.txt",
                                isFile = true,
                                selected = true,
                            ),
                        ),
                        selected = true,
                    ),
                    HierarchyNode(
                        name = "DE",
                        assetPath = "dictionary/DE",
                        children = listOf(
                            HierarchyNode(name = "phrases.txt", assetPath = "dictionary/DE/phrases.txt", isFile = true),
                            HierarchyNode(name = "words.txt", assetPath = "dictionary/DE/words.txt", isFile = true),
                        ),
                    ),
                ),
                indeterminate = true,
            ),
        )

        val germanPhraseSelected = setAssetNodeChecked(
            tree,
            "dictionary/DE/phrases.txt",
            checked = true,
        )
        assertEquals(setOf("dictionary/DE/phrases.txt"), selectedAssetPaths(germanPhraseSelected))

        val germanFilesSelected = setAssetNodeChecked(
            germanPhraseSelected,
            "dictionary/DE/words.txt",
            checked = true,
        )
        assertEquals(
            setOf("dictionary/DE/phrases.txt", "dictionary/DE/words.txt"),
            selectedAssetPaths(germanFilesSelected),
        )
    }

    @Test
    fun rejectsInvalidWordDictionaryRows() {
        assertTrue(runCatching { WordParser.parse("дом | house") }.isFailure)
        assertTrue(runCatching { WordParser.parse("дом | house | C7") }.isFailure)
    }

    @Test
    fun reportsInvalidLinesAndMissingSides() {
        val missingSeparator = runCatching { PhraseParser.parse("Привет") }.exceptionOrNull()
        val missingTranslation = runCatching { PhraseParser.parse("Привет | ") }.exceptionOrNull()

        assertEquals("Line 1 is missing a | or tab separator", missingSeparator?.message)
        assertEquals("Check the source phrase and translation on line 1", missingTranslation?.message)
    }

    @Test
    fun normalizesRecognizedSpeechAndDetectsRepeatCommands() {
        assertEquals("i'd like coffee", normalizeSpeech("I’d like, coffee!"))
        assertTrue(isRepeatCommand("Questions repeat."))
        assertTrue(isRepeatCommand("Questions повтори вопрос"))
        assertFalse(isRepeatCommand("Repeat"))
        assertFalse(isRepeatCommand("Questions repeat this question"))
    }

    @Test
    fun detectsPracticeModeCommands() {
        assertTrue(isStartPhrasesCommand("Questions Start Phrases"))
        assertTrue(isStartPhrasesCommand("Questions start phrases."))
        assertFalse(isStartPhrasesCommand("Start Phrases"))
        assertFalse(isStartPhrasesCommand("Questions Start Words"))
        assertTrue(isStartWordsCommand("Questions Start Words"))
        assertTrue(isStartWordsCommand("Questions start words."))
        assertFalse(isStartWordsCommand("Start Words"))
        assertFalse(isStartWordsCommand("Questions Start Phrases"))
    }

    @Test
    fun answerComparisonIgnoresOptionalOClock() {
        assertEquals(
            "Don't call me at 9, I'll be watching the match.",
            formatRecognizedAnswer("Don't call me at 9:00, I'll be watching the match."),
        )
        assertEquals("The meeting is at 9:30.", formatRecognizedAnswer("The meeting is at 9:30."))
        assertEquals(
            normalizeAnswer("Don't call me at nine"),
            normalizeAnswer("Don't call me at nine o'clock"),
        )
        assertEquals(
            normalizeAnswer("Don't call me at 9, I'll be watching the match."),
            normalizeAnswer("Don't call me at 9:00, I'll be watching the match."),
        )
        assertEquals("don't call me at nine o'clock", normalizeSpeech("Don't call me at nine o'clock"))
    }

    @Test
    fun detectsRatingCommand() {
        assertTrue(isRatingCommand("Questions Rating"))
        assertTrue(isRatingCommand("Questions Rating."))
        assertTrue(isRatingCommand("Questions What is my rating?"))
        assertTrue(isRatingCommand("Questions Show me my rating"))
        assertTrue(isRatingCommand("Questions What's my rating"))
        assertFalse(isRatingCommand("Rating"))
        assertFalse(isRatingCommand("Raiting"))
        assertFalse(isRatingCommand("Questions The rating is excellent"))
    }

    @Test
    fun detectsClearRatingCommand() {
        assertTrue(isClearRatingCommand("Questions Clear rating"))
        assertTrue(isClearRatingCommand("Questions Clear rating."))
        assertFalse(isClearRatingCommand("Clear rating"))
        assertFalse(isClearRatingCommand("Questions Clear raiting"))
        assertFalse(isClearRatingCommand("Questions Clear this rating"))
    }

    @Test
    fun detectsRestartAndErrorCountCommandsWithQuestionPrefix() {
        assertTrue(isRestartQuestionsCommand("Questions Restart"))
        assertTrue(isRestartQuestionsCommand("Question Restart"))
        assertTrue(isRestartQuestionsCommand("question restart."))
        assertFalse(isRestartQuestionsCommand("Restart"))
        assertTrue(isQuestionsErrorsCommand("Questions Errors"))
        assertFalse(isQuestionsErrorsCommand("Errors"))
    }

    @Test
    fun ratesUniquePhrasesByFirstAttempt() {
        val rating = FirstTryRating()
            .recordAnswer(0, isCorrect = true)
            .recordAnswer(1, isCorrect = false)
            .recordAnswer(1, isCorrect = true)
            .recordAnswer(2, isCorrect = true)

        assertEquals(3, rating.phraseCount)
        assertEquals(2, rating.correctPhraseCount)
        assertEquals(67, rating.percentage)

        assertEquals(0, FirstTryRating().percentage)
    }

    @Test
    fun recognitionSilenceSliderMapsToRecognizerMilliseconds() {
        assertEquals(0L, recognitionCompleteSilenceMillis(0))
        assertEquals(500L, recognitionCompleteSilenceMillis(1))
        assertEquals(2_500L, recognitionCompleteSilenceMillis(5))
        assertEquals(5_000L, recognitionCompleteSilenceMillis(10))
        assertEquals(10_000L, recognitionCompleteSilenceMillis(20))
        assertEquals(0L, recognitionCompleteSilenceMillis(-1))
        assertEquals(10_000L, recognitionCompleteSilenceMillis(21))
    }

    @Test
    fun russianVoiceDefaultsToRueNetworkWhenAvailable() {
        assertEquals(
            "ru-ru-x-rue-network",
            selectedRussianVoiceName(
                null,
                listOf("ru-ru-x-alt1-network", "ru-ru-x-rue-network"),
            ),
        )
        assertEquals(
            "ru-ru-x-alt1-network",
            selectedRussianVoiceName(null, listOf("ru-ru-x-alt1-network")),
        )
        assertEquals(
            "ru-ru-x-alt1-network",
            selectedRussianVoiceName(
                "ru-ru-x-alt1-network",
                listOf("ru-ru-x-alt1-network", "ru-ru-x-rue-network"),
            ),
        )
        assertEquals(
            "RU-ru-X-RUE-network",
            selectedRussianVoiceName(null, listOf("ru-ru-x-alt1-network", "RU-ru-X-RUE-network")),
        )
    }

    @Test
    fun finalRecognitionCallbackPrefersFinalThenPartialAndFallsBackToSegments() {
        val segments = listOf(arrayListOf("first"), arrayListOf("second"))

        assertEquals(
            listOf(arrayListOf("final answer")),
            recognitionResultsForFinalCallback(
                listOf("partial answer"),
                listOf("final answer"),
                segments,
            ),
        )
        assertEquals(
            listOf(arrayListOf("QUESTIONS ERRORS")),
            recognitionResultsForFinalCallback(
                listOf("QUESTIONS"),
                listOf("QUESTIONS ERRORS"),
                segments,
            ),
        )
        assertEquals(
            listOf(arrayListOf("partial answer")),
            recognitionResultsForFinalCallback(listOf("partial answer"), emptyList(), segments),
        )
        assertEquals(
            segments,
            recognitionResultsForFinalCallback(emptyList(), emptyList(), segments),
        )
        assertTrue(recognitionResultsForFinalCallback(emptyList(), emptyList(), emptyList()).isEmpty())
    }

    @Test
    fun checksExactInstalledOnDeviceLanguage() {
        assertTrue(isOnDeviceLanguageAvailable("en-US", setOf("en-US", "ru-RU")))
        assertFalse(isOnDeviceLanguageAvailable("en-US", setOf("en-GB", "ru-RU")))
        assertTrue(isOnDeviceLanguageAvailable("de-DE", setOf("de")))
        assertFalse(isOnDeviceLanguageAvailable("de-DE", setOf("de-AT")))
        assertFalse(isOnDeviceLanguageAvailable("en-US", emptySet()))
    }

    @Test
    fun estimatesCefrFromPhraseComplexityAndSupportsAllLevels() {
        assertEquals("A1", CefrEstimator.estimate("Open the door."))
        assertEquals("A2", CefrEstimator.estimate("I usually get up at seven in the morning."))
        assertEquals("B1", CefrEstimator.estimate("She has been working here for three years."))
        assertEquals("B1", CefrEstimator.estimate("This house was built in 1961."))
        assertEquals("C1", CefrEstimator.estimate("If I had known about it yesterday, I would have helped you."))
        assertEquals(listOf("A1", "A2", "B1", "B2", "C1", "C2"), CefrEstimator.levels)
    }

    @Test
    fun computesFirstTryPercentageOnlyFromCorrectAnswers() {
        val history = PracticeSessionHistory(
            id = 1,
            startedAt = 0,
            endedAt = 10_000,
            durationSeconds = 10,
            correctCount = 3,
            firstTryCount = 2,
            retryCount = 1,
        )

        assertEquals(67, history.firstTryPercentage)
        assertEquals(0, history.copy(correctCount = 0, firstTryCount = 0).firstTryPercentage)
    }

    @Test
    fun detectsSkipQuestionCommands() {
        assertTrue(isSkipCommand("Questions Skip."))
        assertTrue(isSkipCommand("Questions Skip"))
        assertFalse(isSkipCommand("Пропустить вопрос"))
        assertFalse(isSkipCommand("Пропусти вопрос"))
        assertFalse(isSkipCommand("Skip"))
        assertFalse(isSkipCommand("Questions Skip the question"))
    }

    @Test
    fun detectsNavigationToPreviousQuestions() {
        assertEquals(PhraseNavigationCommand.PreviousPhrases(1), parsePhraseNavigationCommand("Questions Previous questions"))
        assertEquals(PhraseNavigationCommand.PreviousPhrases(3), parsePhraseNavigationCommand("Questions Go back three questions"))
        assertEquals(PhraseNavigationCommand.PreviousPhrases(4), parsePhraseNavigationCommand("Questions Go back 4 questions"))
        assertEquals(PhraseNavigationCommand.PreviousPhrases(2), parsePhraseNavigationCommand("Questions Previous two questions"))
        assertEquals(PhraseNavigationCommand.PreviousPhrases(1), parsePhraseNavigationCommand("Questions Go back one"))
        assertEquals(PhraseNavigationCommand.NextPhrases(3), parsePhraseNavigationCommand("Questions Skip three questions"))
        assertEquals(null, parsePhraseNavigationCommand("Go back three questions"))
        assertEquals(null, parsePhraseNavigationCommand("Questions Go back zero questions"))
        assertEquals(null, parsePhraseNavigationCommand("Questions Previous this question"))
        assertEquals(null, parsePhraseNavigationCommand("Questions Previous three question"))
        assertEquals(null, parsePhraseNavigationCommand("Questions Previous phrase"))
        assertEquals(null, parsePhraseNavigationCommand("Questions Назад на 4 фразы"))
    }

    @Test
    fun detectsNavigationToFirstQuestion() {
        assertEquals(PhraseNavigationCommand.FirstPhrase, parsePhraseNavigationCommand("Questions First"))
        assertEquals(PhraseNavigationCommand.FirstPhrase, parsePhraseNavigationCommand("Questions Start from the beginning"))
        assertEquals(null, parsePhraseNavigationCommand("First"))
        assertEquals(null, parsePhraseNavigationCommand("Questions First question"))
    }

    @Test
    fun detectsGermanCommandsForTheSelectedStudyLanguage() {
        assertTrue(isStartPhrasesCommand("Questions Phrasen starten", "DE"))
        assertTrue(isRepeatCommand("Questions Frage wiederholen", "DE"))
        assertTrue(isSkipCommand("Questions Frage überspringen", "DE"))
        assertTrue(isRestartQuestionsCommand("Questions Neu starten", "DE"))
        assertTrue(isQuestionsErrorsCommand("Questions Fehler", "DE"))
        assertEquals(
            PhraseNavigationCommand.FirstPhrase,
            parsePhraseNavigationCommand("Questions Von Anfang an", "DE"),
        )
        assertEquals(
            PhraseNavigationCommand.PreviousPhrases(3),
            parsePhraseNavigationCommand("Questions Gehe zurück drei Fragen", "DE"),
        )
        assertFalse(isSkipCommand("Frage überspringen", "DE"))
    }
}
