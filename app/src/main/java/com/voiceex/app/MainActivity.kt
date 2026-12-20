package com.voiceex.app

import android.Manifest
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.res.AssetManager
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.database.sqlite.SQLiteException
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognitionPart
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.draw.rotate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.ui.window.Dialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import java.util.Locale
import java.text.SimpleDateFormat
import java.util.Date
import java.util.UUID
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.roundToInt
import android.util.Log
import androidx.compose.foundation.text.selection.SelectionContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Paper = Color(0xFFF4F6F1)
private val Ink = Color(0xFF1C2926)
private val Muted = Color(0xFF74817B)
private val Green = Color(0xFF15765F)
private val GreenDark = Color(0xFF105B49)
private val Coral = Color(0xFFC85C47)
private val Line = Color(0xFFDCE3DC)
private val DirectionPink = Color(0xFFFCE4EC)
private val DirectionPinkBorder = Color(0xFFF8BBD0)
private val DirectionPinkContent = Color(0xFF880E4F)
private const val DEFAULT_RECOGNITION_LANGUAGE = "en-US"
private const val DEFAULT_PRIMARY_RECOGNITION_LANGUAGE = "ru-RU"
private const val STARTUP_DIAGNOSTICS_TAG = "VoiceExStartupDiag"
private const val MAX_RECOGNITION_COMPLETE_SILENCE_HALF_SECONDS = 20
private const val RECOGNITION_COMPLETE_SILENCE_STEP_MILLIS = 500L
private const val DEFAULT_RECOGNITION_COMPLETE_SILENCE_HALF_SECONDS = 10
private const val RECOGNITION_CLIENT_ERROR_RETRY_DELAY_MILLIS = 300L
private val dictionaryAssetImportLock = Any()
private const val MAX_ERROR_INCREMENT = 10
private const val DEFAULT_MISTAKE_REPETITIONS = 1
private const val DEFAULT_RUSSIAN_VOICE = "ru-RU-x-rue-network"
private const val DEFAULT_MISTAKE_QUESTION_THRESHOLD = 0
private const val MAX_MISTAKE_QUESTION_THRESHOLD = 100
private const val PRIMARY_LANGUAGE_CODE = "RU"
private val COMMON_ENGLISH_RECOGNITION_LANGUAGES = listOf(
    "en-US",
    "en-GB",
    "en-AU",
    "en-CA",
    "en-IN",
    "en-IE",
    "en-NZ",
    "en-ZA",
    "en-SG",
)
private val COMMON_RECOGNITION_LANGUAGES = COMMON_ENGLISH_RECOGNITION_LANGUAGES + listOf(
    "de-DE",
    "de-AT",
    "de-CH",
    "ru-RU",
)

private data class AnswerReveal(val recognized: String, val expected: String)

private enum class MicrophonePermissionPurpose {
    PRACTICE,
    ACOUSTIC_RECORDING,
    ACOUSTIC_CALIBRATION,
    RECOGNITION_CALIBRATION,
}

private data class AcousticCompensation(
    val mfccDistance: Double,
    val spectrumDistance: Double,
    val calibrationProfile: AcousticCalibrationProfile,
    val language: String,
    val voiceName: String?,
    val engineName: String?,
    val word: String,
)

private data class PendingSpeech(
    val text: String,
    val language: String,
    val onFinished: (() -> Unit)?,
)

private data class LoadedAssetDictionaries(
    val hierarchy: List<HierarchyNode>,
    val studyRecognitionLanguages: Map<String, String>,
    val directions: Map<String, Boolean>,
    val selectedQuestionCount: Int,
    val loadStatus: String,
)

private data class PracticeUiState(
    val sourceText: String = "",
    val isPracticingWords: Boolean = false,
    val currentIndex: Int = 0,
    val practiceQuestionIds: List<Long> = emptyList(),
    val practiceQuestionOverrideIds: List<Long>? = null,
    val currentQuestion: Phrase? = null,
    val isActive: Boolean = false,
    val isPaused: Boolean = false,
    val feedback: String = "Choose Start to begin.",
    val recognitionStatus: String = "",
    val loadStatus: String = "Loading dictionaries...",
    val dictionariesReady: Boolean = false,
    val selectedQuestionCount: Int = 0,
    val firstTryRating: FirstTryRating = FirstTryRating(),
    val reveal: AnswerReveal? = null,
    val russianVoices: List<String> = emptyList(),
    val englishVoices: List<String> = emptyList(),
    val selectedRussianVoice: String = "",
    val selectedEnglishVoice: String = "",
    val voicesByLanguage: Map<String, List<String>> = emptyMap(),
    val selectedVoicesByLanguage: Map<String, String> = emptyMap(),
    val selectedStudyRecognitionLanguages: Map<String, String> = emptyMap(),
    val recognitionLanguages: List<String> = COMMON_RECOGNITION_LANGUAGES,
    val selectedRecognitionLanguage: String = DEFAULT_RECOGNITION_LANGUAGE,
    val selectedPrimaryRecognitionLanguage: String = DEFAULT_PRIMARY_RECOGNITION_LANGUAGE,
    val recognitionLanguageStatus: String = "Loading recognition languages...",
    val installedOnDeviceLanguages: Set<String> = emptySet(),
    val recognitionSupportChecked: Boolean = false,
    val recognitionSupportCheckFailed: Boolean = false,
    val offlineRecognitionEnabled: Boolean = false,
    val segmentedRecognitionEnabled: Boolean = false,
    val offlineRecognitionStatus: String = "Checking on-device recognition...",
    val voiceStatus: String = "Loading voices...",
    val speechCalibrationRunning: Boolean = false,
    val speechCalibrationStatus: String = "",
    val savedSpeechCalibration: SpeechCalibrationReport? = null,
    val acousticAnswerMatchingEnabled: Boolean = false,
    val acousticComparisonUsesMicrophone: Boolean = false,
    val acousticReferenceAudioReady: Boolean = false,
    val acousticComparisonAudioReady: Boolean = false,
    val acousticTolerance: Int = 5,
    val acousticCompensation: AcousticCompensation? = null,
    val acousticTestEnabled: Boolean = false,
    val acousticTestStatus: String = "",
    val acousticGraphReferenceAudio: PcmAudio? = null,
    val acousticGraphComparisonAudio: PcmAudio? = null,
    val recognitionCompleteSilenceHalfSeconds: Int = DEFAULT_RECOGNITION_COMPLETE_SILENCE_HALF_SECONDS,
    val workOnMistakeRepetitions: Int = DEFAULT_MISTAKE_REPETITIONS,
    val workOnMistakeThreshold: Int = DEFAULT_MISTAKE_QUESTION_THRESHOLD,
    val directionReversedByAssetPath: Map<String, Boolean> = emptyMap(),
    val workOnMistakesAvailable: Boolean = false,
    val historySessions: List<PracticeSessionHistory> = emptyList(),
    val historyDetails: List<SessionQuestionDetail> = emptyList(),
    val historyDetailTitle: String = "",
    val historyStatus: String = "",
    val dictionaryStatus: String = "",
    val reportDictionaryAssetPaths: Map<String, String> = emptyMap(),
    val assetHierarchy: List<HierarchyNode> = emptyList(),
    val backupStatus: String = "",
) {
    val activeQuestionCount: Int
        get() = practiceQuestionIds.size
    val studyLanguageCode: String
        get() = selectedAssetPaths(assetHierarchy)
            .firstNotNullOfOrNull(::dictionaryLanguageCode)
            ?: "EN"
    val currentAnswerRecognitionLanguage: String
        get() {
            val answerCode = currentQuestion?.answerLanguageCode ?: studyLanguageCode
            return if (answerCode == PRIMARY_LANGUAGE_CODE) {
                selectedPrimaryRecognitionLanguage
            } else {
                selectedStudyRecognitionLanguages[answerCode] ?: defaultRecognitionLanguage(answerCode)
            }
        }
    val currentQuestionDirection: String
        get() = currentQuestion?.let {
            "${it.promptLanguageCode} → ${it.answerLanguageCode}"
        } ?: "$PRIMARY_LANGUAGE_CODE → $studyLanguageCode"
}

class MainActivity : androidx.activity.ComponentActivity() {
    private val startupStartedAtMs = android.os.SystemClock.elapsedRealtime()
    private var uiState by mutableStateOf(PracticeUiState())
    private var dictionaryLoadError by mutableStateOf<String?>(null)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var speechRecognizerIsOnDevice: Boolean? = null
    private var calibrationRecognizer: SpeechRecognizer? = null
    private var speechCalibrationAttemptId = 0L
    private var pendingSpeechCalibrationPhrase: String? = null
    private var speechCalibrationTimeout: Runnable? = null
    private var speechCalibrationOwnsService = false
    private var textToSpeech: TextToSpeech? = null
    private var acousticVoiceMatcher: AcousticVoiceMatcher? = null
    private var microphonePermissionPurpose = MicrophonePermissionPurpose.PRACTICE
    private var pendingAcousticRecordingWord: String? = null
    private var pendingAcousticCalibrationReference: AcousticWordAudio? = null
    private var acousticRecordingAttemptId = 0L
    private var acousticReferenceGenerationId = 0L
    private var acousticComparisonGenerationId = 0L
    private var acousticReferencePreview: AcousticWordAudio? = null
    private var acousticComparisonPreview: AcousticWordAudio? = null
    private var acousticMicrophoneRecording: PcmAudio? = null
    private var textToSpeechReady = false
    private var textToSpeechInitializationFailed = false
    private var pendingSpeech: PendingSpeech? = null
    private var recognitionAttemptId = 0L
    private var activeRecognitionAttemptId: Long? = null
    private var recognitionSupportCheckId = 0L
    private var utteranceId: String? = null
    private var speechContinuation: (() -> Unit)? = null
    private var practiceServiceStarted = false
    private var dictionaryProgressBarView: ManualProgressBarView? = null
    private var initialDictionaryLoadStarted = false
    private lateinit var practiceDatabase: PracticeDatabase
    private var currentSessionId: Long? = null
    private var lastCompletedSessionId: Long? = null
    private var currentSessionQuestionId: Long? = null
    private var isWorkingOnMistakes = false
    private var currentSelectedTestFilter: TestFilter? = null

    private data class AcousticWordAudio(
        val word: String,
        val language: String,
        val voiceName: String?,
        val engineName: String?,
        val audio: PcmAudio,
    ) {
        fun matches(word: String, language: String, voiceName: String?, engineName: String?): Boolean =
            this.word == word && this.language == language && this.voiceName == voiceName &&
                this.engineName == engineName
    }

    private fun getAcousticVoiceMatcher(): AcousticVoiceMatcher =
        acousticVoiceMatcher ?: AcousticVoiceMatcher(
            applicationContext,
            textToSpeech?.defaultEngine,
        ).also { acousticVoiceMatcher = it }

