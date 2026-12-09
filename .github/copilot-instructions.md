# Copilot instructions

## Build and verification

The project is a single Android app module (`:app`). It uses JDK 21, Android SDK Platform 35, NDK 26.1.10909125, and CMake 3.22.1.

The checked-in Gradle wrapper is not executable in this checkout, so invoke it through Bash:

```sh
bash gradlew :app:assembleDebug
bash gradlew :app:testDebugUnitTest
bash gradlew :app:lintDebug
```

Run one test class or method with JUnit's `--tests` filter:

```sh
bash gradlew :app:testDebugUnitTest --tests 'com.voiceex.app.PhraseTest'
bash gradlew :app:testDebugUnitTest --tests 'com.voiceex.app.PhraseTest.parsesMultipleAcceptedTranslations'
```

Building runs `prepareBundledWhisperModel`, which downloads the multilingual Whisper Base model and checks its SHA-1 before packaging. Native builds also fetch whisper.cpp through CMake FetchContent. A build therefore requires network access unless the required outputs and sources are already cached.

## Architecture

- `MainActivity.kt` owns the Compose UI and most application coordination: practice state, dictionary selection/editing, Android speech recognition and text-to-speech callbacks, settings, and the optional Whisper flow. Recognition and model work cross between Android callbacks/background executors and the main thread; preserve attempt/state checks when changing asynchronous paths.
- `PracticeDatabase.kt` is the SQLite persistence boundary. It owns the question, selected asset hierarchy, practice session, and history data and maintains schema upgrades. Keep database behavior and its versioned migrations together; `docs/database-schema.sql` and the ER diagram document the schema.
- `Phrase.kt` contains the platform-independent question model and domain helpers: dictionary parsing/formatting, answer normalization, voice-command parsing, selection, and work-on-mistakes rules. This is the main home for logic that can be tested without Android.
- Whisper is an optional local recognizer. `WhisperAudioRecorder.kt` captures mono 16 kHz audio, `WhisperEngine.kt` manages the model and JNI calls, and `app/src/main/cpp/whisper_jni.cpp` bridges to the whisper.cpp library configured by `CMakeLists.txt`. Model metadata and integrity checks live in `WhisperModelCatalog.kt`.
- `VoicePracticeService.kt` is the microphone foreground service used during active practice. Keep its lifecycle and the activity's recognition/recording lifecycle coordinated.
- JVM unit tests live in `app/src/test`; there is no instrumentation-test source set. Existing tests emphasize pure parsing, matching, recognition/model helpers, and practice rules.

## Repository-specific conventions

- Dictionary assets are parsed by content, not filename. Phrase rows are `prompt | accepted answer...` (or tab-separated); an optional leading integer is frequency. Word rows include a CEFR level (`A1`–`C2`), with optional frequency. Phrase rows may contain several accepted translations. Keep parser and formatter changes aligned with the actual asset formats and tests.
- Dictionary files are imported into SQLite and tracked by asset hierarchy. Selection is persisted, only one study-language folder can be selected at once, and unchecking a file removes it from practice selection without deleting imported question rows. Do not equate asset selection with row existence or the `ACTIVE` field.
- Database names and legacy spellings are part of the persisted schema. Preserve compatibility through `onUpgrade` migrations rather than renaming or reshaping existing tables in place.
- Practice behavior depends on session-specific `TIPS_COUNT`, error ordering, and the work-on-mistakes multiplier/threshold. Keep pure decision logic in `Phrase.kt` and persistence updates in `PracticeDatabase.kt`.
- Language direction and recognition locale are associated with the selected dictionary language/file; answer matching normalizes speech and accepts any configured translation. When changing this flow, keep prompt/answer languages, TTS voice, recognizer locale, and accepted translations in sync.
- Keep bundled/downloaded Whisper model catalog metadata, file names, and SHA-1 checks consistent. Model loading is native and potentially expensive; do not move it onto the UI thread.
