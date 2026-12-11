# Voice_EXApp project instructions

## Project and commands

- This is a single-module Android app (`:app`) using Kotlin, Jetpack Compose, SQLite, Android SpeechRecognizer/TTS, Vosk, and whisper.cpp.
- The environment uses JDK 21, Android SDK Platform 35, NDK `26.1.10909125`, CMake `3.22.1`, and Kotlin/Java bytecode target 17.
- The checked-in Gradle wrapper is not executable in this checkout. Invoke it through Bash:
  - Full debug build: `bash gradlew :app:assembleDebug`
  - JVM unit tests: `bash gradlew :app:testDebugUnitTest`
  - Android lint: `bash gradlew :app:lintDebug`
- Run a focused test class or method with JUnit's `--tests` filter:
  - `bash gradlew :app:testDebugUnitTest --tests 'com.voiceex.app.PhraseTest'`
  - `bash gradlew :app:testDebugUnitTest --tests 'com.voiceex.app.PhraseTest.parsesMultipleAcceptedTranslations'`
- Prefer the smallest test command that covers the change. Use the JVM test task for pure Kotlin changes; use the debug build or lint only when Android/native resources or packaging are affected.
- `assembleDebug` runs `prepareBundledWhisperModel`, downloads the multilingual Whisper Base model, and verifies SHA-1. Native builds fetch whisper.cpp through CMake FetchContent. A build or clean may therefore require network access unless outputs and sources are cached.

## Architecture and ownership

- `app/src/main/java/com/voiceex/app/MainActivity.kt` owns Compose UI, practice coordination, settings, Android speech recognition/TTS callbacks, and the Vosk/Whisper flows. Changes here must preserve the activity callback path and stale-attempt/state guards.
- `app/src/main/java/com/voiceex/app/PracticeDatabase.kt` is the SQLite boundary for hierarchy, questions, sessions, history, and migrations. Keep database schema behavior in this class and update `docs/database-schema.sql` and `docs/database-schema-ER.png` when the documented schema changes.
- `app/src/main/java/com/voiceex/app/Phrase.kt` is the platform-independent home for dictionary parsing/formatting, answer normalization, command parsing, question selection, CEFR helpers, and work-on-mistakes decisions.
- Whisper spans `WhisperAudioRecorder.kt`, `WhisperEngine.kt`, `WhisperModelCatalog.kt`, `app/src/main/cpp/whisper_jni.cpp`, and `CMakeLists.txt`. Vosk spans `VoskEngine.kt`, `VoskModelCatalog.kt`, `VoskModelInstaller.kt`, and bundled assets. Native/model work must remain off the UI thread.
- `VoicePracticeService.kt` manages the microphone foreground service. Keep service start/stop and notification behavior coordinated with the activity's recognizer and recorder lifecycle.
- JVM unit tests are in `app/src/test/java/com/voiceex/app`; there is no instrumentation-test source set. Add focused JUnit tests beside the existing test class for parsing/matching/model helpers and practice rules.

## Repository-specific rules

- Detect dictionary format from content, never from filename. Phrase rows are `prompt | accepted answer...` or tab-separated; an optional leading integer is frequency. Word rows contain Russian word, translation, and CEFR level (`A1`-`C2`), with optional leading frequency.
- Phrase rows may contain multiple accepted translations. Update parsing and formatting together and test all accepted translations.
- Preserve BOM/UTF-16 decoding, quoted 50K data, frequency conversion, and CEFR parsing behavior in [Phrase.kt](../app/src/main/java/com/voiceex/app/Phrase.kt).
- Dictionary assets are tracked by hierarchy. Selection is persisted separately from imported questions: unchecking a file removes it from practice selection without deleting its rows. Only one study-language folder may be selected. Do not equate `ACTIVE`, asset selection, or row existence.
- Preserve legacy SQLite names and persisted spellings (`HIERARHY`, misspelled legacy columns, `TIPS_CONT`, and `WORD`) unless a migration explicitly converts compatibility data. Update `DATABASE_VERSION` and `onUpgrade` together. `UNANSWERED_ERROR_COUNT` is `999_999_999`; never silently replace it with zero.
- Keep session behavior consistent: `TIPS_COUNT` determines first-try status, distinct mistake thresholds are session-specific, and one incorrect attempt per question in a session updates the active/passive error counters according to the current direction and multiplier.
- Preserve work-on-mistakes rules in pure helpers in `Phrase.kt` and persistence in `PracticeDatabase.kt`. Changes to ordering or counters must include focused unit coverage.
- Keep answer direction, prompt language, answer language, recognition locale, TTS voice, and accepted translations synchronized. Android recognition, Whisper, and Vosk are independent mutually exclusive modes.
- Android callbacks, executors, and native results are asynchronous. Preserve attempt IDs and active/practice-state checks; do not process a stale Whisper, Vosk, SpeechRecognizer, or model-install result.
- Keep model catalog metadata, asset file names, download URLs, and SHA-1 checks consistent. Do not add model binaries or large generated build/cached directories to source changes.
- Use existing package names, Kotlin style, and JUnit 4 assertions. Avoid Android dependencies in pure domain tests.