    private val backupCreateLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
            if (uri != null) createPracticeBackup(uri)
        }

    private val backupRestoreLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) restorePracticeBackup(uri)
        }

    private val microphonePermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        when (microphonePermissionPurpose) {
            MicrophonePermissionPurpose.ACOUSTIC_RECORDING -> {
                microphonePermissionPurpose = MicrophonePermissionPurpose.PRACTICE
                val word = pendingAcousticRecordingWord
                pendingAcousticRecordingWord = null
                if (granted && uiState.acousticTestEnabled && word != null) {
                    runAcousticRecording(word)
                } else if (!granted && uiState.acousticTestEnabled) {
                    updateState {
                        copy(
                            acousticTestEnabled = false,
                            acousticTestStatus = "Allow microphone access to record the comparison audio.",
                        )
                    }
                }
            }
            MicrophonePermissionPurpose.ACOUSTIC_CALIBRATION -> {
                microphonePermissionPurpose = MicrophonePermissionPurpose.PRACTICE
                val reference = pendingAcousticCalibrationReference
                if (granted && reference != null) {
                    playAcousticCalibrationReference(reference)
                } else {
                    pendingAcousticCalibrationReference = null
                    updateState {
                        copy(
                            acousticTestEnabled = false,
                            acousticTestStatus = "Allow microphone access to calibrate acoustic compensation.",
                        )
                    }
                }
            }
            MicrophonePermissionPurpose.RECOGNITION_CALIBRATION -> {
                microphonePermissionPurpose = MicrophonePermissionPurpose.PRACTICE
                val phrase = pendingSpeechCalibrationPhrase
                pendingSpeechCalibrationPhrase = null
                if (granted && phrase != null) {
                    runSpeechCalibration(phrase)
                } else if (!granted) {
                    updateState {
                        copy(
                            speechCalibrationRunning = false,
                            speechCalibrationStatus = "Allow microphone access to run speech calibration.",
                        )
                    }
                }
            }
            MicrophonePermissionPurpose.PRACTICE -> if (granted) {
                beginPrompt()
            } else {
                updateState {
                    copy(
                        recognitionStatus = "Allow microphone access in Android settings to speak your translation.",
                    )
                }
            }
        }
    }

    private fun isTransientRecognitionSupportError(error: Int): Boolean = when (error) {
        SpeechRecognizer.ERROR_CANNOT_CHECK_SUPPORT,
        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
        SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE,
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS,
        -> false
        else -> true
    }

    private fun recognitionSupportErrorName(error: Int): String = when (error) {
        SpeechRecognizer.ERROR_AUDIO -> "audio error"
        SpeechRecognizer.ERROR_CLIENT -> "client error"
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "insufficient permissions"
        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED -> "language not supported"
        SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> "language unavailable"
        SpeechRecognizer.ERROR_NETWORK -> "network error"
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "network timeout"
        SpeechRecognizer.ERROR_NO_MATCH -> "no match"
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "recognizer busy"
        SpeechRecognizer.ERROR_SERVER -> "server error"
        SpeechRecognizer.ERROR_SERVER_DISCONNECTED -> "server disconnected"
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "speech timeout"
        SpeechRecognizer.ERROR_TOO_MANY_REQUESTS -> "too many requests"
        SpeechRecognizer.ERROR_CANNOT_CHECK_SUPPORT -> "support check not supported"
        else -> "speech service error"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        logStartupPhase("onCreate_start")
        timedStartupStep("database_open") {
            practiceDatabase = PracticeDatabase(this)
            practiceDatabase.finishOpenSessions()
        }
        timedStartupStep("load_saved_settings") {
            getPreferences(MODE_PRIVATE).edit()
                .remove(FIRST_TRY_ATTEMPTED_KEY)
                .remove(FIRST_TRY_CORRECT_KEY)
                .apply()
            loadSavedMistakeRepetitions()
            loadSavedMistakeThreshold()
            loadSavedRecognitionLanguage()
            timedStartupStep("load_offline_recognition_settings") { loadSavedOfflineRecognition() }
            removeLegacySpeechModels()
            loadSavedReportDictionaries()
            loadSavedSegmentedRecognition()
            loadSavedRecognitionCompleteSilence()
            loadSavedSpeechCalibration()
            loadSavedAcousticSettings()
        }
        logStartupPhase("recognition_mode", " offline=${uiState.offlineRecognitionEnabled}")
        val setContentStartedAtMs = android.os.SystemClock.elapsedRealtime()
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(
                primary = Green,
                onPrimary = Color.White,
                secondary = GreenDark,
                background = Paper,
                surface = Color.White,
                onSurface = Ink,
                error = Coral,
            )) {
                Surface(modifier = Modifier.fillMaxSize(), color = Paper) {
                    if (dictionaryLoadError == null) {
                        VoicePracticeScreen(
                            state = uiState,
                            onHierarchyChanged = ::saveAssetHierarchySelection,
                            onStartPractice = { testFilter ->
                                currentSelectedTestFilter = testFilter
                                when {
                                    uiState.isActive -> pausePractice()
                                    uiState.isPaused -> resumePractice()
                                    uiState.workOnMistakesAvailable -> startWorkOnMistakes(lastCompletedSessionId)
                                    else -> requestMicrophoneAndStart(testFilter)
                                }
                            },
                            onSelectTestFilter = { currentSelectedTestFilter = it },
                            onResetPractice = ::resetPractice,
                            onImport = ::importPhrases,
                            onSavePhrases = ::savePhrases,
                            onCreateBackup = {
                                val timestamp = SimpleDateFormat("yyyy-MM-dd_HHmm", Locale.US)
                                    .format(Date())
                                backupCreateLauncher.launch("VoicePractice_$timestamp.voiceex")
                            },
                            onRestoreBackup = {
                                backupRestoreLauncher.launch(arrayOf("application/octet-stream", "application/zip", "*/*"))
                            },
                            onChooseRussianVoice = { saveVoice(it, true) },
                            onChooseRecognitionLanguage = ::savePrimaryRecognitionLanguage,
                            onChooseStudyVoice = ::saveStudyVoice,
                            onChooseStudyRecognitionLanguage = ::saveStudyRecognitionLanguage,
                            onOfflineRecognitionChange = ::saveOfflineRecognition,
                            onSegmentedRecognitionChange = ::saveSegmentedRecognition,
                            onRecognitionSilenceChange = ::saveRecognitionCompleteSilence,
                            onRunSpeechCalibration = ::requestSpeechCalibration,
                            onCancelSpeechCalibration = ::cancelSpeechCalibration,
                            onClearSpeechCalibration = ::clearSpeechCalibration,
                            onAcousticModeChange = ::saveAcousticMode,
                            onCompareAcousticWords = ::runAcousticComparison,
                            onAcousticToleranceChange = ::saveAcousticTolerance,
                            onAcousticInputChanged = ::clearAcousticInput,
                            onGenerateAcousticAudio = ::generateAcousticAudio,
                            onRecordAcousticAudio = ::recordAcousticComparison,
                            onPlayAcousticAudio = ::playPreparedAcousticAudio,
                            onRecordCalibrationData = ::playAndRecordAcousticCalibration,
                            onCalibrateAcousticCompensation = ::calibrateAcousticCompensation,
                            onClearAcousticCompensation = ::clearAcousticCompensation,
                            onMistakeRepetitionsChange = ::saveMistakeRepetitions,
                            onMistakeThresholdChange = ::saveMistakeThreshold,
                            onOpenHistory = ::loadHistory,
                            onLoadWordReportCount = ::loadWordReportCount,
                            onSelectReportDictionary = ::saveReportDictionary,
                            onLoadDictionaryQuestionIds = ::loadDictionaryQuestionIds,
                            onLoadDictionaryQuestion = { questionId -> practiceDatabase.loadQuestion(questionId) },
                            onSaveDictionaryQuestion = ::saveDictionaryQuestion,
                            onDeleteDictionaryQuestion = ::deleteDictionaryQuestion,
                            onToggleDictionaryDirection = ::toggleDictionaryDirection,
                            onShowHistoryDetails = ::showHistoryDetails,
                            onLoadTestFilterSessions = practiceDatabase::loadTestFilterSessions,
                            onProgressBarViewCreated = { dictionaryProgressBarView = it },
                            onProgressBarSurfaceReady = ::onProgressBarSurfaceReady,
                        )
                    } else {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(24.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text("Dictionary loading failed.", color = Coral, fontSize = 20.sp)
                            Text(dictionaryLoadError.orEmpty(), color = Ink, fontSize = 14.sp)
                        }
                    }
                }
            }
        }
        logStartupPhase(
            "setContent_returned",
            " durationMs=${android.os.SystemClock.elapsedRealtime() - setContentStartedAtMs}",
        )
    }

    private fun onProgressBarSurfaceReady(view: ManualProgressBarView) {
        dictionaryProgressBarView = view
        if (uiState.dictionariesReady || initialDictionaryLoadStarted) return
        initialDictionaryLoadStarted = true
        logStartupPhase("first_surface_ready")
        try {
            timedStartupStep("dictionary_load") {
                loadAssetDictionaries(view::showProgress)
            }
        } catch (error: Exception) {
            view.clearProgress()
            Log.e("SpeechVG_Assets", "Could not load asset dictionaries.", error)
            val message = "Could not load asset dictionaries: ${error.message ?: "unknown error"}"
            dictionaryLoadError = message
            updateState { copy(loadStatus = message) }
            return
        }
        view.clearProgress()
        timedStartupStep("speech_initialization_request") { initializeSpeech() }
    }

    private fun logStartupPhase(phase: String, details: String = "") {
        Log.i(
            STARTUP_DIAGNOSTICS_TAG,
            "sinceLaunchMs=${android.os.SystemClock.elapsedRealtime() - startupStartedAtMs} " +
                "phase=$phase$details",
        )
    }

    private inline fun <T> timedStartupStep(phase: String, block: () -> T): T {
        val startedAtMs = android.os.SystemClock.elapsedRealtime()
        try {
            return block()
        } finally {
            val durationMs = android.os.SystemClock.elapsedRealtime() - startedAtMs
            logStartupPhase("$phase durationMs=$durationMs")
        }
    }

    private fun initializeSpeech() {
        val recognizerStartedAtMs = android.os.SystemClock.elapsedRealtime()
        val recognizerReady = ensureSpeechRecognizer()
        logStartupPhase(
            "speech_recognizer_ready durationMs=" +
                "${android.os.SystemClock.elapsedRealtime() - recognizerStartedAtMs}" +
                " onDevice=${uiState.offlineRecognitionEnabled} available=$recognizerReady",
        )
        if (recognizerReady) loadRecognitionLanguages()

        val textToSpeechStartedAtMs = android.os.SystemClock.elapsedRealtime()
        textToSpeech = TextToSpeech(this) { result ->
            logStartupPhase(
                "text_to_speech_initialized durationMs=" +
                    "${android.os.SystemClock.elapsedRealtime() - textToSpeechStartedAtMs} result=$result",
            )
            mainHandler.post {
                if (result == TextToSpeech.SUCCESS) {
                    textToSpeechReady = true
                    textToSpeech?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(id: String?) = Unit
                        override fun onDone(id: String?) = runOnUiThread { finishSpeech(id) }
                        @Deprecated("Deprecated in Java")
                        override fun onError(id: String?) = runOnUiThread {
                            updateState { copy(recognitionStatus = "Could not speak the phrase. Check the installed voices in Android settings.") }
                            finishSpeech(id)
                        }
                        override fun onError(id: String?, errorCode: Int) = onError(id)
                    })
                    loadVoices()
                    pendingSpeech?.let { request ->
                        pendingSpeech = null
                        startSpeech(request)
                    }
                } else {
                    textToSpeechInitializationFailed = true
                    updateState {
                        copy(voiceStatus = "Text-to-speech is unavailable. Install or enable a text-to-speech service in Android settings.")
                    }
                    pendingSpeech?.let { request ->
                        pendingSpeech = null
                        updateState {
                            copy(recognitionStatus = "Could not speak the prompt; starting microphone recognition without audio.")
                        }
                        request.onFinished?.invoke()
                    }
                }
            }
        }
    }

    private fun ensureSpeechRecognizer(): Boolean {
        val useOnDevice = uiState.offlineRecognitionEnabled
        val wasActive = uiState.isActive
        if (speechRecognizer != null && speechRecognizerIsOnDevice == useOnDevice) return true
        speechRecognizer?.destroy()
        speechRecognizer = null
        speechRecognizerIsOnDevice = null
        val recognizerAvailable = if (useOnDevice) {
            isOnDeviceRecognizerAvailable()
        } else {
            SpeechRecognizer.isRecognitionAvailable(this)
        }
        if (!recognizerAvailable) {
            updateState {
                copy(
                    isActive = false,
                    recognitionStatus = if (useOnDevice) {
                        "On-device speech recognition is unavailable on this device. Turn off Offline recognition or install an on-device recognition service."
                    } else {
                        "Speech recognition is unavailable. Install or enable a speech recognition service in Android settings."
                    },
                )
            }
            if (wasActive) {
                stopPracticeService()
                finishHistorySession()
            }
            return false
        }
        return try {
            speechRecognizer = if (useOnDevice) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
                } else {
                    return false
                }
            } else {
                SpeechRecognizer.createSpeechRecognizer(this)
            }
            speechRecognizerIsOnDevice = useOnDevice
            true
        } catch (error: RuntimeException) {
            updateState {
                copy(
                    isActive = false,
                    recognitionStatus = "Could not connect to the speech recognition service: ${error.message ?: "service error"}.",
                )
            }
            if (wasActive) {
                stopPracticeService()
                finishHistorySession()
            }
            false
        }
    }

    private fun loadSavedRecognitionLanguage() {
        val preferences = getPreferences(MODE_PRIVATE)
        val language = preferences
            .getString(RECOGNITION_LANGUAGE_KEY, DEFAULT_RECOGNITION_LANGUAGE)
            ?: DEFAULT_RECOGNITION_LANGUAGE
        val primaryLanguage = preferences
            .getString(PRIMARY_RECOGNITION_LANGUAGE_KEY, DEFAULT_PRIMARY_RECOGNITION_LANGUAGE)
            ?: DEFAULT_PRIMARY_RECOGNITION_LANGUAGE
        uiState = uiState.copy(
            recognitionLanguages = (COMMON_RECOGNITION_LANGUAGES + language + primaryLanguage).distinct(),
            selectedRecognitionLanguage = language,
            selectedPrimaryRecognitionLanguage = primaryLanguage,
        )
    }

    private fun studyRecognitionPreferenceKey(languageCode: String): String =
        "$STUDY_RECOGNITION_LANGUAGE_KEY_PREFIX.${languageCode.uppercase(Locale.US)}"

    private fun studyVoicePreferenceKey(languageCode: String): String =
        "$STUDY_VOICE_KEY_PREFIX.${languageCode.uppercase(Locale.US)}"

    private fun directionPreferenceKey(assetPath: String): String =
        "voicePractice.direction.$assetPath"

    private fun removeLegacySpeechModels() {
        listOf(
            File(filesDir, "vosk-models"),
            File(filesDir, "whisper-models"),
            File(filesDir, "whisper-model.bin"),
            File(filesDir, "whisper-model.bin.tmp"),
        ).forEach { modelPath ->
            check(!modelPath.exists() || modelPath.deleteRecursively()) {
                "Could not remove legacy speech model data at ${modelPath.path}."
            }
        }
        getPreferences(MODE_PRIVATE).edit()
            .remove("voicePractice.whisperRecognition")
            .remove("voicePractice.whisperConfirmation")
            .remove("voicePractice.whisperSelectedModel")
            .remove("voicePractice.whisperModelPath")
            .remove("voicePractice.whisperModelName")
            .remove("voicePractice.voskRecognition")
            .remove("voicePractice.voskConfirmation")
            .remove("voicePractice.voskSelectedModel")
            .apply()
    }

    private fun loadSavedOfflineRecognition() {
        uiState = uiState.copy(
            offlineRecognitionEnabled = getPreferences(MODE_PRIVATE)
                .getBoolean(OFFLINE_RECOGNITION_KEY, false),
            offlineRecognitionStatus = offlineRecognitionStatus(
                language = uiState.selectedRecognitionLanguage,
                installedLanguages = uiState.installedOnDeviceLanguages,
                supportChecked = uiState.recognitionSupportChecked,
                supportCheckFailed = uiState.recognitionSupportCheckFailed,
                sdkInt = Build.VERSION.SDK_INT,
                recognizerAvailable = isOnDeviceRecognizerAvailable(),
            ),
        )
    }

    private fun loadSavedReportDictionaries() {
        val preferences = getPreferences(MODE_PRIVATE)
        uiState = uiState.copy(
            reportDictionaryAssetPaths = WordCefrReport.entries.mapNotNull { report ->
                preferences.getString(report.dictionaryPreferenceKey, null)
                    ?.let { report.name to it }
            }.toMap(),
        )
    }

    private fun saveReportDictionary(report: WordCefrReport, assetPath: String) {
        getPreferences(MODE_PRIVATE).edit()
            .putString(report.dictionaryPreferenceKey, assetPath)
            .apply()
        updateState {
            copy(reportDictionaryAssetPaths = reportDictionaryAssetPaths + (report.name to assetPath))
        }
    }

    private fun restartActiveRecognition() {
        if (!uiState.isActive) return
        cancelRecognition()
        startListening(uiState.currentAnswerRecognitionLanguage)
    }

    private fun loadSavedSegmentedRecognition() {
        uiState = uiState.copy(
            segmentedRecognitionEnabled = getPreferences(MODE_PRIVATE)
                .getBoolean(SEGMENTED_RECOGNITION_KEY, false),
        )
    }

    private fun loadSavedRecognitionCompleteSilence() {
        val preferences = getPreferences(MODE_PRIVATE)
        val savedHalfSeconds = preferences.getInt(
            RECOGNITION_COMPLETE_SILENCE_KEY,
            DEFAULT_RECOGNITION_COMPLETE_SILENCE_HALF_SECONDS,
        ).coerceIn(0, MAX_RECOGNITION_COMPLETE_SILENCE_HALF_SECONDS)
        preferences.edit().remove(LEGACY_RECOGNITION_SILENCE_KEY).apply()
        uiState = uiState.copy(recognitionCompleteSilenceHalfSeconds = savedHalfSeconds)
    }

    private fun loadSavedSpeechCalibration() {
        val preferences = getPreferences(MODE_PRIVATE)
        val language = preferences.getString(SPEECH_CALIBRATION_LANGUAGE_KEY, null) ?: return
        val expected = preferences.getString(SPEECH_CALIBRATION_EXPECTED_KEY, null) ?: return
        val recognized = preferences.getString(SPEECH_CALIBRATION_RECOGNIZED_KEY, null) ?: return
        val averageRms = preferences.getFloat(SPEECH_CALIBRATION_AVERAGE_RMS_KEY, Float.NaN)
        val peakRms = preferences.getFloat(SPEECH_CALIBRATION_PEAK_RMS_KEY, Float.NaN)
        uiState = uiState.copy(
            savedSpeechCalibration = SpeechCalibrationReport(
                language = language,
                offline = preferences.getBoolean(SPEECH_CALIBRATION_OFFLINE_KEY, false),
                expectedText = expected,
                recognizedText = recognized,
                matched = preferences.getBoolean(SPEECH_CALIBRATION_MATCHED_KEY, false),
                metrics = SpeechCalibrationMetrics(
                    averageRmsDb = averageRms.takeIf(Float::isFinite),
                    peakRmsDb = peakRms.takeIf(Float::isFinite),
                ),
                completedAtMillis = preferences.getLong(SPEECH_CALIBRATION_TIMESTAMP_KEY, 0L),
            ),
        )
    }

    private fun loadSavedAcousticSettings() {
        val preferences = getPreferences(MODE_PRIVATE)
        val savedMfccDistance = preferences.getFloat(ACOUSTIC_COMPENSATION_MFCC_KEY, Float.NaN).toDouble()
        val savedSpectrumDistance =
            preferences.getFloat(ACOUSTIC_COMPENSATION_SPECTRUM_KEY, Float.NaN).toDouble()
        val compensation = if (
            savedMfccDistance in 0.0..1.0 &&
            savedSpectrumDistance in 0.0..1.0 &&
            preferences.contains(ACOUSTIC_COMPENSATION_LANGUAGE_KEY)
        ) {
            preferences.getString(ACOUSTIC_COMPENSATION_PROFILE_KEY, null)
                ?.let(AcousticCalibrationProfile::parse)
                ?.let { calibrationProfile ->
                    AcousticCompensation(
                        mfccDistance = savedMfccDistance,
                        spectrumDistance = savedSpectrumDistance,
                        calibrationProfile = calibrationProfile,
                        language = preferences.getString(ACOUSTIC_COMPENSATION_LANGUAGE_KEY, "").orEmpty(),
                        voiceName = preferences.getString(ACOUSTIC_COMPENSATION_VOICE_KEY, "").orEmpty().ifEmpty { null },
                        engineName = preferences.getString(ACOUSTIC_COMPENSATION_ENGINE_KEY, "").orEmpty().ifEmpty { null },
                        word = preferences.getString(ACOUSTIC_COMPENSATION_WORD_KEY, "").orEmpty(),
                    )
                }
        } else {
            null
        }
        uiState = uiState.copy(
            acousticAnswerMatchingEnabled = preferences.getBoolean(ACOUSTIC_MODE_KEY, false),
            acousticTolerance = preferences.getInt(ACOUSTIC_TOLERANCE_KEY, 5).coerceIn(0, 10),
            acousticCompensation = compensation,
        )
    }

    private fun saveAcousticMode(enabled: Boolean) {
        getPreferences(MODE_PRIVATE).edit().putBoolean(ACOUSTIC_MODE_KEY, enabled).apply()
        updateState { copy(acousticAnswerMatchingEnabled = enabled) }
        if (uiState.isActive) {
            cancelRecognition()
            acousticVoiceMatcher?.cancel()
            startListening(uiState.currentAnswerRecognitionLanguage)
        }
    }

    private fun clearAcousticInput(isReference: Boolean) {
        acousticVoiceMatcher?.cancel()
        pendingAcousticRecordingWord = null
        pendingAcousticCalibrationReference = null
        acousticRecordingAttemptId++
        if (isReference) {
            acousticReferenceGenerationId++
        } else {
            acousticComparisonGenerationId++
        }
        val referenceAudioReady = acousticReferencePreview != null
        val comparisonAudioReady = if (uiState.acousticComparisonUsesMicrophone) {
            acousticMicrophoneRecording != null
        } else {
            acousticComparisonPreview != null
        }
        val editedAudioReady = if (isReference) referenceAudioReady else comparisonAudioReady
        updateState {
            copy(
                acousticTestEnabled = false,
                acousticTestStatus = if (editedAudioReady) {
                    "Prepared audio retained. The word label was updated."
                } else {
                    ""
                },
                acousticReferenceAudioReady = referenceAudioReady,
                acousticComparisonAudioReady = comparisonAudioReady,
                acousticGraphReferenceAudio = null,
                acousticGraphComparisonAudio = null,
            )
        }
    }

    private fun playAndRecordAcousticCalibration(referenceWord: String) {
        val reference = referenceWord.trim()
        if (reference.isBlank()) {
            updateState {
                copy(
                    acousticTestEnabled = false,
                    acousticTestStatus = "Enter a reference word first.",
                )
            }
            return
        }

        val language = uiState.currentAnswerRecognitionLanguage
        val voiceName = selectedAcousticVoice(language)
        val preparedReference = acousticReferencePreview
        if (preparedReference?.matches(reference, language, voiceName, textToSpeech?.defaultEngine) != true) {
            updateState {
                copy(
                    acousticTestEnabled = false,
                    acousticTestStatus = "Generate the reference with the current TTS voice before calibration.",
                )
            }
            return
        }

        if (uiState.isActive) pausePractice()
        acousticVoiceMatcher?.cancel()
        acousticRecordingAttemptId++
        acousticComparisonPreview = null
        acousticMicrophoneRecording = null
        pendingAcousticCalibrationReference = preparedReference
        updateState {
            copy(
                acousticTestEnabled = true,
                acousticTestStatus = "Playing \"$reference\" from the reference field. Repeat it into the microphone to record calibration data.",
                acousticComparisonUsesMicrophone = true,
                acousticComparisonAudioReady = false,
                acousticGraphReferenceAudio = null,
                acousticGraphComparisonAudio = null,
            )
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            microphonePermissionPurpose = MicrophonePermissionPurpose.ACOUSTIC_CALIBRATION
            microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
        } else {
            playAcousticCalibrationReference(preparedReference)
        }
    }

    private fun calibrateAcousticCompensation(referenceWord: String, comparisonWord: String) {
        val reference = referenceWord.trim()
        val comparison = comparisonWord.trim()
        val referenceAudio = acousticReferencePreview?.audio
        val recording = acousticMicrophoneRecording
        if (reference.isBlank() || !reference.equals(comparison, ignoreCase = true)) {
            updateState {
                copy(
                    acousticTestEnabled = false,
                    acousticTestStatus = "Record the same reference word into the comparison field before calibrating.",
                )
            }
            return
        }
        if (referenceAudio == null || !uiState.acousticReferenceAudioReady ||
            recording == null || !uiState.acousticComparisonAudioReady ||
            !uiState.acousticComparisonUsesMicrophone
        ) {
            updateState {
                copy(
                    acousticTestEnabled = false,
                    acousticTestStatus = "Play and record the reference word first.",
                )
            }
            return
        }
        if (uiState.isActive) pausePractice()
        val language = uiState.currentAnswerRecognitionLanguage
        val voiceName = selectedAcousticVoice(language)
        val preparedReference = acousticReferencePreview
        if (preparedReference?.matches(reference, language, voiceName, textToSpeech?.defaultEngine) != true) {
            updateState {
                copy(
                    acousticTestEnabled = false,
                    acousticTestStatus = "Generate the reference with the current TTS voice before calibrating.",
                )
            }
            return
        }
        updateState {
            copy(
                acousticTestEnabled = true,
                acousticTestStatus = "Calculating correction data from the reference and microphone recording...",
                acousticGraphReferenceAudio = null,
                acousticGraphComparisonAudio = null,
            )
        }
        getAcousticVoiceMatcher().createCalibrationData(referenceAudio, recording) { result ->
            saveAcousticCompensation(result, preparedReference)
        }
    }

    private fun playAcousticCalibrationReference(reference: AcousticWordAudio) {
        getAcousticVoiceMatcher().playAudio(reference.audio) { result ->
            result.onSuccess {
                if (pendingAcousticCalibrationReference === reference) {
                    recordCalibrationAfterPlayback(reference)
                }
            }.onFailure { error ->
                if (pendingAcousticCalibrationReference === reference) {
                    pendingAcousticCalibrationReference = null
                    updateState {
                        copy(
                            acousticTestEnabled = false,
                            acousticTestStatus = "Could not play the calibration reference: ${error.message ?: "playback error"}.",
                        )
                    }
                }
            }
        }
    }

    private fun recordCalibrationAfterPlayback(reference: AcousticWordAudio) {
        if (pendingAcousticCalibrationReference !== reference) return
        val attemptId = ++acousticRecordingAttemptId
        updateState {
            copy(
                acousticTestEnabled = true,
                acousticTestStatus = "Reference played. Recording your repetition for the comparison field now...",
                acousticComparisonUsesMicrophone = true,
                acousticComparisonAudioReady = false,
            )
        }
        getAcousticVoiceMatcher().recordAudio(
            onReadyToRecord = {
                if (pendingAcousticCalibrationReference === reference &&
                    attemptId == acousticRecordingAttemptId
                ) {
                    updateState {
                        copy(acousticTestStatus = "Recording your repetition for up to 8 seconds. Speak now.")
                    }
                }
            },
        ) { result ->
            if (pendingAcousticCalibrationReference !== reference ||
                attemptId != acousticRecordingAttemptId
            ) {
                return@recordAudio
            }
            pendingAcousticCalibrationReference = null
            result.onSuccess { recording ->
                acousticMicrophoneRecording = recording
                updateState {
                    copy(
                        acousticComparisonUsesMicrophone = true,
                        acousticComparisonAudioReady = true,
                        acousticGraphReferenceAudio = reference.audio,
                        acousticGraphComparisonAudio = recording,
                        acousticTestEnabled = false,
                        acousticTestStatus = "Microphone recording is saved in the comparison field. Press Calibrate to create correction data.",
                    )
                }
            }.onFailure { error ->
                updateState {
                    copy(
                        acousticTestEnabled = false,
                        acousticComparisonAudioReady = false,
                        acousticTestStatus = "Could not record calibration data: ${error.message ?: "microphone error"}.",
                    )
                }
            }
        }
    }

    private fun clearAcousticCompensation() {
        val saved = getPreferences(MODE_PRIVATE).edit()
            .remove(ACOUSTIC_COMPENSATION_MFCC_KEY)
            .remove(ACOUSTIC_COMPENSATION_SPECTRUM_KEY)
            .remove(ACOUSTIC_COMPENSATION_LANGUAGE_KEY)
            .remove(ACOUSTIC_COMPENSATION_VOICE_KEY)
            .remove(ACOUSTIC_COMPENSATION_ENGINE_KEY)
            .remove(ACOUSTIC_COMPENSATION_WORD_KEY)
            .remove(ACOUSTIC_COMPENSATION_PROFILE_KEY)
            .commit()
        if (!saved) {
            updateState { copy(acousticTestStatus = "Could not clear saved acoustic compensation.") }
            return
        }
        updateState {
            copy(
                acousticCompensation = null,
                acousticTestStatus = "Acoustic compensation cleared.",
            )
        }
    }

    private fun selectedAcousticVoice(language: String): String? {
        val voiceCode = Locale.forLanguageTag(language).language.uppercase(Locale.US)
        return (uiState.selectedVoicesByLanguage[voiceCode]
            ?: if (voiceCode == "RU") uiState.selectedRussianVoice else uiState.selectedEnglishVoice
        ).takeIf { it.isNotBlank() }
    }

    private fun generateAcousticAudio(word: String, isComparisonWord: Boolean) {
        val trimmedWord = word.trim()
        if (trimmedWord.isBlank()) {
            updateState { copy(acousticTestStatus = "Enter a word before generating audio.") }
            return
        }
        acousticVoiceMatcher?.cancel()
        val generationId = if (isComparisonWord) {
            ++acousticComparisonGenerationId
        } else {
            ++acousticReferenceGenerationId
        }
        if (isComparisonWord) {
            acousticComparisonPreview = null
            acousticMicrophoneRecording = null
        } else {
            acousticReferencePreview = null
        }

        val language = uiState.currentAnswerRecognitionLanguage
        val voiceName = selectedAcousticVoice(language)
        updateState {
            copy(
                acousticTestEnabled = true,
                acousticTestStatus = "Generating ${if (isComparisonWord) "comparison" else "reference"} audio for \"$trimmedWord\"...",
                acousticComparisonUsesMicrophone = if (isComparisonWord) {
                    false
                } else {
                    acousticComparisonUsesMicrophone
                },
                acousticReferenceAudioReady = if (isComparisonWord) acousticReferenceAudioReady else false,
                acousticComparisonAudioReady = if (isComparisonWord) false else acousticComparisonAudioReady,
                acousticGraphReferenceAudio = null,
                acousticGraphComparisonAudio = null,
            )
        }

        getAcousticVoiceMatcher().synthesizeReference(trimmedWord, language, voiceName) { result ->
            result.onSuccess { audio ->
                val stillCurrent = if (isComparisonWord) {
                    generationId == acousticComparisonGenerationId
                } else {
                    generationId == acousticReferenceGenerationId
                }
                if (!stillCurrent) return@onSuccess
                val preview = AcousticWordAudio(
                    trimmedWord,
                    language,
                    voiceName?.takeIf { it.isNotBlank() },
                    textToSpeech?.defaultEngine,
                    audio,
                )
                if (isComparisonWord) acousticComparisonPreview = preview else acousticReferencePreview = preview
                updateState {
                    copy(
                        acousticTestEnabled = false,
                        acousticReferenceAudioReady = if (isComparisonWord) acousticReferenceAudioReady else true,
                        acousticComparisonAudioReady = if (isComparisonWord) true else acousticComparisonAudioReady,
                        acousticTestStatus = "${if (isComparisonWord) "Comparison" else "Reference"} audio is ready. Press Play to listen.",
                    )
                }
            }.onFailure { error ->
                val stillCurrent = if (isComparisonWord) {
                    generationId == acousticComparisonGenerationId
                } else {
                    generationId == acousticReferenceGenerationId
                }
                if (stillCurrent) updateState {
                    copy(
                        acousticTestEnabled = false,
                        acousticTestStatus = "Could not generate audio for \"$trimmedWord\": ${error.message ?: "TTS error"}.",
                    )
                }
            }
        }
    }

    private fun recordAcousticComparison(word: String) {
        if (uiState.isActive) pausePractice()
        val trimmedWord = word.trim().ifBlank { "comparison word" }
        acousticVoiceMatcher?.cancel()
        acousticComparisonGenerationId++
        acousticComparisonPreview = null
        acousticMicrophoneRecording = null
        val attemptId = ++acousticRecordingAttemptId
        pendingAcousticRecordingWord = trimmedWord
        updateState {
            copy(
                acousticComparisonUsesMicrophone = true,
                acousticComparisonAudioReady = false,
                acousticTestEnabled = true,
                acousticTestStatus = "Preparing to record \"$trimmedWord\"...",
                acousticGraphReferenceAudio = null,
                acousticGraphComparisonAudio = null,
            )
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            microphonePermissionPurpose = MicrophonePermissionPurpose.ACOUSTIC_RECORDING
            microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
        } else {
            runAcousticRecording(trimmedWord, attemptId)
        }
    }

    private fun runAcousticRecording(word: String, permissionAttemptId: Long? = null) {
        val attemptId = permissionAttemptId ?: acousticRecordingAttemptId
        if (attemptId != acousticRecordingAttemptId) return
        pendingAcousticRecordingWord = null
        getAcousticVoiceMatcher().recordAudio(
            onReadyToRecord = {
                updateState { copy(acousticTestStatus = "Speak \"$word\" now. Recording listens for up to 8 seconds.") }
            },
        ) { result ->
            if (attemptId != acousticRecordingAttemptId) return@recordAudio
            result.onSuccess { audio ->
                acousticMicrophoneRecording = audio
                updateState {
                    copy(
                        acousticTestEnabled = false,
                        acousticComparisonUsesMicrophone = true,
                        acousticComparisonAudioReady = true,
                        acousticTestStatus = "Recording for \"$word\" is ready. Press Play recording to check it.",
                    )
                }
            }.onFailure { error ->
                pendingAcousticCalibrationReference = null
                updateState {
                    copy(
                        acousticTestEnabled = false,
                        acousticComparisonAudioReady = false,
                        acousticTestStatus = "Could not record audio: ${error.message ?: "microphone error"}.",
                    )
                }
            }
        }
    }

    private fun saveAcousticCompensation(
        result: Result<AcousticVoiceMatcher.CalibrationData>,
        reference: AcousticWordAudio,
    ) {
        result.onSuccess { comparison ->
            val audioComparison = comparison.comparison.comparisons.single()
            val compensation = AcousticCompensation(
                mfccDistance = audioComparison.distance,
                spectrumDistance = audioComparison.normalizedSpectrogramDistance,
                calibrationProfile = comparison.profile,
                language = reference.language,
                voiceName = reference.voiceName,
                engineName = reference.engineName,
                word = reference.word,
            )
            val saved = getPreferences(MODE_PRIVATE).edit()
                .putFloat(ACOUSTIC_COMPENSATION_MFCC_KEY, compensation.mfccDistance.toFloat())
                .putFloat(ACOUSTIC_COMPENSATION_SPECTRUM_KEY, compensation.spectrumDistance.toFloat())
                .putString(ACOUSTIC_COMPENSATION_LANGUAGE_KEY, compensation.language)
                .putString(ACOUSTIC_COMPENSATION_VOICE_KEY, compensation.voiceName.orEmpty())
                .putString(ACOUSTIC_COMPENSATION_ENGINE_KEY, compensation.engineName.orEmpty())
                .putString(ACOUSTIC_COMPENSATION_WORD_KEY, compensation.word)
                .putString(ACOUSTIC_COMPENSATION_PROFILE_KEY, compensation.calibrationProfile.serialize())
                .commit()
            if (!saved) {
                updateState {
                    copy(
                        acousticTestEnabled = false,
                        acousticTestStatus = "Could not save acoustic compensation.",
                    )
                }
                return@onSuccess
            }
            updateState {
                copy(
                    acousticTestEnabled = false,
                    acousticCompensation = compensation,
                    acousticGraphReferenceAudio = audioComparison.referenceAudio,
                    acousticGraphComparisonAudio = audioComparison.comparisonAudio,
                    acousticTestStatus = "Correction data calculated and saved for \"${compensation.word}\". " +
                        "MFCC-DTW difference ${"%.1f".format(Locale.US, AcousticMatcher.errorScore(compensation.mfccDistance))}; " +
                        "spectral difference ${"%.1f".format(Locale.US, AcousticMatcher.errorScore(compensation.spectrumDistance))}. " +
                        "The saved profile will correct microphone recordings in comparison and practice.",
                )
            }
        }.onFailure { error ->
            updateState {
                copy(
                    acousticTestEnabled = false,
                    acousticTestStatus = "Could not calculate acoustic compensation: ${error.message ?: "audio error"}.",
                )
            }
        }
    }

    private fun matchingAcousticCompensation(
        language: String,
        voiceName: String?,
        engineName: String? = textToSpeech?.defaultEngine,
    ): AcousticCompensation? =
        uiState.acousticCompensation?.takeIf {
            it.language == language && it.voiceName == voiceName &&
                it.engineName == engineName
        }

    private fun playPreparedAcousticAudio(word: String, isComparisonWord: Boolean) {
        val trimmedWord = word.trim()
        if (isComparisonWord && uiState.acousticComparisonUsesMicrophone) {
            val recording = acousticMicrophoneRecording
            if (recording != null) {
                playAcousticAudio(recording, "microphone recording")
            } else {
                updateState { copy(acousticTestStatus = "Record the comparison audio first.") }
            }
            return
        }
        val language = uiState.currentAnswerRecognitionLanguage
        val voiceName = selectedAcousticVoice(language)
        val prepared = if (isComparisonWord) acousticComparisonPreview else acousticReferencePreview
        if (prepared?.matches(trimmedWord, language, voiceName?.takeIf { it.isNotBlank() }, textToSpeech?.defaultEngine) != true) {
            updateState { copy(acousticTestStatus = "Generate the audio before playing it.") }
            return
        }
        playAcousticAudio(prepared.audio, trimmedWord)
    }

    private fun playAcousticAudio(audio: PcmAudio, label: String) {
        updateState { copy(acousticTestStatus = "Playing saved audio for \"$label\"...") }
        getAcousticVoiceMatcher().playAudio(audio) { result ->
            result.onFailure { error ->
                updateState {
                    copy(acousticTestStatus = "Could not play saved audio: ${error.message ?: "playback error"}.")
                }
            }
        }
    }

    private fun runAcousticComparison(
        referenceWord: String,
        comparisonWord: String,
        applyCalibration: Boolean,
    ) {
        val normalizedReference = referenceWord.trim()
        val normalizedComparison = comparisonWord.trim()
        val preparedReference = acousticReferencePreview
        val referenceAudio = preparedReference?.audio
        if (referenceAudio == null) {
            updateState { copy(acousticTestStatus = "Prepare the reference audio first.") }
            return
        }

        val microphoneComparison = uiState.acousticComparisonUsesMicrophone
        val comparisonAudio = if (microphoneComparison) {
            acousticMicrophoneRecording
        } else {
            acousticComparisonPreview?.audio
        }
        if (comparisonAudio == null) {
            updateState {
                copy(
                    acousticTestStatus = if (microphoneComparison) {
                        "Record the comparison audio first."
                    } else {
                        "Prepare the comparison audio first."
                    },
                )
            }
            return
        }

        if (applyCalibration && !microphoneComparison) {
            updateState {
                copy(acousticTestStatus = "Correction applies only to microphone recordings.")
            }
            return
        }
        val calibrationProfile = if (applyCalibration) {
            preparedReference?.let {
                matchingAcousticCompensation(it.language, it.voiceName, it.engineName)
            }?.calibrationProfile
        } else {
            null
        }
        if (applyCalibration && calibrationProfile == null) {
            updateState {
                copy(
                    acousticTestStatus = "No matching correction profile is available for this reference. " +
                        "Calibrate again with the current reference voice and TTS engine.",
                )
            }
            return
        }

        updateState {
            copy(
                acousticTestEnabled = true,
                acousticTestStatus = "Comparing the prepared audio...",
                acousticGraphReferenceAudio = null,
                acousticGraphComparisonAudio = null,
            )
        }
        getAcousticVoiceMatcher().compareSamples(
            referenceAudio,
            comparisonAudio,
            calibrationProfile,
        ) { result ->
            completeAcousticComparison(
                result,
                normalizedReference,
                normalizedComparison,
                microphoneComparison,
                calibrationProfile,
                applyCalibration,
            )
        }
    }

    private fun saveAcousticTolerance(tolerance: Int) {
        val bounded = tolerance.coerceIn(0, 10)
        getPreferences(MODE_PRIVATE).edit().putInt(ACOUSTIC_TOLERANCE_KEY, bounded).apply()
        updateState { copy(acousticTolerance = bounded) }
    }

    private fun completeAcousticComparison(
        result: Result<AcousticVoiceMatcher.Result>,
        referenceWord: String,
        comparisonWord: String,
        microphoneComparison: Boolean,
        calibrationProfile: AcousticCalibrationProfile?,
        applyCalibration: Boolean,
    ) {
        result.onSuccess { comparison ->
            val audioComparison = comparison.comparisons.single()
            acousticMicrophoneRecording = audioComparison.comparisonAudio.takeIf { microphoneComparison }
            val referenceLabel = referenceWord.ifBlank { "reference audio" }
            val comparisonLabel = comparisonWord.ifBlank { "comparison audio" }
            val distance = audioComparison.distance
            val errorScore = AcousticMatcher.errorScore(distance)
            val tolerance = uiState.acousticTolerance
            val normalizedSpectrumScore =
                AcousticMatcher.errorScore(audioComparison.normalizedSpectrogramDistance)
            val normalizedSpectrumMatched = AcousticMatcher.isMatch(
                audioComparison.normalizedSpectrogramDistance,
                tolerance,
            )
            val matched = AcousticMatcher.isMatch(distance, tolerance)
            val calibrationStatus = when {
                calibrationProfile != null -> "applied"
                microphoneComparison && applyCalibration -> "unavailable"
                else -> "not applied"
            }
            val scores = "MFCC-DTW ${"%.3f".format(Locale.US, errorScore)} " +
                "(${if (matched) "match" else "difference"}); normalized spectrum " +
                "${"%.3f".format(Locale.US, normalizedSpectrumScore)} " +
                "(${if (normalizedSpectrumMatched) "match" else "difference"}); " +
                "calibration $calibrationStatus; " +
                "tolerance $tolerance."
            updateState {
                copy(
                    acousticTestEnabled = false,
                    acousticComparisonAudioReady = true,
                    acousticGraphReferenceAudio = audioComparison.referenceAudio,
                    acousticGraphComparisonAudio = audioComparison.comparisonAudio,
                    acousticTestStatus = if (microphoneComparison) {
                        "${if (matched) "Acoustic match." else "Acoustic difference."} " +
                            "Recording vs \"$referenceLabel\". $scores"
                    } else {
                        "${if (matched) "TTS audio match." else "TTS audio difference."} " +
                            "\"$referenceLabel\" vs \"$comparisonLabel\". $scores"
                    },
                )
            }
        }.onFailure { error ->
            updateState {
                copy(
                    acousticTestEnabled = false,
                    acousticTestStatus = "Sound comparison failed: ${error.message ?: "audio error"}.",
                )
            }
        }
    }

    private fun saveRecognitionCompleteSilence(halfSeconds: Int) {
        val bounded = halfSeconds.coerceIn(0, MAX_RECOGNITION_COMPLETE_SILENCE_HALF_SECONDS)
        getPreferences(MODE_PRIVATE).edit()
            .putInt(RECOGNITION_COMPLETE_SILENCE_KEY, bounded)
            .apply()
        updateState { copy(recognitionCompleteSilenceHalfSeconds = bounded) }
    }

    private fun requestSpeechCalibration(expectedPhrase: String) {
        val phrase = expectedPhrase.trim()
        if (phrase.isBlank()) {
            updateState { copy(speechCalibrationStatus = "Enter a phrase to test recognition.") }
            return
        }
        if (uiState.isActive || uiState.speechCalibrationRunning) {
            updateState { copy(speechCalibrationStatus = "Pause practice before starting calibration.") }
            return
        }
        val language = uiState.currentAnswerRecognitionLanguage
        offlineRecognitionBlockReason(language)?.let { reason ->
            updateState { copy(speechCalibrationStatus = reason) }
            return
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            pendingSpeechCalibrationPhrase = phrase
            microphonePermissionPurpose = MicrophonePermissionPurpose.RECOGNITION_CALIBRATION
            microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        runSpeechCalibration(phrase)
    }

    private fun runSpeechCalibration(expectedPhrase: String) {
        if (uiState.isActive || uiState.speechCalibrationRunning) return
        val language = uiState.currentAnswerRecognitionLanguage
        val offline = uiState.offlineRecognitionEnabled
        val recognizerAvailable = if (offline) {
            isOnDeviceRecognizerAvailable()
        } else {
            SpeechRecognizer.isRecognitionAvailable(this)
        }
        if (!recognizerAvailable) {
            updateState {
                copy(
                    speechCalibrationStatus = if (offline) {
                        "On-device speech recognition is unavailable. Turn off Offline recognition or install an on-device recognition service."
                    } else {
                        "Speech recognition is unavailable. Install or enable a speech recognition service in Android settings."
                    },
                )
            }
            return
        }
        if (!startPracticeService()) {
            updateState {
                copy(speechCalibrationStatus = "Could not start the microphone foreground service; see the practice status for details.")
            }
            return
        }
        speechCalibrationOwnsService = true
        val attemptId = ++speechCalibrationAttemptId
        val rmsValues = mutableListOf<Float>()
        var speechDetected = false
        updateState {
            copy(
                speechCalibrationRunning = true,
                speechCalibrationStatus = "Starting calibration for $language (${if (offline) "offline" else "online"} recognition)...",
            )
        }
        try {
            calibrationRecognizer = if (offline) {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
            } else {
                SpeechRecognizer.createSpeechRecognizer(this)
            }
            calibrationRecognizer?.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    if (speechCalibrationAttemptId != attemptId) return
                    updateState {
                        copy(speechCalibrationStatus = "Speak the phrase now: \"$expectedPhrase\"")
                    }
                }

                override fun onBeginningOfSpeech() {
                    if (speechCalibrationAttemptId != attemptId) return
                    speechDetected = true
                    updateState { copy(speechCalibrationStatus = "Speech detected. Recognizing...") }
                }

                override fun onRmsChanged(rmsdB: Float) {
                    if (speechCalibrationAttemptId == attemptId && speechDetected &&
                        rmsValues.size < MAX_CALIBRATION_RMS_SAMPLES
                    ) {
                        rmsValues += rmsdB
                    }
                }

                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() {
                    if (speechCalibrationAttemptId == attemptId) {
                        updateState { copy(speechCalibrationStatus = "Processing calibration result...") }
                    }
                }

                override fun onError(error: Int) {
                    if (speechCalibrationAttemptId != attemptId) return
                    val message = if (error == SpeechRecognizer.ERROR_NO_MATCH) {
                        "No speech was recognized. Check microphone placement and try again."
                    } else {
                        "Speech calibration failed: ${recognitionSupportErrorName(error)} (Android error $error)."
                    }
                    finishSpeechCalibration(attemptId, message)
                }

                override fun onResults(results: Bundle?) {
                    if (speechCalibrationAttemptId != attemptId) return
                    val alternatives = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        .orEmpty()
                        .filter(String::isNotBlank)
                    val recognized = alternatives.firstOrNull {
                        speechCalibrationMatches(expectedPhrase, it)
                    } ?: alternatives.firstOrNull().orEmpty()
                    val report = SpeechCalibrationReport(
                        language = language,
                        offline = offline,
                        expectedText = expectedPhrase,
                        recognizedText = recognized,
                        matched = speechDetected && alternatives.any {
                            speechCalibrationMatches(expectedPhrase, it)
                        },
                        metrics = speechCalibrationMetrics(rmsValues),
                        completedAtMillis = System.currentTimeMillis(),
                    )
                    val saved = saveSpeechCalibrationReport(report)
                    val status = when {
                        !saved -> "Calibration completed, but its result could not be saved."
                        report.matched -> "Calibration passed: the phrase was recognized."
                        recognized.isBlank() -> "Calibration completed, but no phrase was returned."
                        else -> "Calibration completed: the recognized phrase differs from the expected phrase."
                    }
                    updateState { copy(savedSpeechCalibration = report) }
                    finishSpeechCalibration(attemptId, status)
                }

                override fun onPartialResults(partialResults: Bundle?) = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
                override fun onSegmentResults(segmentResults: Bundle) = Unit
                override fun onEndOfSegmentedSession() = Unit
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                val completeSilenceMillis =
                    recognitionCompleteSilenceMillis(uiState.recognitionCompleteSilenceHalfSeconds)
                putExtra(
                    RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS,
                    completeSilenceMillis,
                )
                putExtra(
                    RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS,
                    completeSilenceMillis,
                )
            }
            val timeout = Runnable {
                finishSpeechCalibration(
                    attemptId,
                    "Speech calibration timed out. Check the recognition service and try again.",
                )
            }
            speechCalibrationTimeout = timeout
            mainHandler.postDelayed(timeout, SPEECH_CALIBRATION_TIMEOUT_MILLIS)
            calibrationRecognizer?.startListening(intent)
                ?: error("Could not create a speech recognizer.")
        } catch (error: RuntimeException) {
            finishSpeechCalibration(
                attemptId,
                "Could not start speech calibration: ${error.message ?: "recognition service error"}.",
            )
        }
    }

    private fun saveSpeechCalibrationReport(report: SpeechCalibrationReport): Boolean {
        val editor = getPreferences(MODE_PRIVATE).edit()
            .putString(SPEECH_CALIBRATION_LANGUAGE_KEY, report.language)
            .putBoolean(SPEECH_CALIBRATION_OFFLINE_KEY, report.offline)
            .putString(SPEECH_CALIBRATION_EXPECTED_KEY, report.expectedText)
            .putString(SPEECH_CALIBRATION_RECOGNIZED_KEY, report.recognizedText)
            .putBoolean(SPEECH_CALIBRATION_MATCHED_KEY, report.matched)
            .putLong(SPEECH_CALIBRATION_TIMESTAMP_KEY, report.completedAtMillis)
        report.metrics.averageRmsDb?.let { editor.putFloat(SPEECH_CALIBRATION_AVERAGE_RMS_KEY, it) }
            ?: editor.remove(SPEECH_CALIBRATION_AVERAGE_RMS_KEY)
        report.metrics.peakRmsDb?.let { editor.putFloat(SPEECH_CALIBRATION_PEAK_RMS_KEY, it) }
            ?: editor.remove(SPEECH_CALIBRATION_PEAK_RMS_KEY)
        return editor.commit()
    }

    private fun clearSpeechCalibration() {
        val saved = getPreferences(MODE_PRIVATE).edit()
            .remove(SPEECH_CALIBRATION_LANGUAGE_KEY)
            .remove(SPEECH_CALIBRATION_OFFLINE_KEY)
            .remove(SPEECH_CALIBRATION_EXPECTED_KEY)
            .remove(SPEECH_CALIBRATION_RECOGNIZED_KEY)
            .remove(SPEECH_CALIBRATION_MATCHED_KEY)
            .remove(SPEECH_CALIBRATION_TIMESTAMP_KEY)
            .remove(SPEECH_CALIBRATION_AVERAGE_RMS_KEY)
            .remove(SPEECH_CALIBRATION_PEAK_RMS_KEY)
            .commit()
        if (!saved) {
            updateState { copy(speechCalibrationStatus = "Could not clear the saved calibration result.") }
            return
        }
        updateState {
            copy(
                savedSpeechCalibration = null,
                speechCalibrationStatus = "Saved calibration result cleared.",
            )
        }
    }

    private fun cancelSpeechCalibration() {
        val attemptId = speechCalibrationAttemptId
        if (uiState.speechCalibrationRunning) {
            finishSpeechCalibration(attemptId, "Speech calibration cancelled.")
        }
    }

    private fun finishSpeechCalibration(attemptId: Long, status: String) {
        if (speechCalibrationAttemptId != attemptId) return
        speechCalibrationAttemptId++
        speechCalibrationTimeout?.let(mainHandler::removeCallbacks)
        speechCalibrationTimeout = null
        calibrationRecognizer?.destroy()
        calibrationRecognizer = null
        if (speechCalibrationOwnsService) {
            stopPracticeService()
            speechCalibrationOwnsService = false
        }
        updateState {
            copy(
                speechCalibrationRunning = false,
                speechCalibrationStatus = status,
            )
        }
    }

    private fun isOnDeviceRecognizerAvailable(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(this)

    private fun offlineRecognitionStatus(
        language: String,
        installedLanguages: Set<String>,
        supportChecked: Boolean,
        supportCheckFailed: Boolean,
        sdkInt: Int,
        recognizerAvailable: Boolean,
    ): String = when {
        sdkInt < Build.VERSION_CODES.TIRAMISU ->
            "Checking installed offline languages requires Android 13 or later."
        !recognizerAvailable ->
            "On-device speech recognition is unavailable on this device."
        supportCheckFailed ->
            "Could not verify installed offline languages. Check the Android speech service."
        !supportChecked ->
            "Checking installed on-device languages..."
        isOnDeviceLanguageAvailable(language, installedLanguages) ->
            "Offline recognition is ready for $language."
        else ->
            "No offline speech pack for $language is installed. Download it in Android language or speech settings."
    }

    private fun saveOfflineRecognition(enabled: Boolean) {
        getPreferences(MODE_PRIVATE).edit()
            .putBoolean(OFFLINE_RECOGNITION_KEY, enabled)
            .apply()
        if (uiState.isActive) stopPractice()
        updateState {
            copy(
                offlineRecognitionEnabled = enabled,
                installedOnDeviceLanguages = if (enabled) emptySet() else installedOnDeviceLanguages,
                recognitionSupportChecked = if (enabled) false else recognitionSupportChecked,
                recognitionSupportCheckFailed = false,
                offlineRecognitionStatus = offlineRecognitionStatus(
                    language = selectedRecognitionLanguage,
                    installedLanguages = if (enabled) emptySet() else installedOnDeviceLanguages,
                    supportChecked = if (enabled) false else recognitionSupportChecked,
                    supportCheckFailed = false,
                    sdkInt = Build.VERSION.SDK_INT,
                    recognizerAvailable = isOnDeviceRecognizerAvailable(),
                ),
            )
        }
        if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ensureSpeechRecognizer()) {
                loadRecognitionLanguages()
            } else {
                setRecognitionLanguages(
                    COMMON_ENGLISH_RECOGNITION_LANGUAGES,
                    emptySet(),
                    supportChecked = true,
                    supportCheckFailed = true,
                )
            }
        }
    }

    private fun saveSegmentedRecognition(enabled: Boolean) {
        getPreferences(MODE_PRIVATE).edit().putBoolean(SEGMENTED_RECOGNITION_KEY, enabled).apply()
        if (uiState.isActive) stopPractice()
        updateState { copy(segmentedRecognitionEnabled = enabled) }
    }

    private fun loadSavedMistakeRepetitions() {
        val preferences = getPreferences(MODE_PRIVATE)
        val hasSavedValue = preferences.contains(WORK_ON_MISTAKES_REPETITIONS_KEY)
        val saved = preferences.getInt(
            WORK_ON_MISTAKES_REPETITIONS_KEY,
            DEFAULT_MISTAKE_REPETITIONS,
        )
            .coerceIn(0, MAX_ERROR_INCREMENT)
        Log.i(
            "PracticeSettings",
            "Loaded work-on-mistakes multiplier=$saved, savedPreferencePresent=$hasSavedValue",
        )
        uiState = uiState.copy(workOnMistakeRepetitions = saved)
    }

    private fun saveMistakeRepetitions(value: Int) {
        val bounded = value.coerceIn(0, MAX_ERROR_INCREMENT)
        val preferences = getPreferences(MODE_PRIVATE)
        if (preferences.getInt(WORK_ON_MISTAKES_REPETITIONS_KEY, Int.MIN_VALUE) != bounded) {
            val saved = preferences.edit().putInt(WORK_ON_MISTAKES_REPETITIONS_KEY, bounded).commit()
            if (!saved) {
                Log.e("PracticeSettings", "Could not persist work-on-mistakes multiplier=$bounded.")
            }
        }
        if (bounded == 0) lastCompletedSessionId = null
        updateState {
            copy(
                workOnMistakeRepetitions = bounded,
                workOnMistakesAvailable = if (bounded == 0) false else workOnMistakesAvailable,
            )
        }
    }

    private fun loadSavedMistakeThreshold() {
        val saved = getPreferences(MODE_PRIVATE)
            .getInt(WORK_ON_MISTAKES_THRESHOLD_KEY, DEFAULT_MISTAKE_QUESTION_THRESHOLD)
            .coerceIn(0, MAX_MISTAKE_QUESTION_THRESHOLD)
        uiState = uiState.copy(workOnMistakeThreshold = saved)
    }

    private fun saveMistakeThreshold(value: Int) {
        val bounded = value.coerceIn(0, MAX_MISTAKE_QUESTION_THRESHOLD)
        getPreferences(MODE_PRIVATE).edit().putInt(WORK_ON_MISTAKES_THRESHOLD_KEY, bounded).apply()
        updateState { copy(workOnMistakeThreshold = bounded) }
    }

    private fun loadRecognitionLanguages(retryTransientFailure: Boolean = true) {
        val recognizer = speechRecognizer ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val checkId = ++recognitionSupportCheckId
            val checkStartedAtMs = android.os.SystemClock.elapsedRealtime()
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 20)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            }
            try {
                logStartupPhase(
                    "recognition_support_request onDevice=$speechRecognizerIsOnDevice retry=$retryTransientFailure",
                )
                recognizer.checkRecognitionSupport(
                    intent,
                    ContextCompat.getMainExecutor(this),
                    object : RecognitionSupportCallback {
                        override fun onSupportResult(recognitionSupport: RecognitionSupport) {
                            if (checkId != recognitionSupportCheckId) return
                            logStartupPhase(
                                "recognition_support_result " +
                                    "durationMs=${android.os.SystemClock.elapsedRealtime() - checkStartedAtMs} " +
                                    "installedOnDevice=${recognitionSupport.installedOnDeviceLanguages.size} " +
                                    "supportedOnDevice=${recognitionSupport.supportedOnDeviceLanguages.size}",
                            )
                            finishRecognitionSupportCheck()
                            val onDeviceLanguages =
                                recognitionSupport.installedOnDeviceLanguages
                                    .distinct()
                            val languages = (
                                recognitionSupport.onlineLanguages +
                                    onDeviceLanguages +
                                    recognitionSupport.supportedOnDeviceLanguages
                                ).distinct()
                            if (languages.isEmpty()) {
                                loadRecognitionLanguagesFromBroadcast(supportChecked = true)
                            } else {
                                setRecognitionLanguages(languages, onDeviceLanguages.toSet(), supportChecked = true)
                            }
                        }

                        override fun onError(error: Int) {
                            if (checkId != recognitionSupportCheckId) return
                            logStartupPhase(
                                "recognition_support_error " +
                                    "durationMs=${android.os.SystemClock.elapsedRealtime() - checkStartedAtMs} " +
                                    "error=${recognitionSupportErrorName(error)} code=$error",
                            )
                            finishRecognitionSupportCheck()
                            Log.e(
                                "SpeechRecognition",
                                "checkRecognitionSupport failed: ${recognitionSupportErrorName(error)} ($error), " +
                                    "onDevice=$speechRecognizerIsOnDevice",
                            )
                            if (retryTransientFailure && isTransientRecognitionSupportError(error)) {
                                loadRecognitionLanguages(retryTransientFailure = false)
                                return
                            }
                            setRecognitionLanguages(
                                COMMON_RECOGNITION_LANGUAGES,
                                emptySet(),
                                supportChecked = true,
                                supportCheckFailed = true,
                            )
                            updateState {
                                copy(
                                    offlineRecognitionStatus =
                                        "Could not verify installed offline languages: " +
                                            "${recognitionSupportErrorName(error)} ($error).",
                                )
                            }
                        }
                    },
                )
            } catch (error: UnsupportedOperationException) {
                Log.e("SpeechRecognition", "checkRecognitionSupport is unsupported by the speech service.", error)
                finishRecognitionSupportCheck()
                setRecognitionLanguages(
                    COMMON_RECOGNITION_LANGUAGES,
                    emptySet(),
                    supportChecked = true,
                    supportCheckFailed = true,
                )
            } catch (error: RuntimeException) {
                Log.e("SpeechRecognition", "Could not request recognition support.", error)
                finishRecognitionSupportCheck()
                setRecognitionLanguages(
                    COMMON_RECOGNITION_LANGUAGES,
                    emptySet(),
                    supportChecked = true,
                    supportCheckFailed = true,
                )
            }
        } else {
            loadRecognitionLanguagesFromBroadcast(supportChecked = true)
        }
    }

    private fun finishRecognitionSupportCheck() {
        recognitionSupportCheckId++
    }

    private fun loadRecognitionLanguagesFromBroadcast(
        supportChecked: Boolean = false,
        supportCheckFailed: Boolean = false,
    ) {
        val requestStartedAtMs = android.os.SystemClock.elapsedRealtime()
        logStartupPhase("recognition_languages_broadcast_request")
        val request = Intent(RecognizerIntent.ACTION_GET_LANGUAGE_DETAILS)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                val languages = getResultExtras(true)
                    ?.getStringArrayList(RecognizerIntent.EXTRA_SUPPORTED_LANGUAGES)
                    .orEmpty()
                    .distinct()
                logStartupPhase(
                    "recognition_languages_broadcast_result " +
                        "durationMs=${android.os.SystemClock.elapsedRealtime() - requestStartedAtMs} " +
                        "languages=${languages.size}",
                )
                setRecognitionLanguages(languages, emptySet(), supportChecked, supportCheckFailed)
            }
        }
        try {
            sendOrderedBroadcast(
                request,
                null,
                receiver,
                mainHandler,
                Activity.RESULT_OK,
                null,
                null,
            )
        } catch (_: RuntimeException) {
            setRecognitionLanguages(emptyList(), emptySet(), supportChecked, supportCheckFailed)
        }
    }

    private fun setRecognitionLanguages(
        languages: List<String>,
        installedOnDeviceLanguages: Set<String> = emptySet(),
        supportChecked: Boolean = false,
        supportCheckFailed: Boolean = false,
    ) {
        val preferences = getPreferences(MODE_PRIVATE)
        val savedLanguages = listOfNotNull(
            preferences.getString(RECOGNITION_LANGUAGE_KEY, DEFAULT_RECOGNITION_LANGUAGE),
            preferences.getString(PRIMARY_RECOGNITION_LANGUAGE_KEY, DEFAULT_PRIMARY_RECOGNITION_LANGUAGE),
        )
        val availableLanguages = (
            COMMON_RECOGNITION_LANGUAGES +
                languages +
                savedLanguages
            ).distinct()
        val languageCode = uiState.studyLanguageCode
        val savedStudyLanguage = preferences.getString(
            studyRecognitionPreferenceKey(languageCode),
            null,
        ) ?: if (languageCode == "EN") {
            preferences.getString(RECOGNITION_LANGUAGE_KEY, DEFAULT_RECOGNITION_LANGUAGE)
        } else {
            null
        }
        val languageOptions = recognitionLanguagesFor(languageCode, availableLanguages)
        val selectedLanguage = savedStudyLanguage?.takeIf { it in languageOptions }
            ?: defaultRecognitionLanguage(languageCode).takeIf { it in languageOptions }
            ?: availableLanguages.first()
        val savedPrimaryLanguage = preferences.getString(
            PRIMARY_RECOGNITION_LANGUAGE_KEY,
            DEFAULT_PRIMARY_RECOGNITION_LANGUAGE,
        )
        val primaryOptions = recognitionLanguagesFor("RU", availableLanguages)
        updateState {
            copy(
                recognitionLanguages = availableLanguages,
                selectedRecognitionLanguage = selectedLanguage,
                selectedPrimaryRecognitionLanguage = savedPrimaryLanguage
                    ?.takeIf { it in primaryOptions }
                    ?: DEFAULT_PRIMARY_RECOGNITION_LANGUAGE,
                installedOnDeviceLanguages = installedOnDeviceLanguages,
                recognitionSupportChecked = supportChecked,
                recognitionSupportCheckFailed = supportCheckFailed,
                offlineRecognitionStatus = offlineRecognitionStatus(
                    language = selectedLanguage,
                    installedLanguages = installedOnDeviceLanguages,
                    supportChecked = supportChecked,
                    supportCheckFailed = supportCheckFailed,
                    sdkInt = Build.VERSION.SDK_INT,
                    recognizerAvailable = isOnDeviceRecognizerAvailable(),
                ),
                recognitionLanguageStatus = if (languages.isEmpty()) {
                    "Choose a locale supported by the Android recognition service and installed speech packs."
                } else {
                    "Recognition locales depend on the Android recognition service."
                },
            )
        }
        if (uiState.isActive && uiState.offlineRecognitionEnabled) {
            offlineRecognitionBlockReason(uiState.currentAnswerRecognitionLanguage)?.let { reason ->
                updateState { copy(recognitionStatus = reason) }
            } ?: startListening(uiState.currentAnswerRecognitionLanguage)
        }
    }

    private fun savePrimaryRecognitionLanguage(language: String) {
        if (language !in recognitionLanguagesFor("RU", uiState.recognitionLanguages)) return
        getPreferences(MODE_PRIVATE).edit()
            .putString(PRIMARY_RECOGNITION_LANGUAGE_KEY, language)
            .apply()
        updateState { copy(selectedPrimaryRecognitionLanguage = language) }
        if (uiState.isActive && uiState.currentAnswerRecognitionLanguage == language) {
            cancelRecognition()
            startListening(language)
        }
    }

    private fun saveStudyRecognitionLanguage(languageCode: String, language: String) {
        if (language !in recognitionLanguagesFor(languageCode, uiState.recognitionLanguages)) return
        getPreferences(MODE_PRIVATE).edit()
            .putString(studyRecognitionPreferenceKey(languageCode), language)
            .apply()
        updateState {
            copy(selectedStudyRecognitionLanguages = selectedStudyRecognitionLanguages +
                (languageCode.uppercase(Locale.US) to language))
        }
        if (languageCode != uiState.studyLanguageCode) return
        updateState {
            copy(
                selectedRecognitionLanguage = language,
                offlineRecognitionStatus = offlineRecognitionStatus(
                    language = language,
                    installedLanguages = installedOnDeviceLanguages,
                    supportChecked = recognitionSupportChecked,
                    supportCheckFailed = recognitionSupportCheckFailed,
                    sdkInt = Build.VERSION.SDK_INT,
                    recognizerAvailable = isOnDeviceRecognizerAvailable(),
                ),
            )
        }
        if (uiState.isActive && uiState.currentAnswerRecognitionLanguage == language) {
            cancelRecognition()
            startListening(language)
        }
    }

    private fun toggleDictionaryDirection(assetPath: String) {
        val reversed = uiState.directionReversedByAssetPath[assetPath] != true
        getPreferences(MODE_PRIVATE).edit()
            .putBoolean(directionPreferenceKey(assetPath), reversed)
            .apply()
        updateState {
            copy(directionReversedByAssetPath = directionReversedByAssetPath + (assetPath to reversed))
        }
    }

    private fun loadAssetDictionaries(onProgress: (Float) -> Unit) {
        onProgress(0.02f)
        val loaded = loadAssetDictionariesFromAssets(uiState.recognitionLanguages, onProgress)
        onProgress(0.94f)
        practiceDatabase.createIndexesAfterDictionaryImport()
        onProgress(1f)
        updateState {
            copy(
                assetHierarchy = loaded.hierarchy,
                selectedStudyRecognitionLanguages = loaded.studyRecognitionLanguages,
                directionReversedByAssetPath = loaded.directions,
                selectedQuestionCount = loaded.selectedQuestionCount,
                loadStatus = loaded.loadStatus,
                dictionariesReady = true,
            )
        }
    }

    private fun loadAssetDictionariesFromAssets(
        recognitionLanguages: List<String>,
        onProgress: (Float) -> Unit,
    ): LoadedAssetDictionaries = synchronized(dictionaryAssetImportLock) {
        loadAssetDictionariesFromAssetsLocked(recognitionLanguages, onProgress)
    }

    private fun loadAssetDictionariesFromAssetsLocked(
        recognitionLanguages: List<String>,
        onProgress: (Float) -> Unit,
    ): LoadedAssetDictionaries {
        val preferences = getPreferences(MODE_PRIVATE)
        val startTime = android.os.SystemClock.elapsedRealtime()
        val storedSelection = preferences.getStringSet(SELECTED_ASSET_PATHS_KEY, null)?.toSet()
        onProgress(0.08f)
        val fileTree = buildAssetHierarchyTree(assets)
        val dictionaryFiles = allAssetFiles(fileTree).filter { isDictionaryAsset(it.name) }
        check(dictionaryFiles.isNotEmpty()) {
            "No dictionary assets found under app/src/main/assets/dictionary."
        }
        onProgress(0.2f)
        Log.d("SpeechVG_Assets", "Assets tree: ${dictionaryFiles.map { it.assetPath }}")

        val initialSelection = storedSelection?.let { restrictSelectionToOneLanguage(it) }
            ?: defaultAssetSelection()
        val hierarchy = practiceDatabase.syncHierarchyTree(
            applyAssetSelection(fileTree, initialSelection),
        )
        onProgress(0.35f)
        val studyRecognitionLanguages = dictionaryLanguageFolders(hierarchy).associate { folder ->
            val languageCode = folder.name.uppercase(Locale.US)
            languageCode to (
                preferences.getString(studyRecognitionPreferenceKey(languageCode), null)
                    ?.takeIf { it in recognitionLanguagesFor(languageCode, recognitionLanguages) }
                    ?: defaultRecognitionLanguage(languageCode)
                )
        }
        val directions = allAssetFiles(hierarchy).associate { file ->
            file.assetPath to preferences.getBoolean(directionPreferenceKey(file.assetPath), false)
        }
        val hierarchyDictionaryFiles = allAssetFiles(hierarchy).filter { isDictionaryAsset(it.name) }
        check(hierarchyDictionaryFiles.isNotEmpty()) {
            "No dictionary files were found in the synchronized hierarchy."
        }
        var selectedQuestionCount = 0
        val selectedFiles = hierarchyDictionaryFiles.filter { it.selected }
        selectedFiles.forEachIndexed { index, file ->
            ensureDictionaryFileLoaded(file) { fileProgress ->
                onProgress(0.35f + 0.55f * (index + fileProgress) / selectedFiles.size)
            }
            val hierarchyId = file.id ?: error("Hierarchy ID was not created for ${file.assetPath}.")
            selectedQuestionCount += practiceDatabase.countQuestionsForHierarchy(hierarchyId)
        }
        if (selectedFiles.isEmpty()) onProgress(0.9f)

        val elapsedMillis = android.os.SystemClock.elapsedRealtime() - startTime
        Log.i(
            "SpeechVG_Assets",
            "Loaded $selectedQuestionCount questions from ${selectedFiles.size} selected files " +
                "in ${elapsedMillis}ms",
        )
        return LoadedAssetDictionaries(
            hierarchy = hierarchy,
            studyRecognitionLanguages = studyRecognitionLanguages,
            directions = directions,
            selectedQuestionCount = selectedQuestionCount,
            loadStatus = "Loaded $selectedQuestionCount questions from ${selectedFiles.size} selected dictionary files.",
        )
    }

    private fun saveAssetHierarchySelection(nodes: List<HierarchyNode>) {
        val selectedPaths = selectedAssetPaths(nodes)
        val selectedFiles = allAssetFiles(nodes).filter { it.selected && isDictionaryAsset(it.name) }
        var importedNewFile = false
        val progressView = dictionaryProgressBarView
        if (selectedFiles.isNotEmpty()) progressView?.showProgress(0.02f)
        val selectedQuestionCount = try {
            val count = selectedFiles.mapIndexed { index, file ->
                val fileProgress: (Float) -> Unit = { progress ->
                    progressView?.showProgress(
                        0.05f + 0.82f * (index + progress) / selectedFiles.size,
                    )
                    Unit
                }
                importedNewFile = ensureDictionaryFileLoaded(file, fileProgress) || importedNewFile
                val hierarchyId = file.id
                    ?: error("Hierarchy ID was not created for ${file.assetPath}.")
                practiceDatabase.countQuestionsForHierarchy(hierarchyId)
            }.sum()
            if (importedNewFile) {
                progressView?.showProgress(0.9f)
                practiceDatabase.createIndexesAfterDictionaryImport()
            }
            count
        } catch (error: Exception) {
            progressView?.clearProgress()
            Log.e("SpeechVG_Assets", "Could not load selected dictionary files.", error)
            updateState {
                copy(loadStatus = "Could not load selected dictionary files: ${error.message ?: "unknown error"}")
            }
            return
        }
        if (selectedFiles.isNotEmpty()) progressView?.showProgress(1f)
        getPreferences(MODE_PRIVATE).edit()
            .putStringSet(SELECTED_ASSET_PATHS_KEY, selectedPaths)
            .apply()
        progressView?.clearProgress()
        val languageCode = selectedPaths.firstNotNullOfOrNull(::dictionaryLanguageCode) ?: "EN"
        val preferences = getPreferences(MODE_PRIVATE)
        val recognitionLanguage = preferences.getString(
            studyRecognitionPreferenceKey(languageCode),
            null,
        ) ?: if (languageCode == "EN") {
            preferences.getString(RECOGNITION_LANGUAGE_KEY, DEFAULT_RECOGNITION_LANGUAGE)
        } else {
            null
        } ?: defaultRecognitionLanguage(languageCode)
        updateState {
            copy(
                assetHierarchy = nodes,
                selectedQuestionCount = selectedQuestionCount,
                selectedRecognitionLanguage = recognitionLanguage,
                loadStatus = "Loaded $selectedQuestionCount questions from ${selectedFiles.size} selected dictionary files.",
            )
        }
        if (uiState.isActive) {
            cancelRecognition()
            startListening(recognitionLanguage)
        }
    }

    private fun ensureDictionaryFileLoaded(
        file: HierarchyNode,
        onProgress: (Float) -> Unit = {},
    ): Boolean {
        val hierarchyId = file.id
            ?: error("Hierarchy ID was not created for ${file.assetPath}.")
        if (practiceDatabase.hasQuestionsForHierarchy(hierarchyId)) return false

        onProgress(0.05f)
        val content = assets.open(file.assetPath).use { input ->
            decodeDictionaryAsset(input.readBytes())
        }
        onProgress(0.2f)
        val questions = parseAssetQuestions(file.assetPath, content)
        check(questions.isNotEmpty()) { "No questions found in ${file.assetPath}." }
        onProgress(0.4f)
        practiceDatabase.replaceQuestionsForHierarchy(hierarchyId, questions) { progress ->
            onProgress(0.4f + 0.6f * progress)
        }
        onProgress(1f)
        Log.i("SpeechVG_Assets", "Imported ${questions.size} questions from ${file.assetPath}.")
        return true
    }

    private fun loadVoices() {
        val engine = textToSpeech ?: return
        val voices = engine.voices.orEmpty()
        val russian = voices.filter { it.locale.language == "ru" }
        val english = voices
            .filter { it.locale.language == "en" }
            .sortedWith(
                compareBy<android.speech.tts.Voice> { it.locale.country != "US" }
                    .thenBy { it.isNetworkConnectionRequired }
                    .thenByDescending { it.quality }
                    .thenBy { it.name },
            )
        val preferences = getPreferences(MODE_PRIVATE)
        val savedRussian = loadSavedVoice(preferences, RUSSIAN_VOICE_KEY, LEGACY_RUSSIAN_VOICE_KEY)
        val savedEnglish = loadSavedVoice(preferences, ENGLISH_VOICE_KEY, LEGACY_ENGLISH_VOICE_KEY)
        val russianNames = (russian.map { it.name } + listOfNotNull(savedRussian)).distinct()
        val englishNames = (english.map { it.name } + listOfNotNull(savedEnglish)).distinct()
        val selectedRussian = selectedRussianVoiceName(savedRussian, russianNames)
        val selectedEnglish = savedEnglish ?: english.firstOrNull()?.name.orEmpty()
        val voicesByLanguage = voices
            .groupBy { it.locale.language.uppercase(Locale.US) }
            .mapValues { (_, localizedVoices) ->
                localizedVoices.sortedWith(
                    compareBy<android.speech.tts.Voice> { it.isNetworkConnectionRequired }
                        .thenByDescending { it.quality }
                        .thenBy { it.name },
                ).map { it.name }
            }
        val selectedVoices = voicesByLanguage.mapValues { (languageCode, names) ->
            val saved = when (languageCode) {
                "RU" -> selectedRussian
                "EN" -> selectedEnglish
                else -> preferences.getString(studyVoicePreferenceKey(languageCode), null)
            }
            saved?.takeIf { it in names } ?: names.firstOrNull().orEmpty()
        }
        updateState {
            copy(
                russianVoices = russianNames,
                englishVoices = englishNames,
                selectedRussianVoice = selectedRussian,
                selectedEnglishVoice = selectedEnglish,
                voicesByLanguage = voicesByLanguage,
                selectedVoicesByLanguage = selectedVoices,
                voiceStatus = if (
                    russian.isEmpty() || english.isEmpty() ||
                    (savedRussian != null && savedRussian !in russian.map { it.name }) ||
                    (savedEnglish != null && savedEnglish !in english.map { it.name })
                ) {
                    "Some saved voices are unavailable. Install the required speech pack; Android is temporarily using the default voice."
                } else {
                    "Text-to-speech voices loaded."
                },
            )
        }
    }

    private fun saveStudyVoice(languageCode: String, name: String) {
        val available = uiState.voicesByLanguage[languageCode.uppercase(Locale.US)].orEmpty()
        if (name !in available) return
        getPreferences(MODE_PRIVATE).edit()
            .putString(studyVoicePreferenceKey(languageCode), name)
            .apply()
        updateState {
            copy(selectedVoicesByLanguage = selectedVoicesByLanguage + (languageCode.uppercase(Locale.US) to name))
        }
    }

    private fun loadSavedVoice(
        preferences: SharedPreferences,
        key: String,
        legacyKey: String,
    ): String? {
        val saved = preferences.getString(key, null)
        val legacy = preferences.getString(legacyKey, null)
        if (legacy != null) {
            preferences.edit().apply {
                if (saved == null) putString(key, legacy)
                remove(legacyKey)
            }.apply()
        }
        return saved ?: legacy
    }

    private fun saveVoice(name: String, russian: Boolean) {
        val key = if (russian) RUSSIAN_VOICE_KEY else ENGLISH_VOICE_KEY
        val legacyKey = if (russian) LEGACY_RUSSIAN_VOICE_KEY else LEGACY_ENGLISH_VOICE_KEY
        val languageCode = if (russian) "RU" else "EN"
        getPreferences(MODE_PRIVATE).edit()
            .putString(key, name)
            .putString(studyVoicePreferenceKey(languageCode), name)
            .remove(legacyKey)
            .apply()
        updateState {
            if (russian) copy(
                selectedRussianVoice = name,
                selectedVoicesByLanguage = selectedVoicesByLanguage + (languageCode to name),
                voiceStatus = "Russian voice selection saved.",
            ) else copy(
                selectedEnglishVoice = name,
                selectedVoicesByLanguage = selectedVoicesByLanguage + (languageCode to name),
                voiceStatus = "English voice selection saved.",
            )
        }
    }

    private fun requestMicrophoneAndStart(testFilter: TestFilter? = null) {
        val selectedPaths = selectedAssetPaths(uiState.assetHierarchy)
        if (uiState.practiceQuestionOverrideIds == null && selectedPaths.isEmpty()) {
            updateState { copy(recognitionStatus = "No asset nodes are selected for testing.") }
            return
        }
        if (uiState.isActive) {
            resetPractice()
            return
        }
        val questionIds = uiState.practiceQuestionOverrideIds ?: try {
            val selectedFiles = allAssetFiles(uiState.assetHierarchy)
                .filter { it.assetPath in selectedPaths }
            val selectedHierarchyIds = selectedFiles.mapNotNull { it.id }
            val passiveHierarchyIds = selectedFiles
                .filter { file ->
                    uiState.directionReversedByAssetPath[file.assetPath] == true &&
                        dictionaryLanguageCode(file.assetPath) in setOf("EN", "DE")
                }
                .mapNotNull { it.id }
            practiceDatabase.loadQuestionIdsForHierarchies(
                selectedHierarchyIds,
                passiveHierarchyIds,
                testFilter,
            )
        } catch (error: SQLiteException) {
            updateState { copy(recognitionStatus = "Could not load selected question IDs: ${error.message}") }
            return
        }
        if (questionIds.isEmpty()) {
            updateState { copy(recognitionStatus = "The selected assets contain no practice questions.") }
            return
        }
        val firstQuestion = try {
            loadPracticeQuestion(questionIds.first())
        } catch (error: SQLiteException) {
            updateState { copy(recognitionStatus = "Could not load the first question: ${error.message}") }
            return
        } ?: run {
            updateState { copy(recognitionStatus = "The first selected question no longer exists.") }
            return
        }
        updateState {
            copy(
                practiceQuestionIds = questionIds,
                currentQuestion = firstQuestion,
                currentIndex = 0,
            )
        }
        offlineRecognitionBlockReason(uiState.currentAnswerRecognitionLanguage)?.let { reason ->
            updateState { copy(recognitionStatus = reason) }
            return
        }
        if (!ensureSpeechRecognizer()) return
        updateState {
            copy(
                currentIndex = 0,
                isActive = false,
                feedback = "Starting practice.",
                recognitionStatus = "",
                reveal = null,
            )
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            currentSessionQuestionId = null
            beginPrompt()
        } else {
            microphonePermissionPurpose = MicrophonePermissionPurpose.PRACTICE
            microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun loadPracticeQuestion(questionId: Long): Phrase? {
        val question = practiceDatabase.loadQuestion(questionId) ?: return null
        val assetPath = question.hierarchyId?.let { hierarchyId ->
            allAssetFiles(uiState.assetHierarchy)
                .firstOrNull { it.id == hierarchyId }
                ?.assetPath
        }.orEmpty()
        val studyLanguageCode = dictionaryLanguageCode(assetPath) ?: uiState.studyLanguageCode
        return question.copy(assetPath = assetPath).withDirectionReversed(
            reversed = uiState.directionReversedByAssetPath[assetPath] == true,
            studyLanguageCode = studyLanguageCode,
            primaryLanguageCode = PRIMARY_LANGUAGE_CODE,
        )
    }

    private fun pausePractice() {
        if (!uiState.isActive) return
        cancelRecognition()
        cancelSpeech()
        stopPracticeService()
        updateState {
            copy(
                isActive = false,
                isPaused = true,
                recognitionStatus = "Practice paused. The current question and session are saved.",
            )
        }
    }

    private fun resumePractice() {
        if (!uiState.isPaused) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            microphonePermissionPurpose = MicrophonePermissionPurpose.PRACTICE
            microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        beginPrompt()
    }

    private fun resetPractice() {
        val sourceSessionId = currentSessionId
        cancelRecognition()
        cancelSpeech()
        stopPracticeService()
        finishHistorySession()
        currentSessionQuestionId = null
        updateState {
            copy(
                currentIndex = 0,
                isActive = false,
                isPaused = false,
                firstTryRating = FirstTryRating(),
                reveal = null,
                feedback = "Choose Start to begin.",
                recognitionStatus = "Practice reset.",
            )
        }
        if (sourceSessionId != null) {
            startWorkOnMistakes(sourceSessionId)
        }
    }

    private fun restartPracticeWithCurrentFilter() {
        runOnUiThread {
            cancelRecognition()
            cancelSpeech()
            stopPracticeService()
            finishHistorySession()
            currentSessionQuestionId = null
            lastCompletedSessionId = null
            isWorkingOnMistakes = false
            updateState {
                copy(
                    practiceQuestionOverrideIds = null,
                    practiceQuestionIds = emptyList(),
                    currentQuestion = null,
                    currentIndex = 0,
                    isActive = false,
                    isPaused = false,
                    firstTryRating = FirstTryRating(),
                    reveal = null,
                    workOnMistakesAvailable = false,
                    feedback = "Starting a new practice session.",
                    recognitionStatus = "",
                )
            }
            requestMicrophoneAndStart(currentSelectedTestFilter)
        }
    }

    private fun reportCurrentQuestionErrors() {
        val questionId = uiState.currentQuestion?.questionId
        if (questionId == null) {
            resumeListeningAfterCommandError("There is no current question to report.")
            return
        }
        val errorCount = try {
            practiceDatabase.loadQuestion(questionId)?.errorCount
                ?: run {
                    resumeListeningAfterCommandError("Could not load the current question's error count.")
                    return
                }
        } catch (error: SQLiteException) {
            resumeListeningAfterCommandError(
                "Could not load the current question's error count: ${error.message}",
            )
            return
        }
        val isGerman = uiState.studyLanguageCode == "DE"
        val message = when {
            errorCount == PracticeDatabase.UNANSWERED_ERROR_COUNT ->
                if (isGerman) "Diese Frage wurde noch nicht beantwortet."
                else "This question has not been answered yet."
            isGerman -> "Fehler: $errorCount."
            else -> "Errors: $errorCount."
        }
        updateState { copy(feedback = message, recognitionStatus = "") }
        speak(message, uiState.currentAnswerRecognitionLanguage) {
            if (uiState.isActive) startListening(uiState.currentAnswerRecognitionLanguage)
        }
    }

    private fun resumeListeningAfterCommandError(message: String) {
        updateState { copy(recognitionStatus = message) }
        if (uiState.isActive) startListening(uiState.currentAnswerRecognitionLanguage)
    }

    private fun startWorkOnMistakes(sourceSessionId: Long?) {
        if (sourceSessionId == null) return
        if (uiState.workOnMistakeRepetitions == 0) {
            lastCompletedSessionId = null
            isWorkingOnMistakes = false
            updateState {
                copy(
                    practiceQuestionOverrideIds = null,
                    practiceQuestionIds = emptyList(),
                    currentQuestion = null,
                    workOnMistakesAvailable = false,
                    recognitionStatus = "Work on mistakes is disabled because its multiplier is 0.",
                )
            }
            return
        }
        val questionIds = runCatching { workOnMistakeQuestionIds(sourceSessionId) }
            .onFailure { error ->
                updateState { copy(recognitionStatus = "Could not load work-on-mistakes questions: ${error.message}") }
            }
            .getOrNull() ?: return
        if (questionIds.isEmpty()) {
            lastCompletedSessionId = null
            isWorkingOnMistakes = false
            updateState {
                copy(
                    practiceQuestionOverrideIds = null,
                    practiceQuestionIds = emptyList(),
                    currentQuestion = null,
                    workOnMistakesAvailable = false,
                    recognitionStatus = "This session has no questions with mistakes.",
                )
            }
            return
        }
        lastCompletedSessionId = null
        isWorkingOnMistakes = true
        currentSessionQuestionId = null
        updateState {
            copy(
                practiceQuestionOverrideIds = questionIds,
                practiceQuestionIds = questionIds,
                currentQuestion = null,
                workOnMistakesAvailable = false,
                currentIndex = 0,
                isPaused = false,
                firstTryRating = FirstTryRating(),
                reveal = null,
                feedback = "Work on mistakes: each question with errors is repeated ${uiState.workOnMistakeRepetitions} times.",
                recognitionStatus = "",
            )
        }
        val progressAnnouncement = recordHistoryChange {
            val answeredQuestionCount = practiceDatabase.countAnsweredQuestions(sourceSessionId)
            val uniqueMistakeCount = practiceDatabase.countMistakenQuestions(sourceSessionId)
            "За эту сессию отвечено вопросов: $answeredQuestionCount. " +
                "Из них с ошибками: $uniqueMistakeCount. Начинаем работу над ошибками."
        }
        if (progressAnnouncement != null) {
            speak(progressAnnouncement, uiState.selectedPrimaryRecognitionLanguage) {
                requestMicrophoneAndStart()
            }
        } else {
            requestMicrophoneAndStart()
        }
    }

    private fun workOnMistakeQuestionIds(sessionId: Long): List<Long> =
        practiceDatabase.loadWorkOnMistakeQuestionIds(sessionId)
            .flatMap { questionId -> List(uiState.workOnMistakeRepetitions) { questionId } }

    private fun finishPracticeRound(): Boolean {
        val sessionId = finishHistorySession() ?: return false
        currentSessionQuestionId = null
        val mistakeQuestionIds = runCatching { workOnMistakeQuestionIds(sessionId) }
            .onFailure { error ->
                updateState { copy(recognitionStatus = "Could not check remaining mistakes: ${error.message}") }
            }
            .getOrNull() ?: emptyList()
        if (isWorkingOnMistakes && mistakeQuestionIds.isNotEmpty()) {
            updateState {
                copy(
                    practiceQuestionOverrideIds = mistakeQuestionIds,
                    practiceQuestionIds = mistakeQuestionIds,
                    currentQuestion = null,
                    currentIndex = 0,
                    isActive = false,
                    reveal = null,
                    feedback = "Starting the next work-on-mistakes round.",
                    recognitionStatus = "",
                )
            }
            requestMicrophoneAndStart()
            return true
        }
        if (isWorkingOnMistakes) {
            isWorkingOnMistakes = false
            lastCompletedSessionId = null
            updateState {
                copy(
                    practiceQuestionOverrideIds = null,
                    practiceQuestionIds = emptyList(),
                    currentQuestion = null,
                    workOnMistakesAvailable = false,
                )
            }
        } else {
            val workOnMistakesAvailable =
                uiState.workOnMistakeRepetitions > 0 && mistakeQuestionIds.isNotEmpty()
            lastCompletedSessionId = sessionId.takeIf { workOnMistakesAvailable }
            updateState {
                copy(workOnMistakesAvailable = workOnMistakesAvailable)
            }
        }
        return false
    }

    private fun startWorkOnMistakesAtTransition(): Boolean {
        if (uiState.workOnMistakeRepetitions == 0 || isWorkingOnMistakes) return false
        val sessionId = currentSessionId ?: return false
        val uniqueMistakeCount = recordHistoryChange {
            practiceDatabase.countMistakenQuestions(sessionId)
        } ?: return false
        if (!shouldStartWorkOnMistakes(
                isWorkingOnMistakes = false,
                uniqueMistakeCount = uniqueMistakeCount,
                threshold = uiState.workOnMistakeThreshold,
                repetitions = uiState.workOnMistakeRepetitions,
            )
        ) {
            return false
        }
        val sourceSessionId = finishHistorySession() ?: return false
        currentSessionQuestionId = null
        updateState {
            copy(
                isActive = false,
                isPaused = false,
                currentIndex = 0,
                reveal = null,
                recognitionStatus = "",
            )
        }
        startWorkOnMistakes(sourceSessionId)
        return true
    }

    private fun beginPrompt() {
        val questionId = uiState.practiceQuestionIds.getOrNull(uiState.currentIndex) ?: return
        val phrase = uiState.currentQuestion?.takeIf { it.questionId == questionId } ?: try {
            loadPracticeQuestion(questionId)
        } catch (error: SQLiteException) {
            updateState { copy(recognitionStatus = "Could not load question $questionId: ${error.message}") }
            return
        } ?: run {
            updateState { copy(recognitionStatus = "Question $questionId no longer exists.") }
            return
        }
        if (uiState.currentQuestion !== phrase) {
            updateState { copy(currentQuestion = phrase) }
        }
        if (!startPracticeService()) return
        if (!uiState.isActive && currentSessionId == null) {
            try {
                currentSessionId = practiceDatabase.startSession()
                currentSessionQuestionId = null
            } catch (error: SQLiteException) {
                stopPracticeService()
                updateState { copy(recognitionStatus = "Could not start session history: ${error.message}") }
                return
            }
        }
        cancelRecognition()
        cancelSpeech()
        updateState {
            copy(
                isActive = true,
                isPaused = false,
                reveal = null,
                feedback = "Say the ${Locale(phrase.answerLanguageCode.lowercase(Locale.US)).getDisplayLanguage(Locale.ENGLISH)} translation. Start every voice command with QUESTIONS.",
                recognitionStatus = "Listen to the source phrase...",
            )
        }
        val promptLocale = Locale(phrase.promptLanguageCode.lowercase(Locale.US)).toLanguageTag()
        speak(phrase.prompt, promptLocale) { startListening(uiState.currentAnswerRecognitionLanguage) }
    }

    private fun startListening(language: String) {
        if (!uiState.isActive) return
        if (uiState.acousticAnswerMatchingEnabled) {
            startAcousticAnswerComparison(language)
            return
        }
        offlineRecognitionBlockReason(language)?.let { reason ->
            updateState { copy(recognitionStatus = reason) }
            return
        }
        if (!ensureSpeechRecognizer()) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            updateState { copy(recognitionStatus = "Microphone permission is not granted.") }
            return
        }
        val completeSilenceMillis =
            recognitionCompleteSilenceMillis(uiState.recognitionCompleteSilenceHalfSeconds)
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 20)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(
                RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS,
                completeSilenceMillis,
            )
            putExtra(
                RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS,
                completeSilenceMillis,
            )
            if (Build.VERSION.SDK_INT >= 34) {
                putExtra(RecognizerIntent.EXTRA_REQUEST_WORD_TIMING, true)
            }
            if (uiState.segmentedRecognitionEnabled &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
            ) {
                putExtra(
                    RecognizerIntent.EXTRA_SEGMENTED_SESSION,
                    RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS,
                )
                putExtra(
                    RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS,
                    2000L,
                )
            }
        }

        try {
            val attemptId = ++recognitionAttemptId
            activeRecognitionAttemptId = attemptId
            Log.d(
                "SpeechRecognition",
                "startListening: attempt=$attemptId, language=$language, " +
                    "completeSilenceMillis=$completeSilenceMillis, " +
                    "segmented=${uiState.segmentedRecognitionEnabled}, onDevice=$speechRecognizerIsOnDevice",
            )
            speechRecognizer?.setRecognitionListener(createRecognitionListener(attemptId))
            updateState { copy(recognitionStatus = "Starting speech recognition...") }
            speechRecognizer?.startListening(intent)
        } catch (error: RuntimeException) {
            recognitionAttemptId++
            activeRecognitionAttemptId = null
            speechRecognizer?.destroy()
            speechRecognizer = null
            speechRecognizerIsOnDevice = null
            stopPracticeService()
            updateState {
                copy(
                    isActive = false,
                    isPaused = true,
                    recognitionStatus = "Could not start speech recognition: ${error.message ?: "service error"}.",
                )
            }
        }
    }

    private fun startAcousticAnswerComparison(language: String) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            updateState { copy(recognitionStatus = "Microphone permission is not granted.") }
            return
        }
        val phrase = uiState.currentQuestion ?: return
        val voiceCode = Locale.forLanguageTag(language).language.uppercase(Locale.US)
        val selectedVoice = uiState.selectedVoicesByLanguage[voiceCode]
            ?: if (voiceCode == "RU") uiState.selectedRussianVoice else uiState.selectedEnglishVoice
        val attemptId = ++recognitionAttemptId
        activeRecognitionAttemptId = attemptId
        updateState { copy(recognitionStatus = "Preparing sound references...") }
        getAcousticVoiceMatcher().compare(
            phrase.acceptedTranslations,
            language,
            selectedVoice,
            calibrationProfile = matchingAcousticCompensation(language, selectedVoice)?.calibrationProfile,
            onReadyToRecord = {
                updateState { copy(recognitionStatus = "Speak the translation to compare its sound...") }
            },
        ) { result ->
            if (!uiState.isActive || activeRecognitionAttemptId != attemptId) return@compare
            activeRecognitionAttemptId = null
            result.onSuccess { comparison ->
                val bestComparison = comparison.comparisons.minByOrNull { it.distance }
                    ?: error("No audio comparisons were produced.")
                val matched = AcousticMatcher.isMatch(bestComparison.distance, uiState.acousticTolerance)
                checkAnswer(
                    alternativesArray = emptyList(),
                    acousticMatch = matched,
                    acousticDistance = bestComparison.distance,
                    normalizedSpectrogramDistance = bestComparison.normalizedSpectrogramDistance,
                    calibrationApplied = matchingAcousticCompensation(language, selectedVoice) != null,
                )
            }.onFailure { error ->
                updateState {
                    copy(
                        isActive = false,
                        isPaused = true,
                        recognitionStatus = "Sound comparison failed: ${error.message ?: "audio error"}. Resume practice to try again.",
                    )
                }
                stopPracticeService()
            }
        }
    }

    private fun createRecognitionListener(attemptId: Long) = object : RecognitionListener {
        private var speechStartedAtElapsedRealtime: Long? = null

        override fun onReadyForSpeech(params: Bundle?) {
            if (activeRecognitionAttemptId != attemptId) return
            updateState { copy(recognitionStatus = "Listening for the English translation...") }
        }

        override fun onBeginningOfSpeech() {
            if (activeRecognitionAttemptId != attemptId) return
            speechStartedAtElapsedRealtime = android.os.SystemClock.elapsedRealtime()
            Log.d("SpeechRecognition", "onBeginningOfSpeech: attempt=$attemptId")
            updateState { copy(recognitionStatus = "Audio detected. Recognizing the translation...") }
        }
        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() {
            if (activeRecognitionAttemptId != attemptId) return
            val speechDurationMillis = speechStartedAtElapsedRealtime?.let {
                android.os.SystemClock.elapsedRealtime() - it
            }
            Log.d(
                "SpeechRecognition",
                "onEndOfSpeech: attempt=$attemptId, speechDurationMillis=$speechDurationMillis",
            )
            if (uiState.isActive) updateState { copy(recognitionStatus = "Processing the translation...") }
        }

        override fun onError(error: Int) {
            if (!finishRecognitionAttempt(attemptId)) return
            Log.e(
                "VG_DEBUG",
                "Recognition failed: code=$error, language=${uiState.currentAnswerRecognitionLanguage}, " +
                    "onDevice=$speechRecognizerIsOnDevice, segmented=${uiState.segmentedRecognitionEnabled}, " +
                    "speechStarted=${speechStartedAtElapsedRealtime != null}, " +
                "partialResultCount=${latestPartialResults.size}",
            )
            if (!uiState.isActive) return
            if (error == SpeechRecognizer.ERROR_NO_MATCH) {
                if (!uiState.segmentedRecognitionEnabled && latestPartialResults.any { it.isNotBlank() }) {
                    val partialAlternatives = latestPartialResults.filter { it.isNotBlank() }
                    latestPartialResults = emptyList()
                    Log.d(
                        "SpeechRecognition",
                        "Processing partial alternatives after ERROR_NO_MATCH: attempt=$attemptId, " +
                            "alternatives=${partialAlternatives.size}",
                    )
                    handleRecognition(listOf(ArrayList(partialAlternatives)))
                    return
                }
                latestPartialResults = emptyList()
                recognizedSegments.clear()
                Log.d("SpeechRecognition", "Restarting listening after ERROR_NO_MATCH without partial alternatives.")
                updateState { copy(recognitionStatus = "No speech was recognized. Listening again...") }
                startListening(uiState.currentAnswerRecognitionLanguage)
                return
            }
            if (error == SpeechRecognizer.ERROR_CLIENT) {
                latestPartialResults = emptyList()
                recognizedSegments.clear()
                val retryAttemptId = recognitionAttemptId
                Log.w(
                    "SpeechRecognition",
                    "Ignoring ERROR_CLIENT (5); retrying recognition without pausing practice.",
                )
                updateState { copy(recognitionStatus = "Restarting speech recognition...") }
                mainHandler.postDelayed(
                    {
                        if (uiState.isActive &&
                            recognitionAttemptId == retryAttemptId &&
                            activeRecognitionAttemptId == null
                        ) {
                            startListening(uiState.currentAnswerRecognitionLanguage)
                        }
                    },
                    RECOGNITION_CLIENT_ERROR_RETRY_DELAY_MILLIS,
                )
                return
            }
            val message = when (error) {
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                    "Speech was not recognized. Press Resume to try this question again."
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                    "Microphone permission is missing. Grant permission and press Resume."
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                    if (uiState.offlineRecognitionEnabled) {
                        "The on-device recognizer reported a network error. No online recognition was used."
                    } else {
                        "Speech recognition network error. Check the connection and press Resume."
                    }
                SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                    "The service does not support ${uiState.currentAnswerRecognitionLanguage}. Choose another recognition language or install its speech pack."
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
                    "Speech service is busy. Press Resume to try again."
                else ->
                    "Speech recognition failed. Press Resume to try again."
            }
            recognitionAttemptId++
            activeRecognitionAttemptId = null
            speechRecognizer?.destroy()
            speechRecognizer = null
            speechRecognizerIsOnDevice = null
            stopPracticeService()
            updateState {
                copy(
                    isActive = false,
                    isPaused = true,
                    recognitionStatus = "$message (Android recognition error $error).",
                )
            }
        }

        override fun onResults(results: Bundle?) {
            if (!finishRecognitionAttempt(attemptId)) return
            val finalAlternatives = results
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                .orEmpty()
            Log.d("VG_DEBUG", "onResults::finalAlternatives ${finalAlternatives.joinToString()}")
            Log.d("VG_DEBUG", "onResults::latestPartialResults ${latestPartialResults.joinToString()}")

            if (Build.VERSION.SDK_INT >= 34) {
                val parts = results
                    ?.getParcelableArrayList(
                        SpeechRecognizer.RECOGNITION_PARTS,
                        RecognitionPart::class.java
                    )
                    .orEmpty()

                parts.forEach { part ->
                    Log.d("VG_DEBUG", "${part.rawText} — ${part.timestampMillis} ms")
                }
            }

            val recognitionResults = recognitionResultsForFinalCallback(
                latestPartialResults,
                finalAlternatives,
                recognizedSegments,
            )
            if (recognitionResults.isEmpty() || recognitionResults.all { it.isEmpty() }) {
                Log.d("SpeechRecognition", "Ignored empty recognition result; practice remains active.")
                recognizedSegments.clear()
                latestPartialResults = emptyList()
                return
            }
            Log.d(
                "SpeechRecognition",
                "onResults: attempt=$attemptId, segmented=${uiState.segmentedRecognitionEnabled}, " +
                    "partialAlternatives=${latestPartialResults.size}, finalAlternatives=${finalAlternatives.size}, " +
                    "segments=${recognizedSegments.size}",
            )
            handleRecognition(recognitionResults )
            recognizedSegments.clear()
            latestPartialResults = emptyList()
        }

        override fun onPartialResults(partialResults: Bundle?) {
            if (activeRecognitionAttemptId != attemptId) return
            latestPartialResults = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.takeIf { it.isNotEmpty() }
                ?.toList()
                .orEmpty()
            Log.d("VG_DEBUG", "onPartialResults: ${latestPartialResults.joinToString()}")

        }

        private val recognizedSegments = mutableListOf<ArrayList<String>>()
        private var latestPartialResults = emptyList<String>()

        override fun onSegmentResults(segmentResults: Bundle) {
            if (activeRecognitionAttemptId != attemptId || !uiState.segmentedRecognitionEnabled) return
            val alternatives =
                segmentResults.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)

            Log.d("SpeechVG", "onSegmentResults: $alternatives")

            alternatives?.let { recognizedSegments.add(it) }
        }

        override fun onEndOfSegmentedSession() {
            if (!uiState.segmentedRecognitionEnabled) return
            if (recognizedSegments.isEmpty() || recognizedSegments.all { it.isEmpty() }) {
                Log.d("SpeechVG", "Ignored empty segmented session; practice remains active.")
                finishRecognitionAttempt(attemptId)
                recognizedSegments.clear()
                return
            }
            if (!finishRecognitionAttempt(attemptId)) return

            Log.d("SpeechVG", "Итог: $recognizedSegments")
            handleRecognition(recognizedSegments)

            recognizedSegments.clear()
        }
        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    private fun finishRecognitionAttempt(attemptId: Long): Boolean {
        if (activeRecognitionAttemptId != attemptId) return false
        activeRecognitionAttemptId = null
        recognitionAttemptId++
        return true
    }

    private fun handleRecognition(alternativesArray: List<ArrayList<String>>) {
        if (!uiState.isActive) return
        if (alternativesArray.isEmpty() || alternativesArray.all { it.isEmpty() }) {
            Log.d("SpeechRecognition", "Ignored empty recognition alternatives; practice remains active.")
            return
        }
        val languageCode = uiState.studyLanguageCode
        if (alternativesArray.any { segment ->
                segment.any { isRestartQuestionsCommand(it, languageCode) }
            }
        ) {
            restartPracticeWithCurrentFilter()
            return
        }
        if (alternativesArray.any { segment ->
                segment.any { isQuestionsErrorsCommand(it, languageCode) }
            }
        ) {
            reportCurrentQuestionErrors()
            return
        }
        if (alternativesArray.any { segment -> segment.any { isStartPhrasesCommand(it, languageCode) } } ||
            alternativesArray.any { segment -> segment.any { isStartWordsCommand(it, languageCode) } }
        ) {
            requestMicrophoneAndStart(currentSelectedTestFilter)
            return
        }
        if (alternativesArray.any { segment -> segment.any { isRepeatCommand(it, languageCode) } }) {
            beginPrompt()
            return
        }
        if (alternativesArray.any { segment -> segment.any { isSkipCommand(it, languageCode) } }) {
            skipQuestion()
            return
        }

        if (alternativesArray.any { segment -> segment.any { isClearRatingCommand(it, languageCode) } }) {
            clearRating()
            return
        }
        if (alternativesArray.any { segment -> segment.any { isRatingCommand(it, languageCode) } }) {
            reportRating()
            return
        }
        val navigationCommand = alternativesArray.asSequence()
            .flatMap { it.asSequence() }
            .firstNotNullOfOrNull { parsePhraseNavigationCommand(it, languageCode) }
        if (navigationCommand != null) currentSessionQuestionId = null
        when (navigationCommand) {
            PhraseNavigationCommand.FirstPhrase -> {
                updateState { copy(currentIndex = 0, reveal = null) }
                beginPrompt()
                return
            }
            is PhraseNavigationCommand.PreviousPhrases -> {
                updateState {
                    copy(
                        currentIndex = (currentIndex - navigationCommand.count).coerceAtLeast(0),
                        reveal = null,
                    )
                }
                beginPrompt()
                return
            }

            is PhraseNavigationCommand.NextPhrases -> {
                val nextIndex = uiState.currentIndex + navigationCommand.count
                if (nextIndex > uiState.currentIndex &&
                    nextIndex < uiState.activeQuestionCount &&
                    startWorkOnMistakesAtTransition()
                ) return
                updateState {
                    copy(
                        currentIndex = (currentIndex + navigationCommand.count).coerceAtLeast(0),
                        reveal = null,
                    )
                }
                beginPrompt()
                return
            }
            null -> Unit
        }
        checkAnswer(alternativesArray)
    }

    private fun skip10_Questions() {
        currentSessionQuestionId = null
        val nextIndex = uiState.currentIndex + 10
        val isComplete = nextIndex >= uiState.activeQuestionCount
        updateState {
            copy(
                currentIndex = nextIndex,
                isActive = !isComplete,
                reveal = null,
                feedback = if (isComplete) {
                    "Question skipped. Practice complete."
                } else {
                    "Question skipped."
                },
                recognitionStatus = "",
            )
        }
        if (isComplete) {
            if (!finishPracticeRound()) speakStudyLanguage("Practice complete.", ::stopPracticeService)
        } else {
            if (!startWorkOnMistakesAtTransition()) {
                speakStudyLanguage("Skipping question.") { beginPrompt() }
            }
        }
    }
    private fun skipQuestion() {
        currentSessionQuestionId = null
        val nextIndex = uiState.currentIndex + 1
        val isComplete = nextIndex >= uiState.activeQuestionCount
        updateState {
            copy(
                currentIndex = nextIndex,
                isActive = !isComplete,
                reveal = null,
                feedback = if (isComplete) {
                    "Question skipped. Practice complete."
                } else {
                    "Question skipped."
                },
                recognitionStatus = "",
            )
        }
        if (isComplete) {
            if (!finishPracticeRound()) speakStudyLanguage("Practice complete.", ::stopPracticeService)
        } else {
            if (!startWorkOnMistakesAtTransition()) {
                speakStudyLanguage("Skipping question.") { beginPrompt() }
            }
        }
    }

    private fun offlineRecognitionBlockReason(language: String): String? {
        if (!uiState.offlineRecognitionEnabled) return null
        return when {
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ->
                "Offline language checking requires Android 13 or later. Turn off Offline recognition to continue."
            !isOnDeviceRecognizerAvailable() ->
                "On-device speech recognition is unavailable on this device. Turn off Offline recognition to continue."
            uiState.recognitionSupportCheckFailed ->
                "Could not verify installed offline languages. Check the Android speech service."
            !uiState.recognitionSupportChecked ->
                "Still checking installed offline languages. Try again in a moment."
            uiState.recognitionSupportChecked &&
                !isOnDeviceLanguageAvailable(language, uiState.installedOnDeviceLanguages) ->
                "No offline speech pack for $language is installed. Download it in Android language or speech settings, or turn off Offline recognition."
            else -> null
        }
    }

    private fun reportRating() {
        val rating = uiState.firstTryRating
        val feedback = if (rating.phraseCount == 0) {
            "No questions answered yet. First-try rating: 0%."
        } else {
            "${rating.phraseCount} questions evaluated; ${rating.correctPhraseCount} correct on the first try (${rating.percentage}%)."
        }
        val spokenReport = if (rating.phraseCount == 0) {
            "No questions answered yet. Your first-try rating is 0 percent."
        } else if (uiState.studyLanguageCode == "DE") {
            "Du hast ${rating.phraseCount} Fragen beantwortet. Deine Erstversuchsquote beträgt ${rating.percentage} Prozent."
        } else {
            val questionWord = if (rating.phraseCount == 1) "question" else "questions"
            "You have answered ${rating.phraseCount} $questionWord. Your first-try rating is ${rating.percentage} percent."
        }
        updateState { copy(feedback = feedback, recognitionStatus = "") }
        speakStudyLanguage(spokenReport) { startListening(uiState.currentAnswerRecognitionLanguage) }
    }

    private fun clearRating() {
        updateState {
            copy(
                firstTryRating = FirstTryRating(),
                feedback = "Rating cleared. Start a new first-try rating.",
                recognitionStatus = "",
            )
        }
        speakStudyLanguage("Rating cleared.") { startListening(uiState.currentAnswerRecognitionLanguage) }
    }

    fun normalizeApostrophes(text: String): String =
        text.replace('’', '\'')
            .replace('‘', '\'')
            .replace('ʼ', '\'')

    private fun matchesOneSegment(
        remainingTranslation: StringBuilder,
        alternativesOneSegmentArray: ArrayList<String>,
        recognizedError: StringBuilder,
    ): Boolean {
        var recognizedSegment = StringBuilder("")
        val matched = alternativesOneSegmentArray.sortedByDescending { it.length }.any { value ->
            val punctuation = "[\\p{P}&&[^'’‘ʼ＇`]]"
            val regex = Regex(
                "^${punctuation}*(${normalizeApostrophes(value).map { Regex.escape(it.toString()) }
                    .joinToString("${punctuation}*")})${punctuation}*(.*)$",
                RegexOption.IGNORE_CASE,
            )
            val match = regex.matchEntire(remainingTranslation)
            remainingTranslation.replace(
                0,
                remainingTranslation.length,
                match?.groups?.get(2)?.value ?: remainingTranslation.toString(),
            )
            recognizedSegment = StringBuilder(match?.groups?.get(1)?.value ?: "")
            match != null
        }

        if (recognizedSegment.isEmpty()) {
            recognizedSegment = StringBuilder(alternativesOneSegmentArray.firstOrNull().orEmpty())
        }
        recognizedError.append(recognizedSegment)
        return matched
    }

    private fun matchesOneTranslation(
        translation: StringBuilder,
        alternativesArray: List<ArrayList<String>>,
        recognizedError: StringBuilder,
    ): Boolean {
        alternativesArray.any { alternatives ->
            matchesOneSegment(translation, alternatives, recognizedError) && translation.isEmpty()
        }
        return translation.isEmpty()
    }

    private fun matchesPhrase(
        phrase: Phrase,
        alternativesArray: List<ArrayList<String>>,
        recognizedError: StringBuilder,
    ): Boolean {
        val recognizedErrorBuffer = StringBuilder("")
        return phrase.acceptedTranslations.any { translation ->
            recognizedErrorBuffer.setLength(0)
            val matched = matchesOneTranslation(
                StringBuilder(normalizeApostrophes(translation)),
                alternativesArray,
                recognizedErrorBuffer,
            )
            if (recognizedErrorBuffer.length > recognizedError.length) {
                recognizedError.replace(0, recognizedError.length, recognizedErrorBuffer.toString())
            }
            matched
        }
    }

    private fun checkAnswer(
        alternativesArray: List<ArrayList<String>>,
        acousticMatch: Boolean? = null,
        acousticDistance: Double? = null,
        normalizedSpectrogramDistance: Double? = null,
        calibrationApplied: Boolean = false,
    ) {
        val phrase = uiState.currentQuestion ?: return
        val recognizedError = StringBuilder("")

        val answerMatches = acousticMatch ?: matchesPhrase(phrase, alternativesArray, recognizedError)
        val soundErrorScore = acousticDistance?.let(AcousticMatcher::errorScore)
        val normalizedSpectrumScore = normalizedSpectrogramDistance?.let(AcousticMatcher::errorScore)
        val scoreSummary = if (soundErrorScore != null && normalizedSpectrumScore != null) {
            buildString {
                append("MFCC-DTW error ${"%.1f".format(Locale.US, soundErrorScore)}; ")
                append("normalized-spectrum error ${"%.1f".format(Locale.US, normalizedSpectrumScore)}; ")
                if (calibrationApplied) {
                    append("calibration correction applied.")
                } else {
                    append("no calibration correction applied.")
                }
            }
        } else {
            ""
        }
        if (answerMatches) {
            phrase.questionId?.let { questionId ->
                currentSessionId?.let { sessionId ->
                    currentSessionQuestionId = recordHistoryChange {
                        practiceDatabase.recordCorrectAnswer(
                            sessionId,
                            questionId,
                            currentSessionQuestionId,
                            isWorkingOnMistakes,
                            passiveDirection = isPassiveRecognitionDirection(phrase),
                        )
                    }
                }
            }
            currentSessionQuestionId = null
            updateState {
                copy(
                    feedback = if (acousticMatch != null) {
                        "Correct by ${if (calibrationApplied) "calibrated acoustic comparison" else "MFCC-DTW"}. " +
                            "$scoreSummary Tolerance $acousticTolerance."
                    } else {
                        "Correct."
                    },
                    recognitionStatus = "",
                    reveal = null,
                    firstTryRating = firstTryRating.recordAnswer(currentIndex, isCorrect = true),
                )
            }
            speakStudyLanguage("Correct.") {
                val nextIndex = uiState.currentIndex + 1
                if (nextIndex >= uiState.activeQuestionCount) {
                    updateState {
                        copy(
                            currentIndex = nextIndex,
                            isActive = false,
                            feedback = "You completed all questions. Great job!",
                            recognitionStatus = "",
                        )
                    }
                    if (!finishPracticeRound()) speakStudyLanguage("Practice complete.", ::stopPracticeService)
                } else if (!startWorkOnMistakesAtTransition()) {
                    currentSessionQuestionId = null
                    updateState { copy(currentIndex = nextIndex, reveal = null) }
                    beginPrompt()
                }
            }
        } else {
            phrase.questionId?.let { questionId ->
                currentSessionId?.let { sessionId ->
                    currentSessionQuestionId = recordHistoryChange {
                        practiceDatabase.recordWrongAnswer(
                            sessionId,
                            questionId,
                            currentSessionQuestionId,
                            uiState.workOnMistakeRepetitions,
                            passiveDirection = isPassiveRecognitionDirection(phrase),
                        )
                    }
                }
            }
            val recognized = if (acousticMatch != null) {
                "$scoreSummary Tolerance ${uiState.acousticTolerance}."
            } else {
                formatRecognizedAnswer(recognizedError.toString())
            }
            updateState {
                copy(
                    reveal = AnswerReveal(recognized, phrase.acceptedTranslations.joinToString(" / ")),
                    feedback = if (acousticMatch != null) {
                        "Incorrect by ${if (calibrationApplied) "calibrated acoustic comparison" else "MFCC-DTW"}. " +
                            "$scoreSummary Tolerance $acousticTolerance."
                    } else {
                        "Incorrect. Listen to the recognized answer and the correct translation, then try again."
                    },
                    recognitionStatus = "",
                    firstTryRating = firstTryRating.recordAnswer(currentIndex, isCorrect = false),
                )
            }
            if (acousticMatch != null) {
                speakStudyLanguage("Incorrect.") {
                    startListening(uiState.currentAnswerRecognitionLanguage)
                }
                return
            }
            val answerLocale = uiState.currentAnswerRecognitionLanguage
            speak(recognized, answerLocale) {
                speak(phrase.translation, answerLocale) {
                    startListening(uiState.currentAnswerRecognitionLanguage)
                }
            }
        }
    }

    private fun speakStudyLanguage(text: String, onFinished: (() -> Unit)? = null) {
        val localizedText = if (uiState.studyLanguageCode == "DE") {
            when (text) {
                "Practice complete." -> "Übung abgeschlossen."
                "Skipping question." -> "Frage wird übersprungen."
                "Correct." -> "Richtig."
                "Rating cleared." -> "Bewertung gelöscht."
                "No questions answered yet. Your first-try rating is 0 percent." ->
                    "Du hast noch keine Fragen beantwortet. Deine Erstversuchsquote beträgt null Prozent."
                else -> text
            }
        } else {
            text
        }
        speak(localizedText, uiState.currentAnswerRecognitionLanguage, onFinished)
    }

    private fun speak(text: String, language: String, onFinished: (() -> Unit)? = null) {
        val request = PendingSpeech(text, language, onFinished)
        cancelSpeech()
        if (textToSpeechInitializationFailed) {
            updateState {
                copy(recognitionStatus = "Could not speak the prompt; starting microphone recognition without audio.")
            }
            onFinished?.invoke()
            return
        }
        if (!textToSpeechReady || textToSpeech == null) {
            pendingSpeech = request
            updateState { copy(recognitionStatus = "Preparing text-to-speech...") }
            return
        }
        startSpeech(request)
    }

    private fun startSpeech(request: PendingSpeech) {
        val engine = textToSpeech ?: run {
            pendingSpeech = request
            updateState { copy(recognitionStatus = "Preparing text-to-speech...") }
            return
        }
        val languageCode = Locale.forLanguageTag(request.language).language.uppercase(Locale.US)
        val selected = uiState.selectedVoicesByLanguage[languageCode]
            ?: if (languageCode == "RU") uiState.selectedRussianVoice else uiState.selectedEnglishVoice
        val voice = engine.voices.orEmpty().firstOrNull { it.name == selected }
        if (voice != null) engine.voice = voice else engine.language = Locale.forLanguageTag(request.language)
        val id = UUID.randomUUID().toString()
        utteranceId = id
        speechContinuation = request.onFinished
        val result = engine.speak(request.text, TextToSpeech.QUEUE_FLUSH, null, id)
        if (result == TextToSpeech.ERROR) {
            updateState {
                copy(recognitionStatus = "Could not start text-to-speech; starting microphone recognition without audio.")
            }
            finishSpeech(id)
        }
    }

    private fun finishSpeech(id: String?) {
        if (id == null || id != utteranceId) return
        utteranceId = null
        val continuation = speechContinuation
        speechContinuation = null
        continuation?.invoke()
    }

    private fun cancelSpeech() {
        utteranceId = null
        speechContinuation = null
        pendingSpeech = null
        textToSpeech?.stop()
    }

    private fun cancelRecognition() {
        acousticVoiceMatcher?.cancel()
        finishRecognitionSupportCheck()
        val hadActiveAttempt = activeRecognitionAttemptId != null
        recognitionAttemptId++
        activeRecognitionAttemptId = null
        if (hadActiveAttempt) speechRecognizer?.cancel()
    }

    private fun stopPractice() {
        updateState {
            copy(
                isActive = false,
                isPaused = false,
                recognitionStatus = "Practice stopped.",
                feedback = "Choose Start to begin.",
            )
        }
        cancelRecognition()
        cancelSpeech()
        stopPracticeService()
        finishHistorySession()
    }

    private fun startPracticeService(): Boolean {
        if (practiceServiceStarted) return true
        return try {
            ContextCompat.startForegroundService(
                this,
                Intent(this, VoicePracticeService::class.java),
            )
            practiceServiceStarted = true
            true
        } catch (error: RuntimeException) {
            updateState {
                copy(recognitionStatus = "Could not start background voice practice: ${error.message}")
            }
            false
        }
    }

    private fun stopPracticeService() {
        if (!practiceServiceStarted) return
        stopService(Intent(this, VoicePracticeService::class.java))
        practiceServiceStarted = false
    }

    private fun createPracticeBackup(uri: Uri) {
        updateState { copy(backupStatus = "Creating backup...") }
        val executor = Executors.newSingleThreadExecutor()
        executor.execute {
            try {
                practiceDatabase.checkpoint()
                contentResolver.openOutputStream(uri, "w")?.use { output ->
                    PracticeBackup.create(
                        this,
                        getPreferences(MODE_PRIVATE),
                        output,
                    )
                } ?: error("Could not open the backup destination.")
                runOnUiThread {
                    updateState { copy(backupStatus = "Backup saved successfully.") }
                }
            } catch (error: Exception) {
                Log.e("PracticeBackup", "Could not create backup", error)
                runOnUiThread {
                    updateState {
                        copy(backupStatus = "Could not save backup: ${error.message ?: "unknown error"}")
                    }
                }
            } finally {
                executor.shutdown()
            }
        }
    }

    private fun restorePracticeBackup(uri: Uri) {
        stopPractice()
        stopPracticeService()
        updateState { copy(backupStatus = "Restoring backup...") }
        val executor = Executors.newSingleThreadExecutor()
        executor.execute {
            try {
                val backup = contentResolver.openInputStream(uri)?.use { input ->
                    practiceDatabase.close()
                    PracticeBackup.restore(this, input)
                } ?: error("Could not open the selected backup.")
                PracticeBackup.applyPreferences(getPreferences(MODE_PRIVATE), backup)
                runOnUiThread {
                    updateState { copy(backupStatus = "Backup restored. Restarting...") }
                    recreate()
                }
            } catch (error: Exception) {
                Log.e("PracticeBackup", "Could not restore backup", error)
                runCatching { practiceDatabase = PracticeDatabase(this) }
                runOnUiThread {
                    updateState {
                        copy(backupStatus = "Could not restore backup: ${error.message ?: "unknown error"}")
                    }
                }
            } finally {
                executor.shutdown()
            }
        }
    }

    private fun importPhrases() {
        openDocument.launch(arrayOf("text/*", "application/octet-stream"))
    }

    private val openDocument = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult
        runCatching {
            contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                ?: error("Could not open the selected file.")
        }.onSuccess { content ->
            runCatching { PhraseParser.parse(content) }
                .onSuccess { phrases ->
                    if (phrases.isEmpty()) {
                        updateState { copy(loadStatus = "The file contains no phrase pairs.") }
                    } else {
                        stopPractice()
                        updateState {
                            copy(
                                sourceText = content,
                                currentIndex = 0,
                                firstTryRating = FirstTryRating(),
                                reveal = null,
                                feedback = "Choose Start to begin.",
                                loadStatus = "File loaded. Phrases: ${phrases.size}. Tap Save List to use it next time.",
                            )
                        }
                    }
                }
                .onFailure { error ->
                    updateState { copy(loadStatus = "Could not load the list: ${error.message}") }
                }
        }.onFailure { error ->
            updateState { copy(loadStatus = "Could not read the file: ${error.message}") }
        }
    }

    private fun savePhrases(content: String) {
        runCatching { PhraseParser.parse(content) }
            .onSuccess { phrases ->
                if (phrases.isEmpty()) {
                    updateState { copy(loadStatus = "Add at least one phrase pair.") }
                    return
                }
                stopPractice()
                val savedQuestions = runCatching { practiceDatabase.replaceActiveQuestions(phrases) }
                    .onFailure { error ->
                        updateState { copy(loadStatus = "Could not save questions to the database: ${error.message}") }
                        return@onSuccess
                    }
                    .getOrNull() ?: return@onSuccess
                getPreferences(MODE_PRIVATE).edit().remove(PHRASES_KEY).apply()
                updateState {
                    copy(
                        sourceText = PhraseParser.format(savedQuestions),
                        currentIndex = 0,
                        firstTryRating = FirstTryRating(),
                        reveal = null,
                        loadStatus = "Questions saved to the database. Phrases: ${savedQuestions.size}.",
                        feedback = "Choose Start to begin.",
                    )
                }
            }
            .onFailure { error ->
                updateState { copy(loadStatus = "Could not save the list: ${error.message}") }
            }
    }

    private fun saveDictionaryQuestion(
        assetPath: String,
        hierarchyId: Long,
        questionId: Long?,
        question: Phrase,
    ): Boolean {
        return runCatching {
            if (questionId == null) {
                practiceDatabase.addQuestion(
                    prompt = question.prompt,
                    translation = question.translation,
                    cefr = question.cefr,
                    isWord = question.isWord,
                    hierarchyId = question.hierarchyId ?: hierarchyId,
                    frequency = question.frequency,
                    acceptedTranslations = question.acceptedTranslations,
                    active = question.active,
                    errorCount = question.errorCount,
                    passiveErrorCount = question.passiveErrorCount,
                )
            } else {
                check(
                    practiceDatabase.updateQuestion(
                        questionId = questionId,
                        prompt = question.prompt,
                        translation = question.translation,
                        acceptedTranslations = question.acceptedTranslations,
                        cefr = question.cefr,
                        isWord = question.isWord,
                        hierarchyId = question.hierarchyId,
                        active = question.active,
                        frequency = question.frequency,
                        errorCount = question.errorCount,
                        passiveErrorCount = question.passiveErrorCount,
                    ),
                ) {
                    "Question $questionId no longer exists."
                }
            }
        }.onSuccess {
            updateState { copy(dictionaryStatus = "${if (questionId == null) "Added" else "Saved"} question in $assetPath.") }
        }.onFailure { error ->
            updateState { copy(dictionaryStatus = "Could not save question in $assetPath: ${error.message}") }
        }.isSuccess
    }

    private fun deleteDictionaryQuestion(
        assetPath: String,
        hierarchyId: Long,
        questionId: Long,
    ): Boolean =
        runCatching {
            check(practiceDatabase.deleteQuestionFromHierarchy(questionId, hierarchyId)) {
                "Question $questionId no longer exists in this dictionary."
            }
        }.onSuccess {
            updateState {
                copy(
                    dictionaryStatus = "Deleted question from $assetPath.",
                    selectedQuestionCount = if (assetPath in selectedAssetPaths(assetHierarchy)) {
                        (selectedQuestionCount - 1).coerceAtLeast(0)
                    } else {
                        selectedQuestionCount
                    },
                )
            }
        }.onFailure { error ->
            updateState { copy(dictionaryStatus = "Could not delete question from $assetPath: ${error.message}") }
        }.isSuccess

    private fun loadDictionaryQuestionIds(
        hierarchyId: Long,
        testFilter: TestFilter?,
    ): List<Long> {
        val hierarchy = allAssetFiles(uiState.assetHierarchy).firstOrNull { it.id == hierarchyId }
        val passive = hierarchy?.let { file ->
            uiState.directionReversedByAssetPath[file.assetPath] == true &&
                dictionaryLanguageCode(file.assetPath) in setOf("EN", "DE")
        } == true
        return practiceDatabase.loadQuestionIdsForHierarchies(
            hierarchyIds = listOf(hierarchyId),
            passiveHierarchyIds = if (passive) listOf(hierarchyId) else emptyList(),
            testFilter = testFilter,
        )
    }

    private fun loadWordReportCount(
        hierarchyId: Long,
        passive: Boolean,
        words: Boolean,
        confidence: Int,
    ): Int = practiceDatabase.countEntriesMeetingConfidence(hierarchyId, passive, words, confidence)

    private fun loadHistory() {
        runCatching { practiceDatabase.loadHistory() }
            .onSuccess { sessions ->
                updateState {
                    copy(
                        historySessions = sessions,
                        historyDetails = emptyList(),
                        historyDetailTitle = "",
                        historyStatus = "",
                    )
                }
            }
            .onFailure { error ->
                updateState { copy(historyStatus = "Could not load history: ${error.message}") }
            }
    }

    private fun showHistoryDetails(sessionId: Long, firstTry: Boolean) {
        updateState {
            copy(
                historyDetails = emptyList(),
                historyDetailTitle = if (firstTry) {
                    "Correct on the first try"
                } else {
                    "Correct after one or more hints"
                },
                historyStatus = "Loading session details...",
            )
        }
        runCatching { practiceDatabase.loadCorrectQuestionDetails(sessionId, firstTry) }
            .onSuccess { details ->
                updateState {
                    copy(
                        historyDetails = details,
                        historyStatus = if (details.isEmpty()) {
                            "No questions were recorded in this category for the session."
                        } else {
                            ""
                        },
                    )
                }
            }
            .onFailure { error ->
                updateState { copy(historyStatus = "Could not load session details: ${error.message}") }
            }
    }

    private fun <T> recordHistoryChange(action: () -> T): T? {
        try {
            return action()
        } catch (error: SQLiteException) {
            updateState { copy(recognitionStatus = "History could not be saved: ${error.message}") }
            return null
        }
    }

    private fun finishHistorySession(): Long? {
        val sessionId = currentSessionId ?: return null
        currentSessionId = null
        recordHistoryChange { practiceDatabase.finishSession(sessionId) }
        return sessionId
    }

    private fun updateState(update: PracticeUiState.() -> PracticeUiState) {
        runOnUiThread {
            val previousState = uiState
            val stateWithQuestions = uiState.update()
            if (stateWithQuestions.currentIndex != previousState.currentIndex) {
                getPreferences(MODE_PRIVATE).edit()
                    .putInt(CURRENT_INDEX_KEY, stateWithQuestions.currentIndex)
                    .apply()
            }
            uiState = stateWithQuestions
        }
    }

    override fun onDestroy() {
        finishHistorySession()
        cancelSpeechCalibration()
        cancelRecognition()
        acousticVoiceMatcher?.close()
        cancelSpeech()
        stopPracticeService()
        speechRecognizer?.destroy()
        speechRecognizer = null
        textToSpeech?.shutdown()
        textToSpeech = null
        practiceDatabase.close()
        super.onDestroy()
    }

    companion object {
        private const val PHRASES_KEY = "voicePractice.phrases"
        private const val CURRENT_INDEX_KEY = "voicePractice.currentIndex"
        private const val FIRST_TRY_ATTEMPTED_KEY = "voicePractice.firstTryRating.attempted"
        private const val FIRST_TRY_CORRECT_KEY = "voicePractice.firstTryRating.correct"
        private const val RUSSIAN_VOICE_KEY = "voicePractice.russianVoice"
        private const val ENGLISH_VOICE_KEY = "voicePractice.englishVoice"
        private const val LEGACY_RUSSIAN_VOICE_KEY = "russianVoice"
        private const val LEGACY_ENGLISH_VOICE_KEY = "englishVoice"
        private const val RECOGNITION_LANGUAGE_KEY = "voicePractice.recognitionLanguage"
        private const val PRIMARY_RECOGNITION_LANGUAGE_KEY = "voicePractice.primaryRecognitionLanguage"
        private const val STUDY_RECOGNITION_LANGUAGE_KEY_PREFIX = "voicePractice.studyRecognitionLanguage"
        private const val STUDY_VOICE_KEY_PREFIX = "voicePractice.studyVoice"
        private const val OFFLINE_RECOGNITION_KEY = "voicePractice.offlineRecognition"
        private const val SEGMENTED_RECOGNITION_KEY = "voicePractice.segmentedRecognition"
        private const val RECOGNITION_COMPLETE_SILENCE_KEY = "voicePractice.recognitionCompleteSilenceHalfSeconds"
        private const val LEGACY_RECOGNITION_SILENCE_KEY = "voicePractice.answerCheckDelayHalfSeconds"
        private const val SPEECH_CALIBRATION_LANGUAGE_KEY = "voicePractice.speechCalibration.language"
        private const val SPEECH_CALIBRATION_OFFLINE_KEY = "voicePractice.speechCalibration.offline"
        private const val SPEECH_CALIBRATION_EXPECTED_KEY = "voicePractice.speechCalibration.expected"
        private const val SPEECH_CALIBRATION_RECOGNIZED_KEY = "voicePractice.speechCalibration.recognized"
        private const val SPEECH_CALIBRATION_MATCHED_KEY = "voicePractice.speechCalibration.matched"
        private const val SPEECH_CALIBRATION_TIMESTAMP_KEY = "voicePractice.speechCalibration.timestamp"
        private const val SPEECH_CALIBRATION_AVERAGE_RMS_KEY = "voicePractice.speechCalibration.averageRms"
        private const val SPEECH_CALIBRATION_PEAK_RMS_KEY = "voicePractice.speechCalibration.peakRms"
        private const val MAX_CALIBRATION_RMS_SAMPLES = 300
        private const val SPEECH_CALIBRATION_TIMEOUT_MILLIS = 30_000L
        private const val ACOUSTIC_MODE_KEY = "voicePractice.acousticAnswerMatching"
        private const val ACOUSTIC_TOLERANCE_KEY = "voicePractice.acousticTolerance"
        private const val ACOUSTIC_COMPENSATION_MFCC_KEY = "voicePractice.acousticCompensationMfcc"
        private const val ACOUSTIC_COMPENSATION_SPECTRUM_KEY = "voicePractice.acousticCompensationSpectrum"
        private const val ACOUSTIC_COMPENSATION_LANGUAGE_KEY = "voicePractice.acousticCompensationLanguage"
        private const val ACOUSTIC_COMPENSATION_VOICE_KEY = "voicePractice.acousticCompensationVoice"
        private const val ACOUSTIC_COMPENSATION_ENGINE_KEY = "voicePractice.acousticCompensationEngine"
        private const val ACOUSTIC_COMPENSATION_WORD_KEY = "voicePractice.acousticCompensationWord"
        private const val ACOUSTIC_COMPENSATION_PROFILE_KEY = "voicePractice.acousticCompensationProfile"
        private const val WORK_ON_MISTAKES_REPETITIONS_KEY = "voicePractice.workOnMistakesRepetitions"
        private const val WORK_ON_MISTAKES_THRESHOLD_KEY = "voicePractice.workOnMistakesThreshold"
        private const val SELECTED_ASSET_PATHS_KEY = "voicePractice.selectedAssetPaths"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VoicePracticeScreen(
    state: PracticeUiState,
    onHierarchyChanged: (List<HierarchyNode>) -> Unit,
    onStartPractice: (TestFilter?) -> Unit,
    onSelectTestFilter: (TestFilter?) -> Unit,
    onResetPractice: () -> Unit,
    onImport: () -> Unit,
    onSavePhrases: (String) -> Unit,
    onCreateBackup: () -> Unit,
    onRestoreBackup: () -> Unit,
    onChooseRussianVoice: (String) -> Unit,
    onChooseRecognitionLanguage: (String) -> Unit,
    onChooseStudyVoice: (String, String) -> Unit,
    onChooseStudyRecognitionLanguage: (String, String) -> Unit,
    onOfflineRecognitionChange: (Boolean) -> Unit,
    onSegmentedRecognitionChange: (Boolean) -> Unit,
    onRecognitionSilenceChange: (Int) -> Unit,
    onRunSpeechCalibration: (String) -> Unit,
    onCancelSpeechCalibration: () -> Unit,
    onClearSpeechCalibration: () -> Unit,
    onAcousticModeChange: (Boolean) -> Unit,
    onCompareAcousticWords: (String, String, Boolean) -> Unit,
    onAcousticToleranceChange: (Int) -> Unit,
    onAcousticInputChanged: (Boolean) -> Unit,
    onGenerateAcousticAudio: (String, Boolean) -> Unit,
    onRecordAcousticAudio: (String) -> Unit,
    onPlayAcousticAudio: (String, Boolean) -> Unit,
    onRecordCalibrationData: (String) -> Unit,
    onCalibrateAcousticCompensation: (String, String) -> Unit,
    onClearAcousticCompensation: () -> Unit,
    onMistakeRepetitionsChange: (Int) -> Unit,
    onMistakeThresholdChange: (Int) -> Unit,
    onOpenHistory: () -> Unit,
    onLoadWordReportCount: (Long, Boolean, Boolean, Int) -> Int,
    onSelectReportDictionary: (WordCefrReport, String) -> Unit,
    onLoadDictionaryQuestionIds: (Long, TestFilter?) -> List<Long>,
    onLoadDictionaryQuestion: (Long) -> Phrase?,
    onSaveDictionaryQuestion: (String, Long, Long?, Phrase) -> Boolean,
    onDeleteDictionaryQuestion: (String, Long, Long) -> Boolean,
    onToggleDictionaryDirection: (String) -> Unit,
    onShowHistoryDetails: (Long, Boolean) -> Unit,
    onLoadTestFilterSessions: (List<Long>) -> List<TestFilterSession>,
    onProgressBarViewCreated: (ManualProgressBarView) -> Unit,
    onProgressBarSurfaceReady: (ManualProgressBarView) -> Unit,
) {
    var editorOpen by remember { mutableStateOf(false) }
    var editorContent by remember(state.sourceText) { mutableStateOf(state.sourceText) }
    var menuExpanded by remember { mutableStateOf(false) }
    var settingsOpen by remember { mutableStateOf(false) }
    var historyOpen by remember { mutableStateOf(false) }
    var historyDetailOpen by remember { mutableStateOf(false) }
    var dictionaryOpen by remember { mutableStateOf(false) }
    var commandsOpen by remember { mutableStateOf(false) }
    var reportsOpen by remember { mutableStateOf(false) }
    var selectedWordReport by remember { mutableStateOf<WordCefrReport?>(null) }
    var restoreConfirmationOpen by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    var acousticReferenceWord by remember { mutableStateOf("") }
    var acousticComparisonWord by remember { mutableStateOf("") }
    var acousticGraphsOpen by remember { mutableStateOf(false) }
    var correctionDataOpen by remember { mutableStateOf(false) }
    var correctedAcousticGraphsOpen by remember { mutableStateOf(false) }
    var speechCalibrationPhrase by remember(state.savedSpeechCalibration?.expectedText) {
        mutableStateOf(state.savedSpeechCalibration?.expectedText.orEmpty())
    }
    val selectedDictionaryPaths = selectedAssetPaths(state.assetHierarchy).sorted()
    val filterStorageKey = remember(selectedDictionaryPaths) {
        "voicePractice.savedTestFilters.${selectedDictionaryPaths.joinToString("|")}"
    }
    var selectedTestFilter by remember(filterStorageKey) { mutableStateOf<TestFilter?>(null) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (settingsOpen || historyOpen || dictionaryOpen || historyDetailOpen || commandsOpen || reportsOpen) {
                    TextButton(onClick = {
                        when {
                            historyDetailOpen -> historyDetailOpen = false
                            dictionaryOpen -> dictionaryOpen = false
                            commandsOpen -> commandsOpen = false
                            reportsOpen && selectedWordReport != null -> selectedWordReport = null
                            reportsOpen -> reportsOpen = false
                            else -> {
                                historyOpen = false
                                settingsOpen = false
                            }
                        }
                    }) {
                        Text("Back", color = GreenDark)
                    }
                } else {
                    Box {
                        TextButton(onClick = { menuExpanded = true }) {
                            Text("☰", color = GreenDark)
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("Settings") },
                                onClick = {
                                    menuExpanded = false
                                    settingsOpen = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Commands") },
                                onClick = {
                                    menuExpanded = false
                                    commandsOpen = true
                                    settingsOpen = false
                                    historyOpen = false
                                    dictionaryOpen = false
                                    historyDetailOpen = false
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("History") },
                                onClick = {
                                    menuExpanded = false
                                    onOpenHistory()
                                    historyOpen = true
                                    historyDetailOpen = false
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Reports") },
                                onClick = {
                                    menuExpanded = false
                                    reportsOpen = true
                                    selectedWordReport = null
                                    settingsOpen = false
                                    historyOpen = false
                                    dictionaryOpen = false
                                    historyDetailOpen = false
                                    commandsOpen = false
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Dictionary") },
                                onClick = {
                                    menuExpanded = false
                                    dictionaryOpen = true
                                    historyOpen = false
                                    historyDetailOpen = false
                                },
                            )
                        }
                    }
                }
                Spacer(Modifier.width(6.dp))
                Text("Voice Practice", color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
            Text(
                text = when {
                    state.isActive -> "PRACTICE"
                    state.isPaused -> "PAUSED"
                    else -> state.currentQuestionDirection.uppercase(Locale.US)
                },
                color = if (state.isActive) GreenDark else Muted,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
            )
        }

        if (settingsOpen) {
            Text("Settings", color = Ink, fontSize = 28.sp, fontFamily = FontFamily.Serif)
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(18.dp),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Kicker("TRAINING")
                    Text("Practice list", color = Ink, fontSize = 22.sp, fontFamily = FontFamily.Serif)
                    Text(
                        "Add one Russian phrase per line, then | and its English translation. Add more | separated English translations to accept equivalent answers. Tabs can also separate fields.",
                        color = Muted,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                    )
                    Text(
                        state.loadStatus,
                        color = if (
                            state.loadStatus.startsWith("Could not") ||
                            state.loadStatus.startsWith("Phrase list error") ||
                            state.loadStatus.startsWith("The file contains no") ||
                            state.loadStatus.startsWith("Add at least")
                        ) Coral else GreenDark,
                        fontSize = 12.sp,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = onImport, modifier = Modifier.weight(1f)) {
                            Text("Import .txt")
                        }
                        Button(
                            onClick = { editorContent = state.sourceText; editorOpen = true },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = Green),
                        ) {
                            Text("Edit list")
                        }
                    }
                }
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(18.dp),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Kicker("VOICE")
                    Text("Speech settings", color = Ink, fontSize = 22.sp, fontFamily = FontFamily.Serif)
                    VoicePicker(
                        label = "Primary language speech voice · Russian",
                        voices = state.russianVoices,
                        selected = state.selectedRussianVoice,
                        onSelect = onChooseRussianVoice,
                    )
                    RecognitionLanguagePicker(
                        languages = recognitionLanguagesFor("RU", state.recognitionLanguages),
                        selected = state.selectedPrimaryRecognitionLanguage,
                        enabled = true,
                        onSelect = onChooseRecognitionLanguage,
                        label = "Primary language recognizer · Russian",
                    )
                    Text(
                        "Study-language speech and recognition settings are available by tapping a language folder in Dictionary.",
                        color = Muted,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Offline recognition", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Use only an installed on-device speech model.",
                                color = Muted,
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                            )
                        }
                        Switch(
                            checked = state.offlineRecognitionEnabled,
                            onCheckedChange = onOfflineRecognitionChange,
                        )
                    }
                    Text(
                        state.offlineRecognitionStatus,
                        color = if (state.offlineRecognitionStatus.startsWith("Offline recognition is ready")) GreenDark else Coral,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Microphone and recognition calibration", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Enter a phrase in the selected answer language. The test listens with the current online/offline recognizer, checks its result, and records the reported input level.",
                            color = Muted,
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                        )
                        OutlinedTextField(
                            value = speechCalibrationPhrase,
                            onValueChange = { speechCalibrationPhrase = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Phrase to speak · ${state.currentAnswerRecognitionLanguage}") },
                            singleLine = true,
                            enabled = !state.speechCalibrationRunning,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onRunSpeechCalibration(speechCalibrationPhrase) },
                                enabled = !state.isActive && !state.speechCalibrationRunning &&
                                    speechCalibrationPhrase.isNotBlank(),
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = Green),
                            ) {
                                Text("Calibrate")
                            }
                            if (state.speechCalibrationRunning) {
                                OutlinedButton(
                                    onClick = onCancelSpeechCalibration,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("Cancel")
                                }
                            }
                        }
                        if (state.speechCalibrationStatus.isNotBlank()) {
                            Text(
                                state.speechCalibrationStatus,
                                color = when {
                                    state.speechCalibrationRunning -> Muted
                                    state.speechCalibrationStatus.startsWith("Calibration passed") ||
                                        state.speechCalibrationStatus.startsWith("Saved calibration") -> GreenDark
                                    state.speechCalibrationStatus.startsWith("Calibration completed") -> Coral
                                    else -> Muted
                                },
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                            )
                        }
                        state.savedSpeechCalibration?.let { report ->
                            val averageLevel = report.metrics.averageRmsDb?.let {
                                "%.1f dB".format(Locale.US, it)
                            } ?: "unavailable"
                            val peakLevel = report.metrics.peakRmsDb?.let {
                                "%.1f dB".format(Locale.US, it)
                            } ?: "unavailable"
                            Text(
                                "Last result · ${formatHistoryDate(report.completedAtMillis, "yyyy-MM-dd HH:mm")} · " +
                                    "${report.language} · ${if (report.offline) "offline" else "online"} · " +
                                    "${if (report.matched) "passed" else "not matched"}\n" +
                                    "Expected: ${report.expectedText}\n" +
                                    "Recognized: ${report.recognizedText.ifBlank { "no result" }}\n" +
                                    "Input level: average $averageLevel, peak $peakLevel",
                                color = if (report.matched) GreenDark else Muted,
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                            )
                            OutlinedButton(
                                onClick = onClearSpeechCalibration,
                                enabled = !state.speechCalibrationRunning,
                            ) {
                                Text("Clear saved result")
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Segmented recognition", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Request segmented results when supported. Off by default for more reliable complete phrases.",
                                color = Muted,
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                            )
                        }
                        Switch(
                            checked = state.segmentedRecognitionEnabled,
                            onCheckedChange = onSegmentedRecognitionChange,
                        )
                    }
                    Text(state.voiceStatus, color = Muted, fontSize = 11.sp, lineHeight = 16.sp)
                }
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(18.dp),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Kicker("PRACTICE")
                    Text("Answer checking", color = Ink, fontSize = 22.sp, fontFamily = FontFamily.Serif)
                    Text(
                        "Answers are checked as soon as the speech service returns its final result. Adjust how long it waits for silence before finalizing speech.",
                        color = Muted,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Speech completion silence", color = Ink, fontSize = 13.sp)
                        Text(
                            String.format(Locale.US, "%.1f sec", state.recognitionCompleteSilenceHalfSeconds / 2f),
                            color = GreenDark,
                            fontSize = 13.sp,
                        )
                    }
                    Slider(
                        value = (state.recognitionCompleteSilenceHalfSeconds / 2).toFloat(),
                        onValueChange = { onRecognitionSilenceChange(it.roundToInt() * 2) },
                        valueRange = 0f..10f,
                        steps = 9,
                    )
                    Text(
                        "Passed to Android as the complete-silence length (0–10 sec, 1-sec steps).",
                        color = Muted,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Acoustic answer matching", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Compare microphone audio with a silent TTS-generated sound reference instead of using speech-to-text.",
                                color = Muted,
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                            )
                        }
                        Switch(
                            checked = state.acousticAnswerMatchingEnabled,
                            onCheckedChange = onAcousticModeChange,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Allowed sound difference", color = Ink, fontSize = 13.sp)
                        Text(state.acousticTolerance.toString(), color = GreenDark, fontSize = 13.sp)
                    }
                    Slider(
                        value = state.acousticTolerance.toFloat(),
                        onValueChange = { onAcousticToleranceChange(it.roundToInt()) },
                        valueRange = 0f..10f,
                        steps = 9,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("0 = exact match", color = Muted, fontSize = 10.sp)
                        Text("10 = most tolerance", color = Muted, fontSize = 10.sp)
                    }
                    Text(
                        "The slider is the maximum accepted sound-error score (0 is exact; higher values allow more difference).",
                        color = Muted,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                    )
                    Text("Acoustic comparison test", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = acousticReferenceWord,
                            onValueChange = {
                                acousticReferenceWord = it
                                acousticGraphsOpen = false
                                onAcousticInputChanged(true)
                            },
                            modifier = Modifier.weight(1f),
                            label = { Text("Reference word") },
                            singleLine = true,
                        )
                        OutlinedButton(
                            onClick = { onGenerateAcousticAudio(acousticReferenceWord, false) },
                            enabled = !state.isActive && !state.acousticTestEnabled &&
                                acousticReferenceWord.isNotBlank(),
                        ) {
                            Text("Generate audio")
                        }
                    }
                    if (state.acousticReferenceAudioReady) {
                        OutlinedButton(
                            onClick = { onPlayAcousticAudio(acousticReferenceWord, false) },
                            enabled = !state.isActive,
                        ) {
                            Text("Play reference")
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = acousticComparisonWord,
                            onValueChange = {
                                acousticComparisonWord = it
                                acousticGraphsOpen = false
                                onAcousticInputChanged(false)
                            },
                            modifier = Modifier.weight(1f),
                            label = { Text("Comparison word") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(
                                onDone = { focusManager.clearFocus() },
                            ),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { onGenerateAcousticAudio(acousticComparisonWord, true) },
                            enabled = !state.isActive && !state.acousticTestEnabled &&
                                acousticComparisonWord.isNotBlank(),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Generate audio")
                        }
                        OutlinedButton(
                            onClick = { onRecordAcousticAudio(acousticComparisonWord) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Record audio")
                        }
                    }
                    Text(
                        state.acousticCompensation?.let {
                            "Saved calibration for \"${it.word}\" (${it.language}, " +
                                "${it.voiceName ?: "default TTS voice"}, ${it.engineName ?: "default TTS engine"}): MFCC-DTW " +
                                "difference ${"%.1f".format(Locale.US, AcousticMatcher.errorScore(it.mfccDistance))}, " +
                                "spectral difference ${"%.1f".format(Locale.US, AcousticMatcher.errorScore(it.spectrumDistance))}."
                        } ?: "No calibration data is saved.",
                        color = if (state.acousticCompensation == null) Muted else GreenDark,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = {
                                acousticComparisonWord = acousticReferenceWord
                                onRecordCalibrationData(acousticReferenceWord)
                            },
                            enabled = !state.acousticTestEnabled &&
                                state.acousticReferenceAudioReady &&
                                acousticReferenceWord.isNotBlank(),
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = Green),
                        ) {
                            Text("Calibration")
                        }
                        Button(
                            onClick = {
                                onCalibrateAcousticCompensation(
                                    acousticReferenceWord,
                                    acousticComparisonWord,
                                )
                            },
                            enabled = !state.acousticTestEnabled &&
                                state.acousticReferenceAudioReady &&
                                state.acousticComparisonAudioReady &&
                                state.acousticComparisonUsesMicrophone &&
                                acousticReferenceWord.isNotBlank() &&
                                acousticReferenceWord.trim().equals(
                                    acousticComparisonWord.trim(),
                                    ignoreCase = true,
                                ),
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = GreenDark),
                        ) {
                            Text("Calibrate")
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = onClearAcousticCompensation,
                            enabled = !state.acousticTestEnabled && state.acousticCompensation != null,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Clear")
                        }
                    }
                    if (state.acousticComparisonAudioReady) {
                        OutlinedButton(
                            onClick = { onPlayAcousticAudio(acousticComparisonWord, true) },
                            enabled = !state.isActive,
                        ) {
                            Text("Play comparison audio")
                        }
                    }
                    Text(
                        "Calibration plays the reference audio from the first field and records your repetition into the second field. Calibrate separately to calculate and save correction data.",
                        color = Muted,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                    )
                    Text(
                        "Comparison is available after preparing the reference and comparison audio. " +
                            "Generate TTS audio or record the comparison word with the microphone.",
                        color = Muted,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = {
                                onCompareAcousticWords(
                                    acousticReferenceWord,
                                    acousticComparisonWord,
                                    true,
                                )
                            },
                            enabled = !state.acousticTestEnabled &&
                                state.acousticReferenceAudioReady &&
                                state.acousticComparisonAudioReady,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Compare corrected audio")
                        }
                        OutlinedButton(
                            onClick = {
                                onCompareAcousticWords(
                                    acousticReferenceWord,
                                    acousticComparisonWord,
                                    false,
                                )
                            },
                            enabled = !state.acousticTestEnabled &&
                                state.acousticReferenceAudioReady &&
                                state.acousticComparisonAudioReady,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Compare raw audio")
                        }
                    }
                    OutlinedButton(
                        onClick = { acousticGraphsOpen = true },
                        enabled = state.acousticGraphReferenceAudio != null &&
                            state.acousticGraphComparisonAudio != null,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("View audio graphs")
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { correctionDataOpen = true },
                            enabled = state.acousticCompensation != null,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("View correction data")
                        }
                        OutlinedButton(
                            onClick = { correctedAcousticGraphsOpen = true },
                            enabled = state.acousticGraphReferenceAudio != null &&
                                state.acousticGraphComparisonAudio != null &&
                                state.acousticComparisonUsesMicrophone &&
                                state.acousticCompensation != null,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("View corrected graphs")
                        }
                    }
                    if (state.acousticTestStatus.isNotBlank()) {
                        Text(
                            state.acousticTestStatus,
                            color = when {
                                state.acousticTestStatus.startsWith("Acoustic match") ||
                                    state.acousticTestStatus.startsWith("TTS audio match") -> GreenDark
                                state.acousticTestStatus.startsWith("Acoustic difference") ||
                                    state.acousticTestStatus.startsWith("TTS audio difference") ||
                                    state.acousticTestStatus.startsWith("Sound comparison failed") -> Coral
                                else -> Muted
                            },
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 22.sp,
                        )
                    }
                    if (acousticGraphsOpen) {
                        val referenceAudio = state.acousticGraphReferenceAudio
                        val comparisonAudio = state.acousticGraphComparisonAudio
                        if (referenceAudio != null && comparisonAudio != null) {
                            AcousticSpectrumDialog(
                                referenceAudio = referenceAudio,
                                comparisonAudio = comparisonAudio,
                                calibrationProfile = null,
                                onDismiss = { acousticGraphsOpen = false },
                            )
                        }
                    }
                    if (correctionDataOpen) {
                        state.acousticCompensation?.let { compensation ->
                            AcousticCorrectionDialog(
                                profile = compensation.calibrationProfile,
                                onDismiss = { correctionDataOpen = false },
                            )
                        }
                    }
                    if (correctedAcousticGraphsOpen) {
                        val referenceAudio = state.acousticGraphReferenceAudio
                        val comparisonAudio = state.acousticGraphComparisonAudio
                        val profile = state.acousticCompensation?.calibrationProfile
                        if (referenceAudio != null && comparisonAudio != null && profile != null) {
                            AcousticSpectrumDialog(
                                referenceAudio = referenceAudio,
                                comparisonAudio = comparisonAudio,
                                calibrationProfile = profile,
                                onDismiss = { correctedAcousticGraphsOpen = false },
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Work-on-mistakes multiplier", color = Ink, fontSize = 13.sp)
                        Text(state.workOnMistakeRepetitions.toString(), color = GreenDark, fontSize = 13.sp)
                    }
                    Slider(
                        value = state.workOnMistakeRepetitions.toFloat(),
                        onValueChange = { onMistakeRepetitionsChange(it.roundToInt()) },
                        valueRange = 0f..MAX_ERROR_INCREMENT.toFloat(),
                        steps = MAX_ERROR_INCREMENT - 1,
                    )
                    Text(
                        "Each question with errors appears this many times per round. Set to 0 to disable work on mistakes and error-based ordering; incorrect attempts remain in session history.",
                        color = Muted,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Start after unique questions with errors", color = Ink, fontSize = 13.sp)
                        Text(state.workOnMistakeThreshold.toString(), color = GreenDark, fontSize = 13.sp)
                    }
                    Slider(
                        value = state.workOnMistakeThreshold.toFloat(),
                        onValueChange = { onMistakeThresholdChange(it.roundToInt()) },
                        valueRange = 0f..MAX_MISTAKE_QUESTION_THRESHOLD.toFloat(),
                        steps = MAX_MISTAKE_QUESTION_THRESHOLD - 1,
                        track = { sliderState ->
                            SliderDefaults.Track(
                                sliderState = sliderState,
                                drawTick = { offset, color ->
                                    val fraction = offset.x / size.width
                                    val logicalFraction =
                                        if (layoutDirection == LayoutDirection.Ltr) fraction else 1f - fraction
                                    val tickValue =
                                        (logicalFraction * MAX_MISTAKE_QUESTION_THRESHOLD).roundToInt()
                                    if (tickValue % 10 == 0) {
                                        drawCircle(color, radius = 2.dp.toPx(), center = offset)
                                    }
                                },
                            )
                        },
                    )
                    Text(
                        "Set to 0 to disable work on mistakes. Otherwise, in the first practice iteration, switch when moving to the next question after this many different questions have been answered incorrectly. You can retry the current question first. Later work-on-mistakes rounds ignore this threshold and continue until no mistakes remain.",
                        color = Muted,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                    )
                }
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(18.dp),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Kicker("DATA")
                    Text("Backup and restore", color = Ink, fontSize = 22.sp, fontFamily = FontFamily.Serif)
                    Text(
                        "Save all dictionary rows, practice history, progress counters, selections and app settings to a backup file. Restoring replaces the current app data.",
                        color = Muted,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = onCreateBackup, modifier = Modifier.weight(1f)) {
                            Text("Save backup")
                        }
                        Button(
                            onClick = { restoreConfirmationOpen = true },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = Green),
                        ) {
                            Text("Restore")
                        }
                    }
                    if (restoreConfirmationOpen) {
                        AlertDialog(
                            onDismissRequest = { restoreConfirmationOpen = false },
                            title = { Text("Restore backup?") },
                            text = { Text("Current dictionary, history and settings will be replaced by the backup.") },
                            confirmButton = {
                                TextButton(onClick = {
                                    restoreConfirmationOpen = false
                                    onRestoreBackup()
                                }) {
                                    Text("Continue", color = Coral)
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { restoreConfirmationOpen = false }) {
                                    Text("Cancel", color = GreenDark)
                                }
                            },
                        )
                    }
                    if (state.backupStatus.isNotBlank()) {
                        Text(
                            state.backupStatus,
                            color = if (state.backupStatus.startsWith("Could not")) Coral else GreenDark,
                            fontSize = 12.sp,
                        )
                    }
                }
            }
            Text(
                "Phrase lists and voice settings are stored on this device. Online speech recognition may require an internet connection. Offline recognition requires Android 13 or later and an installed speech pack for the selected language. Text-to-speech may also require downloaded voices.",
                modifier = Modifier.padding(horizontal = 2.dp, vertical = 4.dp),
                color = Muted,
                fontSize = 11.sp,
                lineHeight = 16.sp,
            )
        } else if (commandsOpen) {
            VoiceCommandsScreen(
                languageFolders = dictionaryLanguageFolders(state.assetHierarchy),
            )
        } else if (dictionaryOpen) {
            AssetDictionaryScreen(
                assetHierarchy = state.assetHierarchy,
                status = state.dictionaryStatus.ifBlank { state.loadStatus },
                onHierarchyChanged = onHierarchyChanged,
                onLoadQuestionIds = onLoadDictionaryQuestionIds,
                onLoadQuestion = onLoadDictionaryQuestion,
                onSaveQuestion = onSaveDictionaryQuestion,
                onDeleteQuestion = onDeleteDictionaryQuestion,
                testFilter = selectedTestFilter,
                onToggleDirection = onToggleDictionaryDirection,
                state = state,
                onChooseStudyVoice = onChooseStudyVoice,
                onChooseStudyRecognitionLanguage = onChooseStudyRecognitionLanguage,
                onProgressBarViewCreated = onProgressBarViewCreated,
                onProgressBarSurfaceReady = onProgressBarSurfaceReady,
            )
        } else if (historyOpen) {
            if (historyDetailOpen) {
                HistoryQuestionDetails(
                    title = state.historyDetailTitle,
                    questions = state.historyDetails,
                    status = state.historyStatus,
                )
            } else {
                PracticeHistoryTable(
                    sessions = state.historySessions,
                    status = state.historyStatus,
                    onShowDetails = { sessionId, firstTry ->
                        onShowHistoryDetails(sessionId, firstTry)
                        historyDetailOpen = true
                    },
                )
            }
        } else if (reportsOpen) {
            WordCefrReportsScreen(
                report = selectedWordReport,
                dictionaries = allAssetFiles(state.assetHierarchy),
                savedDictionaries = state.reportDictionaryAssetPaths,
                onSelectReport = { selectedWordReport = it },
                onSelectDictionary = onSelectReportDictionary,
                onLoadWordCount = onLoadWordReportCount,
            )
        } else {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(18.dp),
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        val questionCount = state.activeQuestionCount.takeIf { it > 0 }
                            ?: state.selectedQuestionCount
                        val questionProgress = when {
                            questionCount <= 0 -> "0"
                            state.activeQuestionCount <= 0 -> "0 / $questionCount"
                            else -> "${(state.currentIndex + 1).coerceAtMost(questionCount)} / $questionCount"
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                "SELECTED QUESTIONS",
                                color = Muted,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(questionProgress, color = Ink, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text("FIRST-TRY CORRECT", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Text(
                                "${state.firstTryRating.percentage}%",
                                color = GreenDark,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                    LinearProgressIndicator(
                        progress = if (state.activeQuestionCount == 0) 0f else {
                            (state.currentIndex.toFloat() / state.activeQuestionCount).coerceIn(0f, 1f)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        color = Green,
                        trackColor = Line,
                    )
                    SelectionContainer {
                        Text(
                            text = state.currentQuestion?.prompt
                                ?: if (state.activeQuestionCount > 0 && state.currentIndex >= state.activeQuestionCount) "Practice complete"
                                else "Select questions in Dictionary",
                            modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                            color = Ink,
                            fontSize = 26.sp,
                            lineHeight = 32.sp,
                            fontFamily = FontFamily.Serif,
                        )
                    }
                    state.reveal?.let { answer ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Paper, RoundedCornerShape(12.dp))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Text("RECOGNIZED", color = Coral, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Text(answer.recognized.ifBlank { "Speech not recognized" }, color = Ink, fontSize = 16.sp)
                            Spacer(Modifier.height(4.dp))
                            Text("CORRECT TRANSLATION", color = Coral, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            SelectionContainer {
                                Text(
                                    answer.expected,
                                    color = Ink,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                    Text(
                        state.feedback,
                        color = when {
                            state.feedback.startsWith("Correct") || state.feedback.startsWith("You completed") -> GreenDark
                            state.reveal != null -> Coral
                            else -> Muted
                        },
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                    )
                    if (
                        state.loadStatus.startsWith("Loading dictionaries") ||
                        state.loadStatus.startsWith("Could not load asset dictionaries")
                    ) {
                        if (!state.dictionariesReady) {
                            ManualProgressIndicator(
                                modifier = Modifier.fillMaxWidth(),
                                onViewCreated = onProgressBarViewCreated,
                                onSurfaceReady = onProgressBarSurfaceReady,
                            )
                        }
                        Text(
                            state.loadStatus,
                            color = if (state.loadStatus.startsWith("Could not")) Coral else Muted,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                        )
                    }
                    if (state.recognitionStatus.isNotBlank()) {
                        Text(state.recognitionStatus, color = Muted, fontSize = 12.sp, lineHeight = 17.sp)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = { onStartPractice(selectedTestFilter) },
                            enabled = selectedAssetPaths(state.assetHierarchy).isNotEmpty() ||
                                state.practiceQuestionIds.isNotEmpty() ||
                                state.workOnMistakesAvailable ||
                                state.isPaused,
                            modifier = Modifier.weight(1f).height(50.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (state.isActive) GreenDark else Green,
                            ),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text(
                                when {
                                    state.isActive -> "Pause"
                                    state.isPaused -> "Resume"
                                    state.workOnMistakesAvailable -> "Work on mistakes"
                                    else -> "Start"
                                },
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        TestFilterButton(
                            storageKey = filterStorageKey,
                            selectedFilter = selectedTestFilter,
                            hierarchyIds = allAssetFiles(state.assetHierarchy)
                                .filter { it.assetPath in selectedDictionaryPaths }
                                .mapNotNull { it.id },
                            onSelectFilter = {
                                selectedTestFilter = it
                                onSelectTestFilter(it)
                            },
                            onLoadSessions = onLoadTestFilterSessions,
                        )
                        Button(
                            onClick = onResetPractice,
                            enabled = state.isActive || state.isPaused,
                            modifier = Modifier.weight(1f).height(50.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (state.isActive || state.isPaused) GreenDark else Color(0xFFE7E9E5),
                                contentColor = if (state.isActive || state.isPaused) Color.White else Muted,
                            ),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text(
                                "Reset",
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                    selectedTestFilter?.let { filter ->
                        Text(
                            "Test filter: ${filter.name}",
                            color = GreenDark,
                            fontSize = 12.sp,
                        )
                    }
                }
            }
        }
    }

    if (editorOpen) {
        AlertDialog(
            onDismissRequest = { editorOpen = false },
            title = { Text("Practice list") },
            text = {
                OutlinedTextField(
                    value = editorContent,
                    onValueChange = { editorContent = it },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 8,
                    maxLines = 14,
                    placeholder = { Text("Доброе утро. | Good morning.") },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onSavePhrases(editorContent)
                    editorOpen = false
                }) { Text("Save list") }
            },
            dismissButton = {
                TextButton(onClick = { editorOpen = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun AcousticSpectrumDialog(
    referenceAudio: PcmAudio,
    comparisonAudio: PcmAudio,
    calibrationProfile: AcousticCalibrationProfile?,
    onDismiss: () -> Unit,
) {
    val alignment = remember(referenceAudio, comparisonAudio, calibrationProfile) {
        AcousticMatcher.alignSpectrograms(referenceAudio, comparisonAudio, calibrationProfile)
    }
    val frameCount = alignment.referenceFrames.size
    val durationSeconds = frameCount * alignment.frameDurationSeconds
    val profiles = remember(alignment) {
        fun spectralProfile(frames: List<DoubleArray>): List<Float> {
            val energy = DoubleArray(frames.size) { frameIndex ->
                kotlin.math.sqrt(frames[frameIndex].sumOf { magnitude -> magnitude * magnitude })
            }
            val peak = energy.maxOrNull() ?: 0.0
            return energy.map { (it / peak.coerceAtLeast(1e-12)).toFloat() }
        }
        spectralProfile(alignment.referenceFrames) to spectralProfile(alignment.comparisonFrames)
    }
    val referenceColor = Color(0xFF1976D2)
    val comparisonColor = Color(0xFFD84343)

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = Color.White,
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    "Aligned spectral profiles",
                    color = Ink,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(12.dp).background(referenceColor, RoundedCornerShape(6.dp)))
                        Text(" Reference (1)", color = Ink, fontSize = 12.sp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(12.dp).background(comparisonColor, RoundedCornerShape(6.dp)))
                        Text(" Comparison recording (2)", color = Ink, fontSize = 12.sp)
                    }
                }
                Text(
                    "Time scale: ×${"%.3f".format(Locale.US, alignment.timeScale)}; " +
                        "offset: ${"%.3f".format(Locale.US, alignment.offsetFrames * alignment.frameDurationSeconds)} s; " +
                        "overlap area: ${"%.3f".format(Locale.US, alignment.overlapArea)}.",
                    color = Muted,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                )
                Canvas(modifier = Modifier.fillMaxWidth().height(220.dp)) {
                    val left = 36.dp.toPx()
                    val right = size.width - 8.dp.toPx()
                    val top = 8.dp.toPx()
                    val bottom = size.height - 18.dp.toPx()
                    for (step in 0..4) {
                        val y = top + (bottom - top) * step / 4
                        drawLine(Line, Offset(left, y), Offset(right, y), strokeWidth = 1.dp.toPx())
                    }
                    drawLine(Ink, Offset(left, top), Offset(left, bottom), strokeWidth = 1.5.dp.toPx())
                    drawLine(Ink, Offset(left, bottom), Offset(right, bottom), strokeWidth = 1.5.dp.toPx())

                    fun drawProfile(values: List<Float>, color: Color) {
                        val path = Path()
                        values.forEachIndexed { index, value ->
                            val x = left + (right - left) * index /
                                values.lastIndex.coerceAtLeast(1)
                            val y = bottom - (bottom - top) * value.coerceIn(0f, 1f)
                            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawPath(
                            path = path,
                            color = color,
                            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
                        )
                    }

                    drawProfile(profiles.first, referenceColor)
                    drawProfile(profiles.second, comparisonColor)
                }
                Text(
                    "X — time: 0–${"%.2f".format(Locale.US, durationSeconds)} s; " +
                        "Y — relative spectral energy, with peaks normalized to 1. " +
                        "Blue line — reference; red line — comparison recording.",
                    color = Muted,
                    fontSize = 11.sp,
                )
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                    Text("Close")
                }
            }
        }
    }
}

@Composable
private fun AcousticCorrectionDialog(
    profile: AcousticCalibrationProfile,
    onDismiss: () -> Unit,
) {
    val offsets = profile.spectrumOffsets
    val maxOffset = offsets.maxOf { kotlin.math.abs(it) }.coerceAtLeast(1e-9)
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = Color.White,
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    "Saved correction data",
                    color = Ink,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    "This spectral difference profile is added to the comparison recording before matching.",
                    color = Muted,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )
                Canvas(modifier = Modifier.fillMaxWidth().height(220.dp)) {
                    val left = 32.dp.toPx()
                    val right = size.width - 8.dp.toPx()
                    val top = 8.dp.toPx()
                    val bottom = size.height - 20.dp.toPx()
                    val middle = (top + bottom) / 2f
                    drawLine(Line, Offset(left, middle), Offset(right, middle), strokeWidth = 1.dp.toPx())
                    drawLine(Ink, Offset(left, top), Offset(left, bottom), strokeWidth = 1.5.dp.toPx())
                    val path = Path()
                    offsets.forEachIndexed { index, offset ->
                        val x = left + (right - left) * index / offsets.lastIndex.coerceAtLeast(1)
                        val y = middle - (bottom - top) / 2f * (offset / maxOffset).toFloat()
                        if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(
                        path = path,
                        color = Green,
                        style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
                Text(
                    "X — frequency bin (0–${offsets.lastIndex}); Y — additive correction. " +
                        "MFCC correction contains ${profile.mfccOffsets.size} coefficients.",
                    color = Muted,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                )
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                    Text("Close")
                }
            }
        }
    }
}

@Composable
private fun WordCefrReportsScreen(
    report: WordCefrReport?,
    dictionaries: List<HierarchyNode>,
    savedDictionaries: Map<String, String>,
    onSelectReport: (WordCefrReport) -> Unit,
    onSelectDictionary: (WordCefrReport, String) -> Unit,
    onLoadWordCount: (Long, Boolean, Boolean, Int) -> Int,
) {
    if (report == null) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Reports", color = Ink, fontSize = 28.sp, fontFamily = FontFamily.Serif)
            Text("Choose a vocabulary report.", color = Muted, fontSize = 13.sp)
            WordCefrReport.entries.forEach { item ->
                OutlinedButton(
                    onClick = { onSelectReport(item) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(item.title, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start)
                }
            }
        }
        return
    }

    val dictionaryOptions = remember(dictionaries) { dictionaries.filter { it.isFile && it.id != null } }
    var selectedHierarchyId by remember(report, dictionaryOptions, savedDictionaries) {
        val savedAssetPath = savedDictionaries[report.name]
        mutableStateOf(
            dictionaryOptions.firstOrNull { it.assetPath == savedAssetPath }?.id
                ?: dictionaryOptions.firstOrNull()?.id,
        )
    }
    var confidence by remember(report) { mutableStateOf(0) }
    var dictionaryMenuExpanded by remember { mutableStateOf(false) }
    var wordCount by remember(report, selectedHierarchyId, confidence) { mutableStateOf<Int?>(null) }
    var loadError by remember(report, selectedHierarchyId, confidence) { mutableStateOf<String?>(null) }

    LaunchedEffect(report, selectedHierarchyId, confidence) {
        val hierarchyId = selectedHierarchyId ?: return@LaunchedEffect
        try {
            wordCount = withContext(Dispatchers.IO) {
                onLoadWordCount(hierarchyId, report.passive, report.words, confidence)
            }
        } catch (error: Exception) {
            loadError = "Could not load report: ${error.message ?: error.javaClass.simpleName}"
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(report.title, color = Ink, fontSize = 28.sp, fontFamily = FontFamily.Serif)
        if (dictionaryOptions.isEmpty()) {
            Text("No dictionary files are available.", color = Muted, fontSize = 13.sp)
            return@Column
        }

        Text("Dictionary", color = Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Box {
            OutlinedButton(
                onClick = { dictionaryMenuExpanded = true },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    dictionaryOptions.firstOrNull { it.id == selectedHierarchyId }?.assetPath
                        ?: "Choose dictionary",
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Start,
                    maxLines = 1,
                )
            }
            DropdownMenu(
                expanded = dictionaryMenuExpanded,
                onDismissRequest = { dictionaryMenuExpanded = false },
            ) {
                dictionaryOptions.forEach { dictionary ->
                    DropdownMenuItem(
                        text = { Text(dictionary.assetPath) },
                        onClick = {
                            selectedHierarchyId = dictionary.id
                            onSelectDictionary(report, dictionary.assetPath)
                            dictionaryMenuExpanded = false
                        },
                    )
                }
            }
        }

        Text("Confidence: $confidence", color = Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Slider(
            value = confidence.toFloat(),
            onValueChange = { confidence = it.roundToInt() },
            valueRange = -10f..10f,
            steps = 19,
        )
        Text(
            "Counts ${if (report.words) "words" else "phrases"} with " +
                "${if (report.passive) "ERROR_COUNT_PASSIVE" else "ERROR_COUNT"} below $confidence.",
            color = Muted,
            fontSize = 11.sp,
        )

        when {
            loadError != null -> Text(loadError.orEmpty(), color = Coral, fontSize = 12.sp)
            wordCount == null -> Text("Loading report...", color = Muted, fontSize = 12.sp)
            else -> WordCefrChart(report, wordCount ?: 0)
        }
    }
}

@Composable
private fun WordCefrChart(report: WordCefrReport, entryCount: Int) {
    val chartHorizontalPadding = 12.dp
    val chartColors = listOf(
        Color(0xFF66BB6A),
        Color(0xFF9CCC65),
        Color(0xFFFDD835),
        Color(0xFFFB8C00),
        Color(0xFFE53935),
        Color(0xFF8E24AA),
    )
    val maximum = report.thresholds.last()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "$entryCount ${if (report.words) "words" else "phrases"} · estimated level ${report.levelFor(entryCount)}",
            color = Ink,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
        )
        androidx.compose.foundation.Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = chartHorizontalPadding)
                .height(34.dp),
        ) {
            val barHeight = size.height
            report.thresholds.forEachIndexed { index, upperBound ->
                val left = report.lowerBound(index).toFloat() / maximum * size.width
                val right = upperBound.toFloat() / maximum * size.width
                drawRect(
                    color = chartColors[index],
                    topLeft = androidx.compose.ui.geometry.Offset(left, 0f),
                    size = androidx.compose.ui.geometry.Size(right - left, barHeight),
                )
                if (index > 0) {
                    drawLine(
                        color = Color.White,
                        start = androidx.compose.ui.geometry.Offset(left, 0f),
                        end = androidx.compose.ui.geometry.Offset(left, barHeight),
                        strokeWidth = 2.dp.toPx(),
                    )
                }
            }
            val markerX = (entryCount.toFloat() / maximum).coerceIn(0f, 1f) * size.width
            drawLine(
                color = Ink,
                start = androidx.compose.ui.geometry.Offset(markerX, 0f),
                end = androidx.compose.ui.geometry.Offset(markerX, barHeight),
                strokeWidth = 3.dp.toPx(),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = chartHorizontalPadding),
        ) {
            WordCefrReport.levelNames.forEachIndexed { index, level ->
                val width = report.thresholds[index] - report.lowerBound(index)
                Column(
                    modifier = Modifier.weight(width.toFloat()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        level,
                        modifier = Modifier.fillMaxWidth(),
                        color = chartColors[index],
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = chartHorizontalPadding)
                .height(108.dp),
        ) {
            WordCefrReport.levelNames.forEachIndexed { index, _ ->
                val boundary = report.lowerBound(index)
                Text(
                    boundary.toString(),
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .offset(x = maxWidth * (boundary.toFloat() / maximum) - 54.dp)
                        .requiredSize(width = 108.dp, height = 21.dp)
                        .rotate(270f),
                    color = Muted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        if (entryCount > maximum) {
            Text(
                "${entryCount - maximum} ${if (report.words) "words" else "phrases"} above the C2 range (C2+).",
                color = GreenDark,
                fontSize = 12.sp,
            )
        }
    }
}

@Composable
private fun PracticeHistoryTable(
    sessions: List<PracticeSessionHistory>,
    status: String,
    onShowDetails: (Long, Boolean) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Practice history", color = Ink, fontSize = 28.sp, fontFamily = FontFamily.Serif)
        Text(
            "Correct answers exclude skipped and unanswered questions. Tap a first-try or retry count to inspect its questions.",
            color = Muted,
            fontSize = 13.sp,
            lineHeight = 19.sp,
        )
        if (status.isNotBlank()) Text(status, color = Coral, fontSize = 12.sp)
        if (sessions.isEmpty()) {
            Text("No completed practice sessions yet.", color = Muted, fontSize = 14.sp)
        } else {
            Column(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .background(Color.White, RoundedCornerShape(12.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HistoryCell("Date", 92.dp, header = true)
                    HistoryCell("Start", 80.dp, header = true)
                    HistoryCell("End", 80.dp, header = true)
                    HistoryCell("Seconds", 76.dp, header = true)
                    HistoryCell("Correct", 72.dp, header = true)
                    HistoryCell("First try", 92.dp, header = true)
                    HistoryCell("With hints", 92.dp, header = true)
                    HistoryCell("First try %", 88.dp, header = true)
                }
                sessions.forEach { session ->
                    Row(
                        modifier = Modifier.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        HistoryCell(formatHistoryDate(session.startedAt, "yyyy-MM-dd"), 92.dp)
                        HistoryCell(formatHistoryDate(session.startedAt, "HH:mm:ss"), 80.dp)
                        HistoryCell(formatHistoryDate(session.endedAt, "HH:mm:ss"), 80.dp)
                        HistoryCell(session.durationSeconds.toString(), 76.dp)
                        HistoryCell(session.correctCount.toString(), 72.dp)
                        TextButton(
                            onClick = { onShowDetails(session.id, true) },
                            enabled = session.firstTryCount > 0,
                            modifier = Modifier.width(92.dp),
                            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 4.dp),
                        ) {
                            Text(session.firstTryCount.toString(), color = GreenDark, textAlign = TextAlign.Center)
                        }
                        TextButton(
                            onClick = { onShowDetails(session.id, false) },
                            enabled = session.retryCount > 0,
                            modifier = Modifier.width(92.dp),
                            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 4.dp),
                        ) {
                            Text(session.retryCount.toString(), color = GreenDark, textAlign = TextAlign.Center)
                        }
                        HistoryCell("${session.firstTryPercentage}%", 88.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryQuestionDetails(
    title: String,
    questions: List<SessionQuestionDetail>,
    status: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, color = Ink, fontSize = 26.sp, fontFamily = FontFamily.Serif)
        Text(
            "ID, question text, CEFR level and number of hints shown.",
            color = Muted,
            fontSize = 13.sp,
        )
        if (questions.isEmpty()) {
            Text(
                status.ifBlank { "There are no questions in this category." },
                color = if (status.startsWith("Could not")) Coral else Muted,
                fontSize = 14.sp,
            )
        } else {
            Column(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .background(Color.White, RoundedCornerShape(12.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HistoryCell("Question ID", 84.dp, header = true)
                    HistoryCell("Question text", 250.dp, header = true)
                    HistoryCell("CEFR", 72.dp, header = true)
                    HistoryCell("Hints", 72.dp, header = true)
                }
                questions.forEach { question ->
                    Row(
                        modifier = Modifier.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        HistoryCell(question.id.toString(), 84.dp)
                        HistoryCell(question.text, 250.dp)
                        HistoryCell(question.cefr, 72.dp)
                        HistoryCell(question.tipsCount.toString(), 72.dp)
                    }
                }
            }
        }
    }
}

private fun buildAssetHierarchyTree(
    assetManager: AssetManager,
    baseDir: String = "dictionary",
    parentPath: String = "dictionary",
): List<HierarchyNode> {
    val roots = mutableListOf<HierarchyNode>()
    val entries = assetManager.list(baseDir).orEmpty()
    Log.d("SpeechVG_Assets", "AssetManager.list('$baseDir') = ${entries.toList()}")
    entries.sorted().forEach { name ->
        val path = if (baseDir.isEmpty()) name else "$baseDir/$name"
        val nested = assetManager.list(path).orEmpty()
        val assetPath = if (parentPath.isEmpty()) name else "$parentPath/$name"
        val node = if (nested.isNotEmpty()) {
            HierarchyNode(
                name = name,
                assetPath = assetPath,
                children = buildAssetHierarchyTree(assetManager, path, assetPath),
            )
        } else {
            HierarchyNode(name = name, assetPath = assetPath, isFile = true)
        }
        roots += node
    }
    return roots
}

private fun isDictionaryAsset(name: String): Boolean =
    name.endsWith(".txt", ignoreCase = true) || name.endsWith(".csv", ignoreCase = true)

private fun allAssetFiles(nodes: List<HierarchyNode>): List<HierarchyNode> =
    nodes.flatMap { node -> if (node.isFile) listOf(node) else allAssetFiles(node.children) }

private fun allAssetFilePaths(nodes: List<HierarchyNode>): Set<String> =
    allAssetFiles(nodes).mapTo(mutableSetOf()) { it.assetPath }

internal fun dictionaryLanguageCode(assetPath: String): String? {
    val parts = assetPath.split('/')
    val dictionaryIndex = parts.indexOf("dictionary")
    return parts.getOrNull(dictionaryIndex + 1)
        ?.takeIf { dictionaryIndex >= 0 && it.isNotBlank() }
        ?.uppercase(Locale.US)
}

private fun defaultRecognitionLanguage(languageCode: String): String = when (languageCode.uppercase(Locale.US)) {
    "DE" -> "de-DE"
    "RU" -> DEFAULT_PRIMARY_RECOGNITION_LANGUAGE
    else -> DEFAULT_RECOGNITION_LANGUAGE
}

private fun recognitionLanguagesFor(languageCode: String, allLanguages: List<String>): List<String> {
    val language = languageCode.lowercase(Locale.US)
    return (allLanguages.filter { Locale.forLanguageTag(it).language == language } +
        defaultRecognitionLanguage(languageCode)).distinct()
}

private fun isDictionaryLanguageFolder(node: HierarchyNode): Boolean =
    !node.isFile &&
        node.assetPath.split('/').let { parts ->
            val dictionaryIndex = parts.indexOf("dictionary")
            dictionaryIndex >= 0 && dictionaryIndex == parts.lastIndex - 1
        }

private fun dictionaryLanguageFolders(nodes: List<HierarchyNode>): List<HierarchyNode> =
    nodes.flatMap { node ->
        (if (isDictionaryLanguageFolder(node)) listOf(node) else emptyList()) +
            dictionaryLanguageFolders(node.children)
    }

private fun restrictSelectionToOneLanguage(paths: Set<String>): Set<String> {
    val selectedLanguages = paths.mapNotNull(::dictionaryLanguageCode).distinct().sorted()
    if (selectedLanguages.size <= 1) return paths
    val retainedLanguage = selectedLanguages.firstOrNull { it == "EN" } ?: selectedLanguages.first()
    return paths.filterTo(mutableSetOf()) { dictionaryLanguageCode(it) == retainedLanguage }
}

internal fun defaultAssetSelection(): Set<String> = emptySet()

internal fun errorCountIncrementForMistake(multiplier: Int, firstWrongAttempt: Boolean): Int =
    if (firstWrongAttempt) multiplier else 0

internal fun errorCountAdjustmentForCorrectAnswer(firstTry: Boolean, isWorkingOnMistakes: Boolean): Int =
    if (firstTry && !isWorkingOnMistakes) -1 else 0

internal fun selectedAssetPaths(nodes: List<HierarchyNode>): Set<String> =
    allAssetFiles(nodes).filter { it.selected }.mapTo(mutableSetOf()) { it.assetPath }

private fun applyAssetSelection(nodes: List<HierarchyNode>, selectedPaths: Set<String>): List<HierarchyNode> =
    nodes.map { node ->
        val children = applyAssetSelection(node.children, selectedPaths)
        if (node.isFile) {
            node.copy(
                selected = node.assetPath in selectedPaths,
                indeterminate = false,
            )
        } else {
            val selectedCount = children.count { it.selected }
            val partialCount = children.count { it.indeterminate }
            val allSelected = children.isNotEmpty() && selectedCount == children.size
            node.copy(
                children = children,
                selected = allSelected,
                indeterminate = !allSelected && (selectedCount > 0 || partialCount > 0),
            )
        }
    }

internal fun setAssetNodeChecked(
    nodes: List<HierarchyNode>,
    assetPath: String,
    checked: Boolean,
): List<HierarchyNode> {
    fun findNode(items: List<HierarchyNode>): HierarchyNode? =
        items.firstNotNullOfOrNull { node ->
            if (node.assetPath == assetPath) node else findNode(node.children)
        }
    val changed = findNode(nodes)
    if (changed == null) return nodes
    val subtreePaths = allAssetFilePaths(listOf(changed))
    val subtreeLanguages = subtreePaths.mapNotNull(::dictionaryLanguageCode).distinct()
    if (checked && subtreeLanguages.size > 1) return nodes
    val selectedPaths = selectedAssetPaths(nodes).toMutableSet()
    if (checked) {
        val language = subtreeLanguages.singleOrNull()
        if (language != null) {
            selectedPaths.retainAll { dictionaryLanguageCode(it) == language }
        }
        selectedPaths += subtreePaths
    } else {
        selectedPaths -= subtreePaths
    }
    return applyAssetSelection(nodes, selectedPaths)
}

@Composable
private fun HierarchyTreePicker(
    nodes: List<HierarchyNode>,
    onNodesChanged: (List<HierarchyNode>) -> Unit,
    onOpenFile: (HierarchyNode) -> Unit,
    onOpenLanguageFolder: (HierarchyNode) -> Unit,
    directionReversedByAssetPath: Map<String, Boolean>,
    primaryLanguageCode: String,
    onToggleDirection: (String) -> Unit,
    interactionsEnabled: Boolean,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        nodes.forEach { node ->
            HierarchyNodeRow(
                node = node,
                depth = 0,
                rootNodes = nodes,
                onChange = onNodesChanged,
                onOpenFile = onOpenFile,
                onOpenLanguageFolder = onOpenLanguageFolder,
                directionReversedByAssetPath = directionReversedByAssetPath,
                primaryLanguageCode = primaryLanguageCode,
                onToggleDirection = onToggleDirection,
                interactionsEnabled = interactionsEnabled,
            )
        }
    }
}

@Composable
private fun HierarchyNodeRow(
    node: HierarchyNode,
    depth: Int,
    rootNodes: List<HierarchyNode>,
    onChange: (List<HierarchyNode>) -> Unit,
    onOpenFile: (HierarchyNode) -> Unit,
    onOpenLanguageFolder: (HierarchyNode) -> Unit,
    directionReversedByAssetPath: Map<String, Boolean>,
    primaryLanguageCode: String,
    onToggleDirection: (String) -> Unit,
    interactionsEnabled: Boolean,
) {
    var showDirectionConfirmation by remember(node.assetPath) { mutableStateOf(false) }
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(Modifier.width((depth * 16).dp))
            TriStateCheckbox(
                state = when {
                    node.indeterminate -> ToggleableState.Indeterminate
                    node.selected -> ToggleableState.On
                    else -> ToggleableState.Off
                },
                onClick = {
                    onChange(setAssetNodeChecked(rootNodes, node.assetPath, !node.selected))
                },
                enabled = interactionsEnabled && allAssetFiles(listOf(node))
                    .mapNotNull { dictionaryLanguageCode(it.assetPath) }.distinct().size <= 1,
            )
            if (node.isFile) dictionaryLanguageCode(node.assetPath)?.let { studyLanguageCode ->
                val reversed = directionReversedByAssetPath[node.assetPath] == true
                val fromLanguage = if (reversed) studyLanguageCode else primaryLanguageCode
                val toLanguage = if (reversed) primaryLanguageCode else studyLanguageCode
                OutlinedButton(
                    onClick = { showDirectionConfirmation = true },
                    enabled = interactionsEnabled,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    border = BorderStroke(1.5.dp, DirectionPinkBorder),
                    shape = RoundedCornerShape(percent = 50),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = DirectionPink,
                        contentColor = DirectionPinkContent,
                    ),
                ) {
                    Text(
                        "$fromLanguage → $toLanguage",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.width(8.dp))
                if (showDirectionConfirmation) {
                    val nextFromLanguage = if (reversed) primaryLanguageCode else studyLanguageCode
                    val nextToLanguage = if (reversed) studyLanguageCode else primaryLanguageCode
                    val isPassiveVocabulary =
                        nextFromLanguage in setOf("EN", "DE") && nextToLanguage == "RU"
                    AlertDialog(
                        onDismissRequest = { showDirectionConfirmation = false },
                        title = { Text("Confirm study direction") },
                        text = {
                            Text(
                                "Switch to $nextFromLanguage → $nextToLanguage? " +
                                    "Statistics will accumulate for your " +
                                    "${if (isPassiveVocabulary) "passive" else "active"} vocabulary.",
                            )
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                showDirectionConfirmation = false
                                onToggleDirection(node.assetPath)
                            }) { Text("Confirm") }
                        },
                        dismissButton = {
                            TextButton(onClick = { showDirectionConfirmation = false }) {
                                Text("Cancel")
                            }
                        },
                    )
                }
            }
            Text(
                node.name,
                color = if (node.isFile) GreenDark else Ink,
                fontSize = 12.sp,
                modifier = Modifier
                    .weight(1f)
                    .clickable(
                        enabled = interactionsEnabled && (node.isFile || isDictionaryLanguageFolder(node)),
                    ) {
                        if (node.isFile) onOpenFile(node) else onOpenLanguageFolder(node)
                    },
            )
        }
        if (node.children.isNotEmpty()) {
            node.children.forEach { child ->
                HierarchyNodeRow(
                    child,
                    depth + 1,
                    rootNodes,
                    onChange,
                    onOpenFile,
                    onOpenLanguageFolder,
                    directionReversedByAssetPath,
                    primaryLanguageCode,
                    onToggleDirection,
                    interactionsEnabled,
                )
            }
        }
    }
}

@Composable
private fun ManualProgressIndicator(
    modifier: Modifier,
    onViewCreated: (ManualProgressBarView) -> Unit,
    onSurfaceReady: (ManualProgressBarView) -> Unit,
) {
    AndroidView(
        factory = { context ->
            ManualProgressBarView(context).also { view ->
                view.onSurfaceReady = { onSurfaceReady(view) }
                onViewCreated(view)
            }
        },
        update = onViewCreated,
        modifier = modifier.height(4.dp),
    )
}

@Composable
private fun AssetDictionaryScreen(
    assetHierarchy: List<HierarchyNode>,
    status: String,
    onHierarchyChanged: (List<HierarchyNode>) -> Unit,
    onLoadQuestionIds: (Long, TestFilter?) -> List<Long>,
    onLoadQuestion: (Long) -> Phrase?,
    onSaveQuestion: (String, Long, Long?, Phrase) -> Boolean,
    onDeleteQuestion: (String, Long, Long) -> Boolean,
    testFilter: TestFilter?,
    onToggleDirection: (String) -> Unit,
    state: PracticeUiState,
    onChooseStudyVoice: (String, String) -> Unit,
    onChooseStudyRecognitionLanguage: (String, String) -> Unit,
    onProgressBarViewCreated: (ManualProgressBarView) -> Unit,
    onProgressBarSurfaceReady: (ManualProgressBarView) -> Unit,
) {
    var openedFile by remember { mutableStateOf<HierarchyNode?>(null) }
    var openedLanguageFolder by remember { mutableStateOf<HierarchyNode?>(null) }
    var questionBeingEdited by remember { mutableStateOf<Phrase?>(null) }
    var questionEditorOpen by remember { mutableStateOf(false) }
    var addQuestionIsWord by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Dictionary", color = Ink, fontSize = 28.sp, fontFamily = FontFamily.Serif)
        Text(
            "Folders and files from app/src/main/assets (${allAssetFiles(assetHierarchy).size} files). Tap a file to open its dictionary.",
            color = Muted,
            fontSize = 13.sp,
            lineHeight = 19.sp,
        )
        ManualProgressIndicator(
            modifier = Modifier.fillMaxWidth(),
            onViewCreated = onProgressBarViewCreated,
            onSurfaceReady = onProgressBarSurfaceReady,
        )
        if (status.isNotBlank()) {
            Text(
                status,
                color = if (status.startsWith("Could not")) Coral else GreenDark,
                fontSize = 12.sp,
            )
        }
        HierarchyTreePicker(
            nodes = assetHierarchy,
            onNodesChanged = onHierarchyChanged,
            onOpenFile = { openedFile = it },
            onOpenLanguageFolder = { openedLanguageFolder = it },
            directionReversedByAssetPath = state.directionReversedByAssetPath,
            primaryLanguageCode = PRIMARY_LANGUAGE_CODE,
            onToggleDirection = onToggleDirection,
            interactionsEnabled = state.dictionariesReady,
        )
    }
    openedLanguageFolder?.let { folder ->
        val languageCode = folder.name.uppercase(Locale.US)
        val availableVoices = state.voicesByLanguage[languageCode].orEmpty()
        val selectedVoice = state.selectedVoicesByLanguage[languageCode]
            ?.takeIf { it in availableVoices }
            ?: availableVoices.firstOrNull().orEmpty()
        val recognitionOptions = recognitionLanguagesFor(languageCode, state.recognitionLanguages)
        val selectedRecognition = state.selectedStudyRecognitionLanguages[languageCode]
            ?.takeIf { it in recognitionOptions }
            ?: defaultRecognitionLanguage(languageCode)
        LanguageFolderSettingsDialog(
            languageCode = languageCode,
            voices = availableVoices,
            selectedVoice = selectedVoice,
            recognitionLanguages = recognitionOptions,
            selectedRecognitionLanguage = selectedRecognition,
            onChooseVoice = { onChooseStudyVoice(languageCode, it) },
            onChooseRecognitionLanguage = {
                onChooseStudyRecognitionLanguage(languageCode, it)
            },
            onDismiss = { openedLanguageFolder = null },
        )
    }
    openedFile?.let { file ->
        var questionIds by remember(file.assetPath) { mutableStateOf<List<Long>?>(null) }
        var fileLoadError by remember(file.assetPath) { mutableStateOf<String?>(null) }
        var refreshKey by remember(file.assetPath) { mutableStateOf(0) }
        var questionBeingDeleted by remember(file.assetPath) { mutableStateOf<Phrase?>(null) }
        val scope = rememberCoroutineScope()
        LaunchedEffect(file.id, refreshKey, testFilter) {
            val hierarchyId = file.id
            if (hierarchyId == null) {
                fileLoadError = "Could not load ${file.assetPath}: hierarchy ID is missing."
                questionIds = emptyList()
            } else {
                try {
                    questionIds = withContext(Dispatchers.IO) {
                        onLoadQuestionIds(hierarchyId, testFilter)
                    }
                    fileLoadError = null
                } catch (error: Exception) {
                    fileLoadError = "Could not load ${file.assetPath}: ${error.message}"
                }
            }
        }
        Dialog(onDismissRequest = {
            openedFile = null
            questionEditorOpen = false
        }) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = Color.White,
            ) {
                Column(
                    modifier = Modifier
                        .heightIn(max = 680.dp)
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            file.assetPath,
                            color = Ink,
                            fontSize = 20.sp,
                            fontFamily = FontFamily.Serif,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { openedFile = null }) { Text("Close") }
                    }
                    Text(
                        "Questions use the current practice order and selected test filter.",
                        color = Muted,
                        fontSize = 12.sp,
                    )
                    Button(
                        onClick = {
                            scope.launch {
                                try {
                                    val firstQuestionId = questionIds?.firstOrNull()
                                    addQuestionIsWord = firstQuestionId?.let { questionId ->
                                        withContext(Dispatchers.IO) {
                                            onLoadQuestion(questionId)
                                        }?.isWord ?: error("Question $questionId no longer exists.")
                                    } ?: false
                                    questionBeingEdited = null
                                    questionEditorOpen = true
                                } catch (error: Exception) {
                                    fileLoadError = "Could not determine the question type: ${error.message}"
                                }
                            }
                        },
                        enabled = questionIds != null,
                        colors = ButtonDefaults.buttonColors(containerColor = Green),
                    ) { Text("Add") }
                    fileLoadError?.let { error ->
                        Text(error, color = Coral, fontSize = 12.sp)
                    }
                    when {
                        questionIds == null && fileLoadError == null -> {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Text("Loading questions...", color = Muted, fontSize = 14.sp)
                        }
                        questionIds?.isEmpty() == true && fileLoadError == null ->
                            Text("This file contains no questions.", color = Muted, fontSize = 14.sp)
                    }
                    questionIds?.takeIf { it.isNotEmpty() }?.let { ids ->
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 420.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(ids, key = { "$refreshKey:$it" }) { questionId ->
                                AssetDictionaryQuestionRow(
                                    questionId = questionId,
                                    refreshKey = refreshKey,
                                    onLoadQuestion = onLoadQuestion,
                                    onEdit = { question ->
                                        questionBeingEdited = question
                                        questionEditorOpen = true
                                    },
                                    onDelete = { question -> questionBeingDeleted = question },
                                )
                            }
                        }
                    }
                    questionBeingDeleted?.let { question ->
                        AlertDialog(
                            onDismissRequest = { questionBeingDeleted = null },
                            title = { Text("Delete dictionary entry?") },
                            text = {
                                Text(
                                    "“${question.prompt}” will be removed from this dictionary and future practice. " +
                                        "Existing session history will be kept.",
                                )
                            },
                            confirmButton = {
                                TextButton(onClick = {
                                    val hierarchyId = file.id
                                    val questionId = question.questionId
                                    if (hierarchyId != null && questionId != null &&
                                        onDeleteQuestion(file.assetPath, hierarchyId, questionId)
                                    ) {
                                        questionBeingDeleted = null
                                        refreshKey += 1
                                    } else {
                                        fileLoadError = "Could not delete this dictionary entry."
                                    }
                                }) { Text("Delete") }
                            },
                            dismissButton = {
                                TextButton(onClick = { questionBeingDeleted = null }) { Text("Cancel") }
                            },
                        )
                    }
                }
            }
        }
        if (questionEditorOpen) {
            val isWord = questionBeingEdited?.isWord ?: addQuestionIsWord
            DictionaryQuestionDialog(
                question = questionBeingEdited,
                isWord = isWord,
                initialHierarchyId = file.id,
                onDismiss = { questionEditorOpen = false },
                onSave = { question ->
                    val hierarchyId = file.id
                    if (hierarchyId == null) return@DictionaryQuestionDialog false
                    val saved = onSaveQuestion(
                        file.assetPath,
                        hierarchyId,
                        questionBeingEdited?.questionId,
                        question,
                    )
                    if (saved) {
                        questionEditorOpen = false
                        refreshKey += 1
                    }
                    saved
                },
            )
        }
    }
}

@Composable
private fun AssetDictionaryQuestionRow(
    questionId: Long,
    refreshKey: Int,
    onLoadQuestion: (Long) -> Phrase?,
    onEdit: (Phrase) -> Unit,
    onDelete: (Phrase) -> Unit,
) {
    var question by remember(questionId, refreshKey) { mutableStateOf<Phrase?>(null) }
    var loadError by remember(questionId, refreshKey) { mutableStateOf<String?>(null) }
    LaunchedEffect(questionId, refreshKey) {
        try {
            question = withContext(Dispatchers.IO) {
                onLoadQuestion(questionId)
            } ?: error("Question $questionId no longer exists.")
        } catch (error: Exception) {
            loadError = "Could not load question $questionId: ${error.message}"
        }
    }
    val loadedQuestion = question
    when {
        loadError != null -> Text(loadError.orEmpty(), color = Coral, fontSize = 12.sp)
        loadedQuestion == null -> Text("Loading question...", color = Muted, fontSize = 13.sp)
        else -> Card(
            colors = CardDefaults.cardColors(containerColor = Paper),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onEdit(loadedQuestion) },
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(loadedQuestion.prompt, color = Ink, fontSize = 14.sp)
                Text(loadedQuestion.translation, color = Muted, fontSize = 13.sp)
                Text(
                    "Frequency ${loadedQuestion.frequency} · Errors " +
                        "${loadedQuestion.errorCount.takeUnless { it == PracticeDatabase.UNANSWERED_ERROR_COUNT } ?: "—"} · " +
                        "Passive errors " +
                        "${loadedQuestion.passiveErrorCount.takeUnless { it == PracticeDatabase.UNANSWERED_ERROR_COUNT } ?: "—"} · " +
                        loadedQuestion.cefr,
                    color = GreenDark,
                    fontSize = 12.sp,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = { onEdit(loadedQuestion) }) { Text("Edit") }
                    TextButton(onClick = { onDelete(loadedQuestion) }) { Text("Delete") }
                }
            }
        }
    }
}

