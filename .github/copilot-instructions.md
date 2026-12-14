# Voice_EXApp project instructions

## Project

- This is a single-module Android app (`:app`) written in Kotlin with Jetpack Compose.
- Core technologies are SQLite, Android `SpeechRecognizer`/TTS, and `VoicePracticeService`.
- The project uses JDK 21, Android SDK Platform 35, and Kotlin/Java bytecode target 17.
- The Gradle wrapper in this checkout is not executable; run Bash commands such as `bash gradlew <task>`.

## Build and test commands

- Debug build: `bash gradlew :app:assembleDebug`
- All JVM unit tests: `bash gradlew :app:testDebugUnitTest`
- Android lint: `bash gradlew :app:lintDebug`
- Focused test class: `bash gradlew :app:testDebugUnitTest --tests 'com.voiceex.app.PhraseTest'`
- Focused test method: `bash gradlew :app:testDebugUnitTest --tests 'com.voiceex.app.PhraseTest.parsesMultipleAcceptedTranslations'`
- Prefer the smallest relevant JVM test. Use lint or `assembleDebug` for Android resources, Compose, or packaging.

## Code ownership

- `MainActivity.kt` owns Compose UI, practice coordination, settings, service lifecycle, and Android speech-recognition/TTS callbacks. Preserve its callback, activity-state, and stale-attempt guards.
- `PracticeDatabase.kt` owns SQLite schema, hierarchy, questions, sessions, history, filters, imports, and migrations. Update `docs/database-schema.sql` and `docs/database-schema-ER.png` when the documented schema changes.
- `Phrase.kt` owns platform-independent parsing, formatting, answer matching, normalization, CEFR helpers, question selection, command parsing, and work-on-mistakes decisions.
- `VoicePracticeService.kt` owns the microphone foreground-service notification and lifetime. Coordinate start/stop behavior with the activity and recognition/recording lifecycle.
- JVM tests belong in `app/src/test/java/com/voiceex/app`. There is no instrumentation-test source set. Keep pure parsing, matching, and practice-rule tests free of Android dependencies.

## Dictionary and parsing rules

- Detect dictionary format from content, never from the asset filename.
- Phrase rows use `prompt | accepted answer...` or tab separators. An optional leading integer is frequency. Word rows use `Russian word | translation | CEFR`, with optional leading frequency.
- Supported CEFR values are `A1`, `A2`, `B1`, `B2`, `C1`, and `C2`.
- Preserve BOM and UTF-16 decoding, quoted 50K data, large-frequency conversion, and tab/pipe parsing behavior.
- Phrase rows may have multiple accepted translations. Update parsing and formatting together and test every accepted translation.
- Dictionary hierarchy and practice selection are separate: unchecking a file removes it from practice selection but does not delete imported questions. One study-language folder may be selected at a time. Never equate `ACTIVE`, asset selection, and row existence.

## SQLite and practice behavior

- Preserve legacy names and persisted spellings such as `HIERARHY`, `TIPS_CONT`, `WORD`, and misspelled legacy compatibility columns unless a migration intentionally converts them.
- Update `DATABASE_VERSION` and `onUpgrade` together. Review existing migration code before adding another schema or data migration.
- `UNANSWERED_ERROR_COUNT` is `999_999_999`; never silently convert it to zero or omit it from ordering/report logic.
- `TIPS_COUNT = 0` defines a first-try session result. Use session-specific mistake thresholds and distinct-question counts.
- Record at most one incorrect-attempt counter increment per question in a session. Update the active or passive `ERROR_COUNT` according to the current direction and multiplier.
- Keep work-on-mistakes ordering and counter rules consistent between pure helpers in `Phrase.kt` and persistence in `PracticeDatabase.kt`. Add focused JUnit coverage for ordering or counter changes.

## Recognition and asynchronous work

- Keep prompt language, answer language, recognition locale, TTS voice, answer direction, and accepted translations synchronized.
- Keep offline and online Android recognition behavior explicit; do not silently switch recognition modes.
- Recognition callbacks and executor work are asynchronous. Preserve attempt IDs and active/practice-state checks; never process stale `SpeechRecognizer` results.
- Stop and cancel recognizers when the practice or activity lifecycle requires it. Keep microphone service lifetime coordinated with recognition.
- Do not commit generated build or cache directories.

## Change discipline

- Make surgical changes and reuse existing helpers/package names/Kotlin style.
- Read the direct owner file and its focused tests before editing.
- Add or update JUnit tests for behavior changes; do not add instrumented tests unless the project gains a test source set.
- For Android lifecycle or microphone changes, validate with the smallest relevant lint/build command and state if an emulator or hardware-only microphone check was not available.