@Composable
private fun DictionaryQuestionDialog(
    question: Phrase?,
    isWord: Boolean,
    initialHierarchyId: Long?,
    onDismiss: () -> Unit,
    onSave: (Phrase) -> Boolean,
) {
    var prompt by remember(question?.questionId, isWord) { mutableStateOf(question?.prompt.orEmpty()) }
    var translation by remember(question?.questionId, isWord) { mutableStateOf(question?.translation.orEmpty()) }
    var acceptedTranslations by remember(question?.questionId, isWord) {
        mutableStateOf(question?.acceptedTranslations?.joinToString(" | ").orEmpty())
    }
    var cefr by remember(question?.questionId, isWord) { mutableStateOf(question?.cefr ?: "A1") }
    var word by remember(question?.questionId, isWord) { mutableStateOf(question?.isWord ?: isWord) }
    var active by remember(question?.questionId, isWord) { mutableStateOf(question?.active ?: true) }
    var hierarchyId by remember(question?.questionId, isWord) {
        mutableStateOf((question?.hierarchyId ?: initialHierarchyId)?.toString().orEmpty())
    }
    var frequency by remember(question?.questionId, isWord) {
        mutableStateOf(question?.frequency?.toString() ?: "0")
    }
    var errorCount by remember(question?.questionId, isWord) {
        mutableStateOf(question?.errorCount?.toString() ?: PracticeDatabase.UNANSWERED_ERROR_COUNT.toString())
    }
    var passiveErrorCount by remember(question?.questionId, isWord) {
        mutableStateOf(question?.passiveErrorCount?.toString() ?: PracticeDatabase.UNANSWERED_ERROR_COUNT.toString())
    }
    var formError by remember(question?.questionId, isWord) { mutableStateOf<String?>(null) }
    var cefrManuallySelected by remember(question?.questionId, isWord) { mutableStateOf(question != null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (question == null) "Add ${if (isWord) "word" else "phrase"}" else "Edit ${if (isWord) "word" else "phrase"}") },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                question?.questionId?.let { id ->
                    Text("ID: $id (read-only)", color = Muted, fontSize = 12.sp)
                }
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    label = { Text(if (isWord) "Word" else "Phrase") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = frequency,
                    onValueChange = {
                        frequency = it
                        formError = null
                    },
                    label = { Text("Frequency") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = translation,
                    onValueChange = {
                        translation = it
                        if (question == null && !isWord && !cefrManuallySelected) {
                            cefr = CefrEstimator.estimate(it)
                        }
                    },
                    label = { Text("Translation") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = acceptedTranslations,
                    onValueChange = { acceptedTranslations = it; formError = null },
                    label = { Text("Accepted translations (separate with |)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("CEFR", color = Muted, modifier = Modifier.padding(end = 8.dp))
                    CEFRCefrPicker(
                        selected = cefr,
                        enabled = true,
                        onSelect = {
                            cefr = it
                            cefrManuallySelected = true
                        },
                    )
                }
                OutlinedTextField(
                    value = hierarchyId,
                    onValueChange = { hierarchyId = it; formError = null },
                    label = { Text("HIERARHY_ID (blank = none)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = errorCount,
                    onValueChange = { errorCount = it; formError = null },
                    label = { Text("ERROR_COUNT") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = passiveErrorCount,
                    onValueChange = { passiveErrorCount = it; formError = null },
                    label = { Text("ERROR_COUNT_PASSIVE") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("IS_WORD", color = Ink)
                    Switch(checked = word, onCheckedChange = { word = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("ACTIVE", color = Ink)
                    Switch(checked = active, onCheckedChange = { active = it })
                }
                Text(
                    "999999999 means unanswered for error counters.",
                    color = Muted,
                    fontSize = 11.sp,
                )
                formError?.let { Text(it, color = Coral, fontSize = 12.sp) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = prompt.isNotBlank() && translation.isNotBlank() && cefr in CefrEstimator.levels,
                onClick = {
                    val parsedHierarchyId = hierarchyId.takeIf(String::isNotBlank)?.toLongOrNull()
                    val parsedFrequency = frequency.toIntOrNull()
                    val parsedErrorCount = errorCount.toIntOrNull()
                    val parsedPassiveErrorCount = passiveErrorCount.toIntOrNull()
                    when {
                        hierarchyId.isNotBlank() && parsedHierarchyId == null ->
                            formError = "HIERARHY_ID must be a positive integer or blank."
                        parsedHierarchyId != null && parsedHierarchyId <= 0L ->
                            formError = "HIERARHY_ID must be a positive integer or blank."
                        parsedFrequency == null || parsedFrequency < 0 ->
                            formError = "Frequency must be a non-negative integer."
                        parsedErrorCount == null ||
                            parsedErrorCount !in 0..PracticeDatabase.UNANSWERED_ERROR_COUNT ->
                            formError = "ERROR_COUNT must be between 0 and ${PracticeDatabase.UNANSWERED_ERROR_COUNT}."
                        parsedPassiveErrorCount == null ||
                            parsedPassiveErrorCount !in 0..PracticeDatabase.UNANSWERED_ERROR_COUNT ->
                            formError = "ERROR_COUNT_PASSIVE must be between 0 and ${PracticeDatabase.UNANSWERED_ERROR_COUNT}."
                        else -> {
                            val parsedAcceptedTranslations = acceptedTranslations
                                .split('|')
                                .map(String::trim)
                                .filter(String::isNotEmpty)
                                .ifEmpty { listOf(translation.trim()) }
                            onSave(
                                Phrase(
                                    prompt = prompt.trim(),
                                    translation = translation.trim(),
                                    acceptedTranslations = parsedAcceptedTranslations,
                                    questionId = question?.questionId,
                                    cefr = cefr,
                                    isWord = word,
                                    frequency = checkNotNull(parsedFrequency),
                                    errorCount = checkNotNull(parsedErrorCount),
                                    passiveErrorCount = checkNotNull(parsedPassiveErrorCount),
                                    hierarchyId = parsedHierarchyId,
                                    active = active,
                                ),
                            )
                        }
                    }
                },
            ) {
                Text(if (question == null) "Add" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun CEFRCefrPicker(
    selected: String,
    enabled: Boolean,
    onSelect: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(
            onClick = { expanded = true },
            enabled = enabled,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
        ) {
            Text(selected)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            CefrEstimator.levels.forEach { level ->
                DropdownMenuItem(
                    text = { Text(level) },
                    onClick = {
                        onSelect(level)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
private fun HistoryCell(text: String, width: androidx.compose.ui.unit.Dp, header: Boolean = false) {
    Text(
        text = text,
        modifier = Modifier.width(width).padding(horizontal = 3.dp, vertical = 4.dp),
        color = if (header) GreenDark else Ink,
        fontSize = if (header) 11.sp else 12.sp,
        fontWeight = if (header) FontWeight.Bold else FontWeight.Normal,
        textAlign = TextAlign.Center,
    )
}

private fun formatHistoryDate(timestamp: Long, pattern: String): String =
    SimpleDateFormat(pattern, Locale.getDefault()).format(Date(timestamp))

internal fun recognitionCompleteSilenceMillis(halfSecondSteps: Int): Long =
    halfSecondSteps.coerceIn(0, MAX_RECOGNITION_COMPLETE_SILENCE_HALF_SECONDS).toLong() *
        RECOGNITION_COMPLETE_SILENCE_STEP_MILLIS

internal fun selectedRussianVoiceName(savedVoice: String?, availableVoices: List<String>): String =
    savedVoice?.takeIf { it in availableVoices }
        ?: availableVoices.firstOrNull { it.equals(DEFAULT_RUSSIAN_VOICE, ignoreCase = true) }
        ?: availableVoices.firstOrNull()
        ?: ""

internal fun recognitionResultsForFinalCallback(
    partialAlternatives: List<String>,
    finalAlternatives: List<String>,
    recognizedSegments: List<ArrayList<String>>,
): List<ArrayList<String>> {
    val alternatives = finalAlternatives.filter { it.isNotBlank() }
        .ifEmpty { partialAlternatives.filter { it.isNotBlank() } }
    return if (alternatives.isNotEmpty()) {
        listOf(ArrayList(alternatives))
    } else {
        recognizedSegments
    }
}

@Composable
private fun Kicker(text: String) {
    Text(text, color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
}

@Composable
private fun VoicePicker(
    label: String,
    voices: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, color = Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Box {
            OutlinedButton(
                onClick = { expanded = true },
                modifier = Modifier.fillMaxWidth(),
                enabled = voices.isNotEmpty(),
            ) {
                Text(
                    text = selected.ifEmpty { "Android default voice" },
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Start,
                    maxLines = 1,
                )
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                voices.forEach { voice ->
                    DropdownMenuItem(
                        text = { Text(voice) },
                        onClick = {
                            onSelect(voice)
                            expanded = false
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun LanguageFolderSettingsDialog(
    languageCode: String,
    voices: List<String>,
    selectedVoice: String,
    recognitionLanguages: List<String>,
    selectedRecognitionLanguage: String,
    onChooseVoice: (String) -> Unit,
    onChooseRecognitionLanguage: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = Color.White,
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    "${Locale(languageCode.lowercase(Locale.US)).getDisplayLanguage(Locale.ENGLISH)} settings",
                    color = Ink,
                    fontSize = 22.sp,
                    fontFamily = FontFamily.Serif,
                )
                VoicePicker(
                    label = "$languageCode speech voice",
                    voices = voices,
                    selected = selectedVoice,
                    onSelect = onChooseVoice,
                )
                RecognitionLanguagePicker(
                    languages = recognitionLanguages,
                    selected = selectedRecognitionLanguage,
                    enabled = true,
                    onSelect = onChooseRecognitionLanguage,
                    label = "$languageCode recognizer",
                )
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.End),
                ) { Text("Done", color = GreenDark) }
            }
        }
    }
}

@Composable
private fun VoiceCommandsScreen(languageFolders: List<HierarchyNode>) {
    var selectedCommand by remember { mutableStateOf<VoiceCommandDescription?>(null) }
    var selectedLanguage by remember { mutableStateOf<HierarchyNode?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Commands", color = Ink, fontSize = 28.sp, fontFamily = FontFamily.Serif)
        when {
            selectedCommand == null -> {
                Text("Choose a command group.", color = Muted, fontSize = 13.sp)
                voiceCommandDescriptions.forEach { command ->
                    OutlinedButton(
                        onClick = { selectedCommand = command },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(command.englishName, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start)
                    }
                }
            }
            selectedLanguage == null -> {
                TextButton(onClick = { selectedCommand = null }) { Text("Back", color = GreenDark) }
                Text("Choose the dictionary language.", color = Muted, fontSize = 13.sp)
                languageFolders.forEach { folder ->
                    OutlinedButton(
                        onClick = { selectedLanguage = folder },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(folder.name, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start)
                    }
                }
            }
            else -> {
                TextButton(onClick = { selectedLanguage = null }) { Text("Back", color = GreenDark) }
                val command = checkNotNull(selectedCommand)
                val languageCode = checkNotNull(selectedLanguage).name.uppercase(Locale.US)
                Text(
                    "${command.englishName} · $languageCode",
                    color = Ink,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                val synonyms = command.synonymsByLanguage[languageCode].orEmpty()
                if (synonyms.isEmpty()) {
                    Text("No command synonyms are defined for this language yet.", color = Muted, fontSize = 13.sp)
                } else {
                    synonyms.forEach { synonym ->
                        Text(
                            "QUESTIONS $synonym",
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Paper, RoundedCornerShape(10.dp))
                                .padding(12.dp),
                            color = Ink,
                            fontSize = 14.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecognitionLanguagePicker(
    languages: List<String>,
    selected: String,
    enabled: Boolean,
    onSelect: (String) -> Unit,
    label: String = "Recognition language",
) {
    var expanded by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, color = Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Box {
            OutlinedButton(
                onClick = { expanded = true },
                modifier = Modifier.fillMaxWidth(),
                enabled = enabled && languages.isNotEmpty(),
            ) {
                Text(
                    text = recognitionLanguageLabel(selected),
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Start,
                    maxLines = 1,
                )
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                languages.forEach { language ->
                    DropdownMenuItem(
                        text = { Text(recognitionLanguageLabel(language)) },
                        onClick = {
                            onSelect(language)
                            expanded = false
                        },
                    )
                }
            }
        }
    }
}

private fun recognitionLanguageLabel(languageTag: String): String {
    val displayName = Locale.forLanguageTag(languageTag)
        .getDisplayName(Locale.ENGLISH)
        .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ENGLISH) else it.toString() }
    return "$displayName · $languageTag"
}
