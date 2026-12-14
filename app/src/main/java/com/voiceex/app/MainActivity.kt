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
import android.provider.OpenableColumns
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import java.util.Locale
import java.text.SimpleDateFormat
import java.util.Date
import java.util.UUID
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.Executors
import kotlin.math.roundToInt
import android.util.Log
import androidx.compose.foundation.text.selection.SelectionContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.speech.RecognitionPart
import org.json.JSONObject
import org.vosk.LibVosk
import org.vosk.LogLevel as VoskLogLevel
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener as VoskRecognitionListener
import org.vosk.android.SpeechService

private val Paper = Color(0xFFF4F6F1)
private val Ink = Color(0xFF1C2926)
private val Muted = Color(0xFF74817B)
private val Green = Color(0xFF15765F)
private val GreenDark = Color(0xFF105B49)
private val Coral = Color(0xFFC85C47)
private val Line = Color(0xFFDCE3DC)
private const val DEFAULT_RECOGNITION_LANGUAGE = "en-US"
private const val DEFAULT_PRIMARY_RECOGNITION_LANGUAGE = "ru-RU"
private const val STARTUP_DIAGNOSTICS_TAG = "VoiceExStartupDiag"
private const val WHISPER_DIAGNOSTICS_TAG = "VoiceExWhisperDiag"
private const val VOSK_DIAGNOSTICS_TAG = "VoiceExVoskDiag"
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
    val whisperRecognitionEnabled: Boolean = false,
    val whisperConfirmationEnabled: Boolean = false,
    val voskRecognitionEnabled: Boolean = false,
    val voskConfirmationEnabled: Boolean = false,
    val selectedVoskModelId: String = VoskModelCatalog.DEFAULT_MODEL_ID,
    val installedVoskModelIds: Set<String> = emptySet(),
    val voskModelStatus: String = "Модель Vosk включена в приложение.",
    val voskDownloadingModelId: String? = null,
    val voskDownloadProgress: Float? = null,
    val selectedWhisperModelId: String = WhisperModelCatalog.DEFAULT_MODEL_ID,
    val installedWhisperModelIds: Set<String> = setOf(WhisperModelCatalog.DEFAULT_MODEL_ID),
    val whisperModelName: String = "Base · мультиязычная",
    val customWhisperModelName: String? = null,
    val whisperModelStatus: String = "Модель включена в приложение.",
    val whisperDownloadingModelId: String? = null,
    val whisperDownloadProgress: Float? = null,
    val voiceStatus: String = "Loading voices...",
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
    private var textToSpeech: TextToSpeech? = null
    private val whisperEngine = WhisperEngine()
    private val whisperExecutor = Executors.newSingleThreadExecutor()
    private val whisperModelExecutor = Executors.newSingleThreadExecutor()
    private val voskEngine = VoskEngine()
    private val voskExecutor = Executors.newSingleThreadExecutor()
    private val voskModelExecutor = Executors.newSingleThreadExecutor()
    @Volatile
    private var bundledVoskModelPreparing = false
    @Volatile
    private var voskAttemptId = android.os.SystemClock.elapsedRealtimeNanos()
    @Volatile
    private var voskSpeechService: SpeechService? = null
    @Volatile
    private var voskRecognizer: Recognizer? = null
    private var whisperAudioRecorder: WhisperAudioRecorder? = null
    @Volatile
    private var whisperAttemptId = android.os.SystemClock.elapsedRealtimeNanos()
    private var bundledWhisperModelPreparing = false
    private var whisperProgressTicker: Runnable? = null
    @Volatile
    private var whisperInferenceStarted = false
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

    private val whisperModelPicker =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) importWhisperModel(uri)
        }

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
        if (granted) beginPrompt()
        else updateState {
            copy(recognitionStatus = "Allow microphone access in Android settings to speak your translation.")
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
            timedStartupStep("load_model_settings") {
                loadSavedWhisperSettings()
                loadSavedVoskSettings()
            }
            loadSavedReportDictionaries()
            loadSavedSegmentedRecognition()
            loadSavedRecognitionCompleteSilence()
        }
        logStartupPhase(
            "recognition_mode",
            " offline=${uiState.offlineRecognitionEnabled}" +
                " whisper=${uiState.whisperRecognitionEnabled}" +
                " vosk=${uiState.voskRecognitionEnabled}",
        )
        LibVosk.setLogLevel(VoskLogLevel.WARNINGS)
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
                                when {
                                    uiState.isActive -> pausePractice()
                                    uiState.isPaused -> resumePractice()
                                    uiState.workOnMistakesAvailable -> startWorkOnMistakes(lastCompletedSessionId)
                                    else -> requestMicrophoneAndStart(testFilter)
                                }
                            },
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
                            onWhisperRecognitionChange = ::saveWhisperRecognition,
                            onWhisperConfirmationChange = ::saveWhisperConfirmation,
                            onSelectWhisperModel = ::selectWhisperModel,
                            onDownloadWhisperModel = ::downloadWhisperModel,
                            onImportWhisperModel = { whisperModelPicker.launch(arrayOf("*/*")) },
                            onVoskRecognitionChange = ::saveVoskRecognition,
                            onVoskConfirmationChange = ::saveVoskConfirmation,
                            onSelectVoskModel = ::selectVoskModel,
                            onDownloadVoskModel = ::downloadVoskModel,
                            onSegmentedRecognitionChange = ::saveSegmentedRecognition,
                            onRecognitionSilenceChange = ::saveRecognitionCompleteSilence,
                            onMistakeRepetitionsChange = ::saveMistakeRepetitions,
                            onMistakeThresholdChange = ::saveMistakeThreshold,
                            onOpenHistory = ::loadHistory,
                            onLoadWordReportCount = ::loadWordReportCount,
                            onSelectReportDictionary = ::saveReportDictionary,
                            onLoadDictionaryQuestionIds = ::loadDictionaryQuestionIds,
                            onLoadDictionaryQuestion = { questionId -> practiceDatabase.loadQuestion(questionId) },
                            onSaveDictionaryQuestion = ::saveDictionaryQuestion,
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
                SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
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

    private fun loadSavedWhisperSettings() {
        val preferences = getPreferences(MODE_PRIVATE)
        val customModel = preferences.getString(WHISPER_MODEL_PATH_KEY, null)
            ?.let(::File)
            ?.takeIf { it.isFile && it.length() >= MINIMUM_WHISPER_MODEL_BYTES }
        val installedModels = WhisperModelCatalog.models
            .filter { it.bundled || isWhisperModelInstalled(it) }
            .map { it.id }
            .toMutableSet()
            .apply {
                if (customModel != null) add(WhisperModelCatalog.CUSTOM_MODEL_ID)
            }
        val savedModelId = preferences.getString(WHISPER_SELECTED_MODEL_KEY, null)
            ?: if (customModel != null) WhisperModelCatalog.CUSTOM_MODEL_ID else WhisperModelCatalog.DEFAULT_MODEL_ID
        val selectedModelId = savedModelId.takeIf { it in installedModels }
            ?: WhisperModelCatalog.DEFAULT_MODEL_ID
        val selectedModel = WhisperModelCatalog.find(selectedModelId)
        uiState = uiState.copy(
            whisperRecognitionEnabled = preferences.getBoolean(WHISPER_RECOGNITION_KEY, false),
            whisperConfirmationEnabled = preferences.getBoolean(WHISPER_CONFIRMATION_KEY, false),
            selectedWhisperModelId = selectedModelId,
            installedWhisperModelIds = installedModels,
            customWhisperModelName = preferences.getString(WHISPER_MODEL_NAME_KEY, null)
                ?.takeIf { customModel != null },
            whisperModelName = if (selectedModelId == WhisperModelCatalog.CUSTOM_MODEL_ID) {
                preferences.getString(WHISPER_MODEL_NAME_KEY, null) ?: "Пользовательская модель"
            } else {
                selectedModel?.title ?: "Base · мультиязычная"
            },
            whisperModelStatus = if (selectedModelId == WhisperModelCatalog.CUSTOM_MODEL_ID) {
                "Пользовательская модель готова."
            } else if (selectedModel?.bundled == true) {
                "Модель включена в приложение."
            } else {
                "Модель загружена на устройство."
            },
        )
    }

    private fun loadSavedVoskSettings() {
        val preferences = getPreferences(MODE_PRIVATE)
        val installedModels = VoskModelCatalog.models
            .filter { VoskModelInstaller.isInstalled(voskModelFile(it)) }
            .map { it.id }
            .toSet()
        val selectedModelId = preferences.getString(
            VOSK_SELECTED_MODEL_KEY,
            VoskModelCatalog.DEFAULT_MODEL_ID,
        )?.takeIf { VoskModelCatalog.find(it) != null } ?: VoskModelCatalog.DEFAULT_MODEL_ID
        val selectedModel = VoskModelCatalog.find(selectedModelId)
        val voskEnabled = preferences.getBoolean(VOSK_RECOGNITION_KEY, false)
        if (voskEnabled) {
            preferences.edit()
                .putBoolean(WHISPER_RECOGNITION_KEY, false)
                .putBoolean(OFFLINE_RECOGNITION_KEY, false)
                .apply()
        }
        uiState = uiState.copy(
            voskRecognitionEnabled = voskEnabled,
            voskConfirmationEnabled = preferences.getBoolean(VOSK_CONFIRMATION_KEY, false),
            whisperRecognitionEnabled = if (voskEnabled) false else uiState.whisperRecognitionEnabled,
            offlineRecognitionEnabled = if (voskEnabled) false else uiState.offlineRecognitionEnabled,
            selectedVoskModelId = selectedModelId,
            installedVoskModelIds = installedModels,
            voskModelStatus = when {
                selectedModelId in installedModels ->
                    "${selectedModel?.title} подготовлена."
                selectedModel?.bundled == true && findBundledVoskAssetRoot(
                    selectedModel.bundledAssetPath.orEmpty(),
                ) != null ->
                    "Модель Vosk включена в приложение и будет подготовлена при первом запуске."
                selectedModel?.bundled == true ->
                    "Не найдены файлы модели в app/src/main/assets/${selectedModel.bundledAssetPath}."
                else -> "Модель Vosk будет скачана при первом запуске режима."
            },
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

    private fun saveWhisperRecognition(enabled: Boolean) {
        getPreferences(MODE_PRIVATE).edit()
            .putBoolean(WHISPER_RECOGNITION_KEY, enabled)
            .putBoolean(VOSK_RECOGNITION_KEY, if (enabled) false else uiState.voskRecognitionEnabled)
            .putBoolean(OFFLINE_RECOGNITION_KEY, if (enabled) false else uiState.offlineRecognitionEnabled)
            .apply()
        updateState {
            copy(
                whisperRecognitionEnabled = enabled,
                voskRecognitionEnabled = if (enabled) false else voskRecognitionEnabled,
                offlineRecognitionEnabled = if (enabled) false else offlineRecognitionEnabled,
            )
        }
        restartActiveRecognition()
    }

    private fun saveWhisperConfirmation(enabled: Boolean) {
        getPreferences(MODE_PRIVATE).edit().putBoolean(WHISPER_CONFIRMATION_KEY, enabled).apply()
        updateState { copy(whisperConfirmationEnabled = enabled) }
        restartActiveRecognition()
    }

    private fun saveVoskRecognition(enabled: Boolean) {
        getPreferences(MODE_PRIVATE).edit()
            .putBoolean(VOSK_RECOGNITION_KEY, enabled)
            .putBoolean(WHISPER_RECOGNITION_KEY, if (enabled) false else uiState.whisperRecognitionEnabled)
            .putBoolean(OFFLINE_RECOGNITION_KEY, if (enabled) false else uiState.offlineRecognitionEnabled)
            .apply()
        updateState {
            copy(
                voskRecognitionEnabled = enabled,
                whisperRecognitionEnabled = if (enabled) false else whisperRecognitionEnabled,
                offlineRecognitionEnabled = if (enabled) false else offlineRecognitionEnabled,
            )
        }
        if (enabled) {
            val model = VoskModelCatalog.find(uiState.selectedVoskModelId)
            if (model?.bundled == true) {
                prepareBundledVoskModel(model)
            } else if (model != null && !VoskModelInstaller.isInstalled(voskModelFile(model))) {
                downloadVoskModel(model.id)
            }
        }
        restartActiveRecognition()
    }

    private fun saveVoskConfirmation(enabled: Boolean) {
        getPreferences(MODE_PRIVATE).edit().putBoolean(VOSK_CONFIRMATION_KEY, enabled).apply()
        updateState { copy(voskConfirmationEnabled = enabled) }
        restartActiveRecognition()
    }

    private fun voskModelFile(model: VoskModelOption): File =
        File(File(filesDir, VOSK_MODELS_DIRECTORY), model.id)

    private fun findBundledVoskAssetRoot(assetPath: String): String? {
        val entries = assets.list(assetPath).orEmpty()
        if ("am" in entries && "final.mdl" in assets.list("$assetPath/am").orEmpty()) {
            return assetPath
        }
        for (entry in entries) {
            val childPath = "$assetPath/$entry"
            if (assets.list(childPath).orEmpty().isNotEmpty()) {
                findBundledVoskAssetRoot(childPath)?.let { return it }
            }
        }
        return null
    }

    private fun copyBundledVoskAssets(assetPath: String, destination: File) {
        val entries = assets.list(assetPath).orEmpty()
        if (entries.isEmpty()) {
            assets.open(assetPath).use { input ->
                destination.parentFile?.mkdirs()
                destination.outputStream().buffered().use { output -> input.copyTo(output) }
            }
            return
        }
        check(destination.exists() || destination.mkdirs()) {
            "Не удалось создать каталог модели Vosk."
        }
        entries.forEach { entry ->
            copyBundledVoskAssets("$assetPath/$entry", File(destination, entry))
        }
    }

    private fun prepareBundledVoskModel(model: VoskModelOption) {
        val assetRoot = model.bundledAssetPath ?: return
        val target = voskModelFile(model)
        if (VoskModelInstaller.isInstalled(target) || bundledVoskModelPreparing) return

        bundledVoskModelPreparing = true
        updateState {
            copy(
                voskDownloadingModelId = model.id,
                voskDownloadProgress = null,
                voskModelStatus = "Подготовка встроенной модели Vosk...",
            )
        }
        voskModelExecutor.execute {
            val temporary = File(target.parentFile, "${model.id}.bundled.tmp")
            try {
                val bundledRoot = findBundledVoskAssetRoot(assetRoot)
                    ?: error("Встроенная модель Vosk не найдена в app/src/main/assets/$assetRoot.")
                temporary.deleteRecursively()
                copyBundledVoskAssets(bundledRoot, temporary)
                check(VoskModelInstaller.isInstalled(temporary)) {
                    "Встроенная модель Vosk не содержит am/final.mdl."
                }
                if (target.exists()) check(target.deleteRecursively()) {
                    "Не удалось заменить каталог модели Vosk."
                }
                check(temporary.renameTo(target)) {
                    "Не удалось скопировать встроенную модель Vosk в хранилище приложения."
                }
                mainHandler.post {
                    bundledVoskModelPreparing = false
                    updateState {
                        copy(
                            installedVoskModelIds = installedVoskModelIds + model.id,
                            voskModelStatus = "${model.title} встроена в APK и готова.",
                            voskDownloadingModelId = null,
                            voskDownloadProgress = null,
                        )
                    }
                    if (uiState.isActive && uiState.voskRecognitionEnabled &&
                        uiState.selectedVoskModelId == model.id
                    ) {
                        startListening(uiState.currentAnswerRecognitionLanguage)
                    }
                }
            } catch (error: Exception) {
                temporary.deleteRecursively()
                mainHandler.post {
                    bundledVoskModelPreparing = false
                    updateState {
                        copy(
                            voskModelStatus = "Не удалось подготовить встроенную модель Vosk: " +
                                (error.message ?: error.javaClass.simpleName),
                            voskDownloadingModelId = null,
                            voskDownloadProgress = null,
                        )
                    }
                    if (uiState.isActive && uiState.voskRecognitionEnabled) {
                        pauseVoskPractice(
                            "Не удалось подготовить встроенную модель Vosk: " +
                                (error.message ?: error.javaClass.simpleName),
                        )
                    }
                }
            }
        }
    }

    private fun selectVoskModel(modelId: String) {
        val model = VoskModelCatalog.find(modelId) ?: return
        getPreferences(MODE_PRIVATE).edit().putString(VOSK_SELECTED_MODEL_KEY, modelId).apply()
        updateState {
            copy(
                selectedVoskModelId = modelId,
                voskModelStatus = if (model.bundled) {
                    "Модель включена в приложение."
                } else {
                    "${model.title} выбрана."
                },
            )
        }
        if (model.bundled) {
            prepareBundledVoskModel(model)
            restartActiveRecognition()
            return
        }
        if (!VoskModelInstaller.isInstalled(voskModelFile(model))) {
            downloadVoskModel(modelId)
            return
        }
        updateState {
            copy(
                selectedVoskModelId = modelId,
                installedVoskModelIds = installedVoskModelIds + modelId,
                voskModelStatus = "${model.title} выбрана.",
            )
        }
        restartActiveRecognition()
    }

    private fun downloadVoskModel(modelId: String) {
        val model = VoskModelCatalog.find(modelId) ?: return
        if (model.bundled) {
            prepareBundledVoskModel(model)
            return
        }
        if (uiState.voskDownloadingModelId != null) return
        if (VoskModelInstaller.isInstalled(voskModelFile(model))) {
            getPreferences(MODE_PRIVATE).edit().putString(VOSK_SELECTED_MODEL_KEY, modelId).apply()
            updateState {
                copy(
                    selectedVoskModelId = modelId,
                    installedVoskModelIds = installedVoskModelIds + modelId,
                    voskModelStatus = "${model.title} загружена и выбрана.",
                )
            }
            return
        }

        updateState {
            copy(
                voskDownloadingModelId = modelId,
                voskDownloadProgress = null,
                voskModelStatus = "Скачивание ${model.title} (${model.size})...",
            )
        }
        voskModelExecutor.execute {
            try {
                VoskModelInstaller(
                    modelsDirectory = File(filesDir, VOSK_MODELS_DIRECTORY),
                    onProgress = { progress ->
                        mainHandler.post {
                            if (uiState.voskDownloadingModelId == modelId) {
                                updateState {
                                    copy(
                                        voskDownloadProgress = progress,
                                        voskModelStatus = progress?.let {
                                            "Скачивается ${model.title}: ${(it * 100).roundToInt()}%"
                                        } ?: "Распаковка ${model.title}...",
                                    )
                                }
                            }
                        }
                    },
                ).install(model)
                getPreferences(MODE_PRIVATE).edit()
                    .putString(VOSK_SELECTED_MODEL_KEY, modelId)
                    .apply()
                mainHandler.post {
                    updateState {
                        copy(
                            selectedVoskModelId = modelId,
                            installedVoskModelIds = installedVoskModelIds + modelId,
                            voskModelStatus = "${model.title} скачана и выбрана.",
                            voskDownloadingModelId = null,
                            voskDownloadProgress = null,
                        )
                    }
                    if (uiState.isActive && uiState.voskRecognitionEnabled) {
                        startListening(uiState.currentAnswerRecognitionLanguage)
                    }
                }
            } catch (error: Exception) {
                mainHandler.post {
                    updateState {
                        copy(
                            voskModelStatus = "Не удалось скачать или установить Vosk: " +
                                (error.message ?: error.javaClass.simpleName),
                            voskDownloadingModelId = null,
                            voskDownloadProgress = null,
                        )
                    }
                    if (uiState.isActive && uiState.voskRecognitionEnabled) {
                        pauseVoskPractice("Не удалось скачать или установить модель Vosk.")
                    }
                }
            }
        }
    }

    private fun restartActiveRecognition() {
        if (!uiState.isActive) return
        cancelRecognition()
        startListening(uiState.currentAnswerRecognitionLanguage)
    }

    private fun whisperModelFile(model: WhisperModelOption): File =
        File(File(filesDir, WHISPER_MODELS_DIRECTORY), model.fileName)

    private fun isWhisperModelInstalled(model: WhisperModelOption): Boolean {
        val file = whisperModelFile(model)
        return file.isFile && file.length() >= model.minimumBytes
    }

    private fun selectWhisperModel(modelId: String) {
        if (modelId == WhisperModelCatalog.CUSTOM_MODEL_ID) {
            val customPath = getPreferences(MODE_PRIVATE).getString(WHISPER_MODEL_PATH_KEY, null)
            if (customPath == null || !File(customPath).isFile) return
            getPreferences(MODE_PRIVATE).edit().putString(WHISPER_SELECTED_MODEL_KEY, modelId).apply()
            updateState {
                copy(
                    selectedWhisperModelId = modelId,
                    whisperModelName = getPreferences(MODE_PRIVATE)
                        .getString(WHISPER_MODEL_NAME_KEY, null) ?: "Пользовательская модель",
                    whisperModelStatus = "Пользовательская модель готова.",
                )
            }
            restartActiveRecognition()
            return
        }
        val model = WhisperModelCatalog.find(modelId) ?: return
        if (!model.bundled && !isWhisperModelInstalled(model)) return

        getPreferences(MODE_PRIVATE).edit().putString(WHISPER_SELECTED_MODEL_KEY, model.id).apply()
        updateState {
            copy(
                selectedWhisperModelId = model.id,
                whisperModelName = model.title,
                whisperModelStatus = if (model.bundled) {
                    "Модель включена в приложение."
                } else {
                    "Модель загружена на устройство."
                },
            )
        }
        restartActiveRecognition()
    }

    private fun downloadWhisperModel(modelId: String) {
        val model = WhisperModelCatalog.find(modelId) ?: return
        val downloadUrl = model.downloadUrl ?: return
        if (uiState.whisperDownloadingModelId != null) return

        updateState {
            copy(
                whisperDownloadingModelId = model.id,
                whisperDownloadProgress = null,
                whisperModelStatus = "Подготовка загрузки модели ${model.title} (${model.size})...",
            )
        }
        whisperModelExecutor.execute {
            val target = whisperModelFile(model)
            val temporary = File(target.parentFile, "${model.fileName}.part")
            var connection: HttpURLConnection? = null
            try {
                target.parentFile?.mkdirs()
                connection = URL(downloadUrl).openConnection() as HttpURLConnection
                connection.connectTimeout = 20_000
                connection.readTimeout = 60_000
                connection.instanceFollowRedirects = true
                check(connection.responseCode == HttpURLConnection.HTTP_OK) {
                    "Сервер модели ответил HTTP ${connection.responseCode}."
                }
                val totalBytes = connection.contentLengthLong
                connection.inputStream.use { input ->
                    temporary.outputStream().buffered().use { output ->
                        val buffer = ByteArray(128 * 1024)
                        var downloadedBytes = 0L
                        var lastReportedPercent = -1
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                            downloadedBytes += count
                            if (totalBytes > 0) {
                                val percent = (downloadedBytes * 100 / totalBytes).toInt()
                                if (percent != lastReportedPercent) {
                                    lastReportedPercent = percent
                                    val progress = (downloadedBytes.toFloat() / totalBytes).coerceIn(0f, 1f)
                                    mainHandler.post {
                                        updateState {
                                            copy(
                                                whisperDownloadProgress = progress,
                                                whisperModelStatus = "Загружается ${model.title}: $percent%",
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                check(temporary.length() >= model.minimumBytes) {
                    "Загруженный файл меньше ожидаемого размера модели ${model.size}."
                }
                check(whisperModelSha1(temporary) == model.sha1) {
                    "Проверка целостности модели не пройдена. Попробуйте загрузить ещё раз."
                }
                Files.move(
                    temporary.toPath(),
                    target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
                getPreferences(MODE_PRIVATE).edit()
                    .putString(WHISPER_SELECTED_MODEL_KEY, model.id)
                    .apply()
                mainHandler.post {
                    updateState {
                        copy(
                            selectedWhisperModelId = model.id,
                            installedWhisperModelIds = installedWhisperModelIds + model.id,
                            whisperModelName = model.title,
                            whisperModelStatus = "${model.title} загружена и выбрана.",
                            whisperDownloadingModelId = null,
                            whisperDownloadProgress = null,
                        )
                    }
                    restartActiveRecognition()
                }
            } catch (error: Exception) {
                temporary.delete()
                mainHandler.post {
                    updateState {
                        copy(
                            whisperModelStatus = "Не удалось загрузить модель: " +
                                (error.message ?: error.javaClass.simpleName),
                            whisperDownloadingModelId = null,
                            whisperDownloadProgress = null,
                        )
                    }
                }
            } finally {
                connection?.disconnect()
            }
        }
    }

    private fun importWhisperModel(uri: Uri) {
        updateState { copy(whisperModelStatus = "Импорт пользовательской модели...") }
        val temporaryFile = File(filesDir, "$WHISPER_MODEL_FILE_NAME.tmp")
        whisperModelExecutor.execute {
            try {
                val displayName = contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME),
                    null,
                    null,
                    null,
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        cursor.getString(cursor.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME))
                    } else {
                        null
                    }
                } ?: "whisper-model.bin"
                require(displayName.endsWith(".bin", ignoreCase = true)) {
                    "Choose a whisper.cpp .bin model file."
                }

                val modelFile = File(filesDir, WHISPER_MODEL_FILE_NAME)
                contentResolver.openInputStream(uri)?.use { input ->
                    temporaryFile.outputStream().use { output -> input.copyTo(output) }
                } ?: error("Could not open the selected model file.")
                check(temporaryFile.length() >= MINIMUM_WHISPER_MODEL_BYTES) {
                    "The selected file is too small to be a Whisper model."
                }
                whisperEngine.close()
                Files.move(
                    temporaryFile.toPath(),
                    modelFile.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
                getPreferences(MODE_PRIVATE).edit()
                    .putString(WHISPER_MODEL_PATH_KEY, modelFile.absolutePath)
                    .putString(WHISPER_MODEL_NAME_KEY, displayName)
                    .putString(WHISPER_SELECTED_MODEL_KEY, WhisperModelCatalog.CUSTOM_MODEL_ID)
                    .apply()
                mainHandler.post {
                    updateState {
                        copy(
                            selectedWhisperModelId = WhisperModelCatalog.CUSTOM_MODEL_ID,
                            installedWhisperModelIds = installedWhisperModelIds + WhisperModelCatalog.CUSTOM_MODEL_ID,
                            customWhisperModelName = displayName,
                            whisperModelName = displayName,
                            whisperModelStatus = "Пользовательская модель готова и выбрана.",
                        )
                    }
                    restartActiveRecognition()
                }
            } catch (error: Exception) {
                temporaryFile.delete()
                mainHandler.post {
                    updateState {
                        copy(
                            whisperModelStatus = "Не удалось импортировать модель: " +
                                (error.message ?: error.javaClass.simpleName),
                        )
                    }
                }
            }
        }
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

    private fun saveRecognitionCompleteSilence(halfSeconds: Int) {
        val bounded = halfSeconds.coerceIn(0, MAX_RECOGNITION_COMPLETE_SILENCE_HALF_SECONDS)
        getPreferences(MODE_PRIVATE).edit()
            .putInt(RECOGNITION_COMPLETE_SILENCE_KEY, bounded)
            .apply()
        updateState { copy(recognitionCompleteSilenceHalfSeconds = bounded) }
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
            .putBoolean(WHISPER_RECOGNITION_KEY, if (enabled) false else uiState.whisperRecognitionEnabled)
            .putBoolean(VOSK_RECOGNITION_KEY, if (enabled) false else uiState.voskRecognitionEnabled)
            .apply()
        if (uiState.isActive) stopPractice()
        updateState {
            copy(
                offlineRecognitionEnabled = enabled,
                whisperRecognitionEnabled = if (enabled) false else whisperRecognitionEnabled,
                voskRecognitionEnabled = if (enabled) false else voskRecognitionEnabled,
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
        if (uiState.voskRecognitionEnabled) {
            if (!VoskModelCatalog.supportsLanguage(
                    uiState.selectedVoskModelId,
                    uiState.currentAnswerRecognitionLanguage,
                )
            ) {
                updateState {
                    copy(
                        recognitionStatus = "Выбранная модель Vosk не поддерживает " +
                            uiState.currentAnswerRecognitionLanguage +
                            ". Выберите модель для языка ответа в настройках.",
                    )
                }
                return
            }
        } else if (uiState.whisperRecognitionEnabled) {
            if (!canUseSelectedWhisperModel()) {
                updateState {
                    copy(recognitionStatus = "Выбранная модель недоступна. Выберите или загрузите модель в настройках Whisper.")
                }
                return
            }
        } else {
            offlineRecognitionBlockReason(uiState.currentAnswerRecognitionLanguage)?.let { reason ->
                updateState { copy(recognitionStatus = reason) }
                return
            }
            if (!ensureSpeechRecognizer()) return
        }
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
                feedback = "Say the ${Locale(phrase.answerLanguageCode.lowercase(Locale.US)).getDisplayLanguage(Locale.ENGLISH)} translation. Repeat, skip, navigate, rating, and clear rating voice commands are available.",
                recognitionStatus = "Listen to the source phrase...",
            )
        }
        val promptLocale = Locale(phrase.promptLanguageCode.lowercase(Locale.US)).toLanguageTag()
        speak(phrase.prompt, promptLocale) { startListening(uiState.currentAnswerRecognitionLanguage) }
    }

    private fun startListening(language: String) {
        if (!uiState.isActive) return
        if (uiState.voskRecognitionEnabled) {
            startVoskListening(language)
            return
        }
        if (uiState.whisperRecognitionEnabled) {
            startWhisperListening(language)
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

    private fun startVoskListening(language: String) {
        val model = VoskModelCatalog.find(uiState.selectedVoskModelId)
        if (model == null) {
            pauseVoskPractice("Выбранная модель Vosk недоступна.")
            return
        }
        if (!VoskModelCatalog.supportsLanguage(model.id, language)) {
            pauseVoskPractice("Модель ${model.title} не поддерживает язык ответа $language.")
            return
        }
        val modelDirectory = voskModelFile(model)
        if (!VoskModelInstaller.isInstalled(modelDirectory)) {
            updateState { copy(recognitionStatus = "Скачивается модель Vosk ${model.title}...") }
            downloadVoskModel(model.id)
            return
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            updateState { copy(recognitionStatus = "Microphone permission is not granted.") }
            return
        }

        val attemptId = ++voskAttemptId
        releaseVoskRecognition()
        val confirmationEnabled = uiState.voskConfirmationEnabled
        val grammar = voskGrammar(
            phrase = uiState.currentQuestion,
            languageCode = Locale.forLanguageTag(language).language,
            enabled = confirmationEnabled,
            commandLanguageCode = uiState.studyLanguageCode,
        )
        updateState { copy(recognitionStatus = "Loading Vosk model ${model.title}...") }
        voskExecutor.execute {
            var recognizer: Recognizer? = null
            var speechService: SpeechService? = null
            try {
                voskEngine.loadModel(modelDirectory.absolutePath)
                if (attemptId != voskAttemptId) return@execute
                recognizer = voskEngine.createRecognizer(grammar)
                if (attemptId != voskAttemptId) {
                    recognizer.close()
                    return@execute
                }
                speechService = SpeechService(recognizer, VoskEngine.SAMPLE_RATE)
                voskRecognizer = recognizer
                voskSpeechService = speechService
                val listeningStartedAt = android.os.SystemClock.elapsedRealtime()
                val listener = createVoskRecognitionListener(
                    attemptId,
                    language,
                    confirmationEnabled,
                    listeningStartedAt,
                )
                Log.d(
                    VOSK_DIAGNOSTICS_TAG,
                    "attempt=$attemptId model=${model.id} phase=listening_start timeout=none",
                )
                check(speechService.startListening(listener)) {
                    "Vosk microphone recognition is already running."
                }
                mainHandler.post {
                    if (attemptId == voskAttemptId && uiState.isActive) {
                        updateState {
                            copy(recognitionStatus = "Listening with Vosk (${model.title})...")
                        }
                    }
                }
            } catch (error: Exception) {
                speechService?.let {
                    it.cancel()
                    it.shutdown()
                }
                recognizer?.close()
                if (voskSpeechService === speechService) voskSpeechService = null
                if (voskRecognizer === recognizer) voskRecognizer = null
                mainHandler.post {
                    if (attemptId == voskAttemptId && uiState.isActive) {
                        pauseVoskPractice(
                            "Vosk recognition failed: ${error.message ?: error.javaClass.simpleName}",
                        )
                    }
                }
            }
        }
    }

    private fun createVoskRecognitionListener(
        attemptId: Long,
        language: String,
        confirmationEnabled: Boolean,
        listeningStartedAt: Long,
    ) = object : VoskRecognitionListener {
        override fun onPartialResult(hypothesis: String?) = Unit

        override fun onResult(hypothesis: String?) {
            Log.d(
                VOSK_DIAGNOSTICS_TAG,
                "attempt=$attemptId phase=result durationMs=${android.os.SystemClock.elapsedRealtime() - listeningStartedAt}",
            )
            processVoskHypothesis(attemptId, hypothesis, language, confirmationEnabled)
        }

        override fun onFinalResult(hypothesis: String?) {
            Log.d(
                VOSK_DIAGNOSTICS_TAG,
                "attempt=$attemptId phase=final_result durationMs=${android.os.SystemClock.elapsedRealtime() - listeningStartedAt}",
            )
            processVoskHypothesis(attemptId, hypothesis, language, confirmationEnabled)
        }

        override fun onError(exception: Exception?) {
            mainHandler.post {
                if (attemptId == voskAttemptId && uiState.isActive) {
                    pauseVoskPractice(
                        "Vosk microphone error: ${exception?.message ?: "unknown error"}",
                    )
                }
            }
        }

        override fun onTimeout() {
            mainHandler.post {
                if (attemptId != voskAttemptId || !uiState.isActive) return@post
                Log.w(
                    VOSK_DIAGNOSTICS_TAG,
                    "attempt=$attemptId phase=timeout durationMs=${android.os.SystemClock.elapsedRealtime() - listeningStartedAt}",
                )
                voskAttemptId++
                releaseVoskRecognition()
                updateState { copy(recognitionStatus = "No speech was recognized. Listening again with Vosk...") }
                startVoskListening(language)
            }
        }
    }

    private fun processVoskHypothesis(
        attemptId: Long,
        hypothesis: String?,
        language: String,
        confirmationEnabled: Boolean,
    ) {
        if (attemptId != voskAttemptId || !uiState.isActive || hypothesis.isNullOrBlank()) return
        val transcript = try {
            JSONObject(hypothesis).optString("text").trim()
        } catch (error: Exception) {
            pauseVoskPractice("Could not read the Vosk result: ${error.message}")
            return
        }
        if (transcript.isBlank()) return

        voskAttemptId++
        releaseVoskRecognition()
        Log.d(
            VOSK_DIAGNOSTICS_TAG,
            "attempt=$attemptId model=${uiState.selectedVoskModelId} phase=vosk_result transcriptChars=${transcript.length}",
        )
        if (confirmationEnabled) {
            checkAnswer(listOf(arrayListOf(transcript)))
        } else {
            handleRecognition(listOf(arrayListOf(transcript)))
        }
    }

    private fun releaseVoskRecognition() {
        voskExecutor.execute {
            val speechService = voskSpeechService
            val recognizer = voskRecognizer
            voskSpeechService = null
            voskRecognizer = null
            speechService?.cancel()
            speechService?.shutdown()
            recognizer?.close()
        }
    }

    private fun pauseVoskPractice(message: String) {
        cancelRecognition()
        cancelSpeech()
        stopPracticeService()
        updateState {
            copy(
                isActive = false,
                isPaused = true,
                recognitionStatus = message,
            )
        }
    }

    private fun startWhisperListening(language: String) {
        val selectedModel = WhisperModelCatalog.find(uiState.selectedWhisperModelId)
        if (selectedModel?.bundled == true && !isWhisperModelInstalled(selectedModel)) {
            prepareBundledWhisperModel(selectedModel, language)
            return
        }
        val modelPath = getWhisperModelPath()
        if (modelPath == null) {
            updateState {
                copy(recognitionStatus = "Выбранная модель недоступна. Выберите или загрузите модель в настройках Whisper.")
            }
            return
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            updateState { copy(recognitionStatus = "Microphone permission is not granted.") }
            return
        }

        whisperAudioRecorder?.close()
        val attemptId = ++whisperAttemptId
        val modelAlreadyLoaded = whisperEngine.isModelLoaded(modelPath)
        val modelId = uiState.selectedWhisperModelId
        Log.d(
            WHISPER_DIAGNOSTICS_TAG,
            "attempt=$attemptId model=$modelId phase=start modelLoaded=$modelAlreadyLoaded",
        )
        if (modelAlreadyLoaded) {
            startWhisperRecording(language, modelPath, attemptId)
            return
        }
        updateState {
            copy(recognitionStatus = "Loading the Whisper model...")
        }
        whisperExecutor.execute {
            val loadStartedAt = android.os.SystemClock.elapsedRealtime()
            Log.d(WHISPER_DIAGNOSTICS_TAG, "attempt=$attemptId phase=model_load_start model=$modelId")
            try {
                whisperEngine.loadModel(modelPath)
            } catch (error: Exception) {
                Log.e(
                    WHISPER_DIAGNOSTICS_TAG,
                    "attempt=$attemptId phase=model_load_failed durationMs=${android.os.SystemClock.elapsedRealtime() - loadStartedAt}",
                    error,
                )
                mainHandler.post {
                    if (attemptId != whisperAttemptId || !uiState.isActive) return@post
                    pauseWhisperPractice("Whisper model loading failed: ${error.message}")
                }
                return@execute
            }
            Log.d(
                WHISPER_DIAGNOSTICS_TAG,
                "attempt=$attemptId phase=model_load_complete durationMs=${android.os.SystemClock.elapsedRealtime() - loadStartedAt}",
            )
            mainHandler.post {
                if (attemptId != whisperAttemptId || !uiState.isActive) return@post
                startWhisperRecording(language, modelPath, attemptId)
            }
        }
    }

    private fun startWhisperRecording(language: String, modelPath: String, attemptId: Long) {
        val modelId = uiState.selectedWhisperModelId
        val recordingStartedAt = android.os.SystemClock.elapsedRealtime()
        Log.d(WHISPER_DIAGNOSTICS_TAG, "attempt=$attemptId model=$modelId phase=recording_start")
        updateState { copy(recognitionStatus = "Listening for the translation with Whisper...") }
        whisperAudioRecorder = WhisperAudioRecorder(
            endOfSpeechSilenceMillis = recognitionCompleteSilenceMillis(
                uiState.recognitionCompleteSilenceHalfSeconds,
            ),
            onRecorded = { audio ->
                val recordingDurationMs = android.os.SystemClock.elapsedRealtime() - recordingStartedAt
                val audioDurationMs = audio.size * 1_000L / 16_000L
                Log.d(
                    WHISPER_DIAGNOSTICS_TAG,
                    "attempt=$attemptId phase=recording_complete recordingMs=$recordingDurationMs audioMs=$audioDurationMs",
                )
                mainHandler.post {
                    if (attemptId != whisperAttemptId || !uiState.isActive) return@post
                    whisperAudioRecorder = null
                    updateState { copy(recognitionStatus = "Whisper is preparing the audio...") }
                    val question = uiState.currentQuestion
                    val confirmationEnabled = uiState.whisperConfirmationEnabled
                    val initialPrompt = if (confirmationEnabled) whisperInitialPrompt(question) else ""
                    startWhisperProgressTicker(attemptId)
                    val transcriptionQueuedAt = android.os.SystemClock.elapsedRealtime()
                    whisperExecutor.execute {
                        val workerStartedAt = android.os.SystemClock.elapsedRealtime()
                        Log.d(
                            WHISPER_DIAGNOSTICS_TAG,
                            "attempt=$attemptId phase=transcription_start queueMs=${workerStartedAt - transcriptionQueuedAt}",
                        )
                        val transcriptionStartedAt = workerStartedAt
                        val transcription = try {
                            whisperEngine.transcribe(
                                attemptId = attemptId,
                                modelPath = modelPath,
                                audio = audio,
                                language = Locale.forLanguageTag(language).language.ifBlank { "en" },
                                initialPrompt = initialPrompt,
                                onProgress = {
                                    whisperInferenceStarted = true
                                },
                            )
                        } catch (error: Exception) {
                            Log.e(
                                WHISPER_DIAGNOSTICS_TAG,
                                "attempt=$attemptId phase=transcription_failed durationMs=${android.os.SystemClock.elapsedRealtime() - transcriptionStartedAt}",
                                error,
                            )
                            mainHandler.post {
                                if (attemptId != whisperAttemptId || !uiState.isActive) return@post
                                stopWhisperProgressTicker()
                                pauseWhisperPractice("Whisper recognition failed: ${error.message}")
                            }
                            return@execute
                        }
                        Log.d(
                            WHISPER_DIAGNOSTICS_TAG,
                            "attempt=$attemptId phase=transcription_complete durationMs=${android.os.SystemClock.elapsedRealtime() - transcriptionStartedAt} resultChars=${transcription.length}",
                        )
                        mainHandler.post {
                            if (attemptId != whisperAttemptId || !uiState.isActive) return@post
                            stopWhisperProgressTicker()
                            if (transcription.isBlank()) {
                                updateState { copy(recognitionStatus = "Whisper returned no speech. Listening again...") }
                                startListening(uiState.currentAnswerRecognitionLanguage)
                            } else if (confirmationEnabled) {
                                checkAnswer(listOf(arrayListOf(transcription)))
                            } else {
                                handleRecognition(listOf(arrayListOf(transcription)))
                            }
                        }
                    }
                }
            },
            onError = { message ->
                mainHandler.post {
                    if (attemptId != whisperAttemptId || !uiState.isActive) return@post
                    whisperAudioRecorder = null
                    if (message.startsWith("No speech detected")) {
                        updateState { copy(recognitionStatus = "No speech was recognized. Listening again...") }
                        startListening(uiState.currentAnswerRecognitionLanguage)
                    } else {
                        pauseWhisperPractice(message)
                    }
                }
            },
        ).also { it.start() }
    }

    private fun pauseWhisperPractice(message: String) {
        cancelActiveWhisperAttempt()
        whisperAudioRecorder?.close()
        whisperAudioRecorder = null
        stopPracticeService()
        updateState {
            copy(
                isActive = false,
                isPaused = true,
                recognitionStatus = message,
            )
        }
    }

    private fun startWhisperProgressTicker(attemptId: Long) {
        stopWhisperProgressTicker()
        whisperInferenceStarted = false
        val startedAt = android.os.SystemClock.elapsedRealtime()
        val ticker = object : Runnable {
            override fun run() {
                if (attemptId != whisperAttemptId || !uiState.isActive) {
                    stopWhisperProgressTicker()
                    return
                }
                val elapsedSeconds =
                    (android.os.SystemClock.elapsedRealtime() - startedAt) / 1_000
                val status = if (!whisperInferenceStarted) {
                    "Whisper is preparing audio (${elapsedSeconds}s)..."
                } else {
                    "Whisper is processing audio (${elapsedSeconds}s)..."
                }
                updateState { copy(recognitionStatus = status) }
                mainHandler.postDelayed(this, WHISPER_PROGRESS_UPDATE_INTERVAL_MILLIS)
            }
        }
        whisperProgressTicker = ticker
        mainHandler.postDelayed(ticker, WHISPER_PROGRESS_UPDATE_INTERVAL_MILLIS)
    }

    private fun stopWhisperProgressTicker() {
        whisperProgressTicker?.let(mainHandler::removeCallbacks)
        whisperProgressTicker = null
        whisperInferenceStarted = false
    }

    private fun cancelActiveWhisperAttempt() {
        val cancelledAttemptId = whisperAttemptId
        whisperAttemptId = cancelledAttemptId + 1
        whisperEngine.cancelTranscription(cancelledAttemptId)
        stopWhisperProgressTicker()
    }

    private fun canUseSelectedWhisperModel(): Boolean {
        if (uiState.selectedWhisperModelId == WhisperModelCatalog.CUSTOM_MODEL_ID) {
            return getWhisperModelPath() != null
        }
        val model = WhisperModelCatalog.find(uiState.selectedWhisperModelId) ?: return false
        return model.bundled || isWhisperModelInstalled(model)
    }

    private fun getWhisperModelPath(): String? {
        if (uiState.selectedWhisperModelId == WhisperModelCatalog.CUSTOM_MODEL_ID) {
            return getPreferences(MODE_PRIVATE).getString(WHISPER_MODEL_PATH_KEY, null)
                ?.takeIf { File(it).isFile && File(it).length() >= MINIMUM_WHISPER_MODEL_BYTES }
        }
        val model = WhisperModelCatalog.find(uiState.selectedWhisperModelId) ?: return null
        return whisperModelFile(model).takeIf { isWhisperModelInstalled(model) }?.absolutePath
    }

    private fun prepareBundledWhisperModel(model: WhisperModelOption, language: String) {
        if (bundledWhisperModelPreparing) return
        bundledWhisperModelPreparing = true
        updateState {
            copy(recognitionStatus = "Подготовка встроенной модели Whisper. Это нужно сделать один раз...")
        }
        whisperExecutor.execute {
            val target = whisperModelFile(model)
            val temporary = File(target.parentFile, "${model.fileName}.part")
            try {
                target.parentFile?.mkdirs()
                assets.open("$WHISPER_ASSETS_DIRECTORY/${model.fileName}").use { input ->
                    temporary.outputStream().buffered().use { output -> input.copyTo(output) }
                }
                check(temporary.length() >= model.minimumBytes && whisperModelSha1(temporary) == model.sha1) {
                    "Встроенная модель Whisper не прошла проверку целостности."
                }
                Files.move(
                    temporary.toPath(),
                    target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
                mainHandler.post {
                    bundledWhisperModelPreparing = false
                    updateState {
                        copy(
                            installedWhisperModelIds = installedWhisperModelIds + model.id,
                            recognitionStatus = "Встроенная модель готова. Продолжаем распознавание...",
                        )
                    }
                    if (uiState.isActive) startWhisperListening(language)
                }
            } catch (error: Exception) {
                temporary.delete()
                mainHandler.post {
                    bundledWhisperModelPreparing = false
                    pauseWhisperPractice(
                        "Не удалось подготовить встроенную Whisper-модель: " +
                            (error.message ?: error.javaClass.simpleName),
                    )
                }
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
        if (alternativesArray.any { segment -> segment.any { isStartPhrasesCommand(it, languageCode) } } ||
            alternativesArray.any { segment -> segment.any { isStartWordsCommand(it, languageCode) } }
        ) {
            requestMicrophoneAndStart()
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

    private fun checkAnswer(alternativesArray: List<ArrayList<String>>) {
        val phrase = uiState.currentQuestion ?: return
        val recognizedError = StringBuilder("")

        if (matchesPhrase(phrase, alternativesArray, recognizedError)) {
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
                    feedback = "Correct.",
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
            val recognized = formatRecognizedAnswer(recognizedError.toString())
            updateState {
                copy(
                    reveal = AnswerReveal(recognized, phrase.acceptedTranslations.joinToString(" / ")),
                    feedback = "Incorrect. Listen to the recognized answer and the correct translation, then try again.",
                    recognitionStatus = "",
                    firstTryRating = firstTryRating.recordAnswer(currentIndex, isCorrect = false),
                )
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
        finishRecognitionSupportCheck()
        val hadActiveAttempt = activeRecognitionAttemptId != null
        recognitionAttemptId++
        cancelActiveWhisperAttempt()
        voskAttemptId++
        releaseVoskRecognition()
        whisperAudioRecorder?.close()
        whisperAudioRecorder = null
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
        prompt: String,
        translation: String,
        cefr: String,
        frequency: Int,
        isWord: Boolean,
    ): Boolean {
        return runCatching {
            if (questionId == null) {
                practiceDatabase.addQuestion(prompt, translation, cefr, isWord, hierarchyId, frequency)
            } else {
                check(practiceDatabase.updateQuestion(questionId, prompt, translation, cefr, hierarchyId, frequency)) {
                    "Question $questionId no longer exists."
                }
            }
        }.onSuccess {
            updateState { copy(dictionaryStatus = "${if (questionId == null) "Added" else "Saved"} question in $assetPath.") }
        }.onFailure { error ->
            updateState { copy(dictionaryStatus = "Could not save question in $assetPath: ${error.message}") }
        }.isSuccess
    }

    private fun loadDictionaryQuestionIds(hierarchyId: Long): List<Long> =
        practiceDatabase.loadQuestionIdsForHierarchy(
            hierarchyId,
            passive = allAssetFiles(uiState.assetHierarchy)
                .firstOrNull { it.id == hierarchyId }
                ?.let { file ->
                    uiState.directionReversedByAssetPath[file.assetPath] == true &&
                        dictionaryLanguageCode(file.assetPath) in setOf("EN", "DE")
                } == true,
        )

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
        cancelRecognition()
        cancelSpeech()
        stopPracticeService()
        whisperExecutor.execute { whisperEngine.close() }
        whisperExecutor.shutdown()
        whisperModelExecutor.shutdown()
        voskExecutor.execute { voskEngine.close() }
        voskExecutor.shutdown()
        voskModelExecutor.shutdown()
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
        private const val WHISPER_RECOGNITION_KEY = "voicePractice.whisperRecognition"
        private const val WHISPER_CONFIRMATION_KEY = "voicePractice.whisperConfirmation"
        private const val VOSK_RECOGNITION_KEY = "voicePractice.voskRecognition"
        private const val VOSK_CONFIRMATION_KEY = "voicePractice.voskConfirmation"
        private const val VOSK_SELECTED_MODEL_KEY = "voicePractice.voskSelectedModel"
        private const val VOSK_MODELS_DIRECTORY = "vosk-models"
        private const val WHISPER_SELECTED_MODEL_KEY = "voicePractice.whisperSelectedModel"
        private const val WHISPER_MODEL_PATH_KEY = "voicePractice.whisperModelPath"
        private const val WHISPER_MODEL_NAME_KEY = "voicePractice.whisperModelName"
        private const val WHISPER_MODEL_FILE_NAME = "whisper-model.bin"
        private const val WHISPER_MODELS_DIRECTORY = "whisper-models"
        private const val WHISPER_ASSETS_DIRECTORY = "whisper"
        private const val WHISPER_PROGRESS_UPDATE_INTERVAL_MILLIS = 1_000L
        private const val MINIMUM_WHISPER_MODEL_BYTES = 1_000_000L
        private const val SEGMENTED_RECOGNITION_KEY = "voicePractice.segmentedRecognition"
        private const val RECOGNITION_COMPLETE_SILENCE_KEY = "voicePractice.recognitionCompleteSilenceHalfSeconds"
        private const val LEGACY_RECOGNITION_SILENCE_KEY = "voicePractice.answerCheckDelayHalfSeconds"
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
    onWhisperRecognitionChange: (Boolean) -> Unit,
    onWhisperConfirmationChange: (Boolean) -> Unit,
    onSelectWhisperModel: (String) -> Unit,
    onDownloadWhisperModel: (String) -> Unit,
    onImportWhisperModel: () -> Unit,
    onVoskRecognitionChange: (Boolean) -> Unit,
    onVoskConfirmationChange: (Boolean) -> Unit,
    onSelectVoskModel: (String) -> Unit,
    onDownloadVoskModel: (String) -> Unit,
    onSegmentedRecognitionChange: (Boolean) -> Unit,
    onRecognitionSilenceChange: (Int) -> Unit,
    onMistakeRepetitionsChange: (Int) -> Unit,
    onMistakeThresholdChange: (Int) -> Unit,
    onOpenHistory: () -> Unit,
    onLoadWordReportCount: (Long, Boolean, Boolean, Int) -> Int,
    onSelectReportDictionary: (WordCefrReport, String) -> Unit,
    onLoadDictionaryQuestionIds: (Long) -> List<Long>,
    onLoadDictionaryQuestion: (Long) -> Phrase?,
    onSaveDictionaryQuestion: (String, Long, Long?, String, String, String, Int, Boolean) -> Boolean,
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
    var whisperLicenseOpen by remember { mutableStateOf(false) }
    var restoreConfirmationOpen by remember { mutableStateOf(false) }
    val selectedDictionaryPaths = selectedAssetPaths(state.assetHierarchy).sorted()
    val filterStorageKey = remember(selectedDictionaryPaths) {
        "voicePractice.savedTestFilters.${selectedDictionaryPaths.joinToString("|")}"
    }
    var selectedTestFilter by remember(filterStorageKey) { mutableStateOf<TestFilter?>(null) }
    val context = LocalContext.current
    val whisperLicense = remember(context) {
        val softwareLicense = context.resources.openRawResource(R.raw.whisper_cpp_license)
            .bufferedReader().use { it.readText() }
        val modelLicense = context.resources.openRawResource(R.raw.openai_whisper_license)
            .bufferedReader().use { it.readText() }
        "whisper.cpp\n\n$softwareLicense\n\nWhisper model\n\n$modelLicense"
    }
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Vosk recognition", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Local speech recognition using a downloadable Vosk model.",
                                color = Muted,
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                            )
                        }
                        Switch(
                            checked = state.voskRecognitionEnabled,
                            onCheckedChange = onVoskRecognitionChange,
                        )
                    }
                    Text(
                        state.voskModelStatus,
                        color = if (state.voskModelStatus.startsWith("Не удалось")) Coral else GreenDark,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                    )
                    VoskModelCatalog.models.forEach { model ->
                        val installed = model.id in state.installedVoskModelIds
                        val selected = model.id == state.selectedVoskModelId
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    "${model.title} · ${model.size}" +
                                        when {
                                            model.bundled -> " · встроена в APK"
                                            model.id == VoskModelCatalog.DEFAULT_MODEL_ID -> " · по умолчанию"
                                            else -> ""
                                        },
                                    color = Ink,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    "Модель для языка ${model.languageCode}.",
                                    color = Muted,
                                    fontSize = 10.sp,
                                )
                            }
                            when {
                                selected && (installed || model.bundled) ->
                                    Text("Выбрана", color = GreenDark, fontSize = 11.sp)
                                installed -> TextButton(onClick = { onSelectVoskModel(model.id) }) {
                                    Text("Выбрать", color = GreenDark)
                                }
                                else -> TextButton(
                                    onClick = { onDownloadVoskModel(model.id) },
                                    enabled = state.voskDownloadingModelId == null,
                                ) {
                                    Text("Скачать", color = GreenDark)
                                }
                            }
                        }
                    }
                    if (state.voskDownloadingModelId != null) {
                        state.voskDownloadProgress?.let { progress ->
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } ?: LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Vosk hint mode", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Constrain recognition to accepted translations and voice commands. Off uses free recognition.",
                                color = Muted,
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                            )
                        }
                        Switch(
                            checked = state.voskConfirmationEnabled,
                            onCheckedChange = onVoskConfirmationChange,
                            enabled = state.voskRecognitionEnabled,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Whisper recognition", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Uses the Speech completion silence setting; 12 seconds is only a safety limit. Transcription shows progress.",
                                color = Muted,
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                            )
                        }
                        Switch(
                            checked = state.whisperRecognitionEnabled,
                            onCheckedChange = onWhisperRecognitionChange,
                        )
                    }
                    Text(
                        "Модель: ${state.whisperModelName}. ${state.whisperModelStatus}",
                        color = if (state.whisperModelStatus.startsWith("Не удалось")) Coral else GreenDark,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                    )
                    Text(
                        "Выберите установленную модель или скачайте другую. Все модели ниже поддерживают русский язык.",
                        color = Muted,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                    )
                    WhisperModelCatalog.models.forEach { model ->
                        val installed = model.id in state.installedWhisperModelIds
                        val selected = model.id == state.selectedWhisperModelId
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    "${model.title} · ${model.size}" +
                                        if (model.bundled) " · в приложении" else "",
                                    color = Ink,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(model.description, color = Muted, fontSize = 10.sp, lineHeight = 14.sp)
                            }
                            when {
                                selected -> Text("Выбрана", color = GreenDark, fontSize = 11.sp)
                                installed -> TextButton(
                                    onClick = { onSelectWhisperModel(model.id) },
                                ) {
                                    Text("Выбрать", color = GreenDark)
                                }
                                else -> TextButton(
                                    onClick = { onDownloadWhisperModel(model.id) },
                                    enabled = state.whisperDownloadingModelId == null,
                                ) {
                                    Text("Скачать", color = GreenDark)
                                }
                            }
                        }
                    }
                    if (WhisperModelCatalog.CUSTOM_MODEL_ID in state.installedWhisperModelIds) {
                        val selected =
                            state.selectedWhisperModelId == WhisperModelCatalog.CUSTOM_MODEL_ID
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    "Своя модель · ${state.customWhisperModelName ?: "импортирована"}",
                                    color = Ink,
                                    fontSize = 12.sp,
                                )
                                Text("Импортированный файл .bin", color = Muted, fontSize = 10.sp)
                            }
                            if (selected) {
                                Text("Выбрана", color = GreenDark, fontSize = 11.sp)
                            } else {
                                TextButton(onClick = { onSelectWhisperModel(WhisperModelCatalog.CUSTOM_MODEL_ID) }) {
                                    Text("Выбрать", color = GreenDark)
                                }
                            }
                        }
                    }
                    if (state.whisperDownloadingModelId != null) {
                        state.whisperDownloadProgress?.let { progress ->
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } ?: LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text(
                            state.whisperModelStatus,
                            color = GreenDark,
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                        )
                    }
                    TextButton(onClick = onImportWhisperModel) {
                        Text("Импортировать свою .bin-модель…", color = GreenDark)
                    }
                    TextButton(onClick = { whisperLicenseOpen = true }) {
                        Text("Лицензии whisper.cpp и модели", color = GreenDark)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Whisper confirmation mode", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Prompt Whisper with the accepted answer, then check its transcript with the existing answer matcher.",
                                color = Muted,
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                            )
                        }
                        Switch(
                            checked = state.whisperConfirmationEnabled,
                            onCheckedChange = onWhisperConfirmationChange,
                            enabled = state.whisperRecognitionEnabled,
                        )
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
                            onSelectFilter = { selectedTestFilter = it },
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
    if (whisperLicenseOpen) {
        AlertDialog(
            onDismissRequest = { whisperLicenseOpen = false },
            title = { Text("Лицензии Whisper") },
            text = {
                Text(
                    whisperLicense,
                    modifier = Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = {
                TextButton(onClick = { whisperLicenseOpen = false }) { Text("Close") }
            },
        )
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
                TextButton(
                    onClick = { onToggleDirection(node.assetPath) },
                    enabled = interactionsEnabled,
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                ) {
                    Text("$fromLanguage → $toLanguage", color = GreenDark, fontSize = 10.sp, maxLines = 1)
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
    onLoadQuestionIds: (Long) -> List<Long>,
    onLoadQuestion: (Long) -> Phrase?,
    onSaveQuestion: (String, Long, Long?, String, String, String, Int, Boolean) -> Boolean,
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
        val scope = rememberCoroutineScope()
        LaunchedEffect(file.id, refreshKey) {
            val hierarchyId = file.id
            if (hierarchyId == null) {
                fileLoadError = "Could not load ${file.assetPath}: hierarchy ID is missing."
                questionIds = emptyList()
            } else {
                try {
                    questionIds = withContext(Dispatchers.IO) {
                        onLoadQuestionIds(hierarchyId)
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
                        "Edit questions from this asset file.",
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
                                )
                            }
                        }
                    }
                }
            }
        }
        if (questionEditorOpen) {
            val isWord = questionBeingEdited?.isWord ?: addQuestionIsWord
            DictionaryQuestionDialog(
                question = questionBeingEdited,
                isWord = isWord,
                onDismiss = { questionEditorOpen = false },
                onSave = { prompt, translation, cefr, frequency ->
                    val hierarchyId = file.id
                    if (hierarchyId == null) return@DictionaryQuestionDialog false
                    val saved = onSaveQuestion(
                        file.assetPath,
                        hierarchyId,
                        questionBeingEdited?.questionId,
                        prompt,
                        translation,
                        cefr,
                        frequency,
                        isWord,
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Frequency ${loadedQuestion.frequency} · Errors " +
                            "${loadedQuestion.errorCount.takeUnless { it == PracticeDatabase.UNANSWERED_ERROR_COUNT } ?: "—"} · " +
                            "Passive errors " +
                            "${loadedQuestion.passiveErrorCount.takeUnless { it == PracticeDatabase.UNANSWERED_ERROR_COUNT } ?: "—"} · " +
                            loadedQuestion.cefr,
                        color = GreenDark,
                        fontSize = 12.sp,
                    )
                    TextButton(onClick = { onEdit(loadedQuestion) }) { Text("Edit") }
                }
            }
        }
    }
}

@Composable
private fun DictionaryQuestionDialog(
    question: Phrase?,
    isWord: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String, String, Int) -> Boolean,
) {
    var prompt by remember(question?.questionId, isWord) { mutableStateOf(question?.prompt.orEmpty()) }
    var translation by remember(question?.questionId, isWord) { mutableStateOf(question?.translation.orEmpty()) }
    var cefr by remember(question?.questionId, isWord) { mutableStateOf(question?.cefr ?: "A1") }
    var frequency by remember(question?.questionId, isWord) {
        mutableStateOf(question?.frequency?.toString() ?: "0")
    }
    var frequencyError by remember(question?.questionId, isWord) { mutableStateOf<String?>(null) }
    var cefrManuallySelected by remember(question?.questionId, isWord) { mutableStateOf(question != null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (question == null) "Add ${if (isWord) "word" else "phrase"}" else "Edit ${if (isWord) "word" else "phrase"}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    label = { Text(if (isWord) "Word" else "Phrase") },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = frequency,
                    onValueChange = {
                        frequency = it
                        frequencyError = null
                    },
                    label = { Text("Frequency") },
                    supportingText = {
                        frequencyError?.let { Text(it, color = Coral) }
                    },
                    singleLine = true,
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
            }
        },
        confirmButton = {
            TextButton(
                enabled = prompt.isNotBlank() && translation.isNotBlank(),
                onClick = {
                    val parsedFrequency = frequency.toIntOrNull()
                    if (parsedFrequency == null || parsedFrequency < 0) {
                        frequencyError = "Enter a non-negative integer."
                    } else {
                        onSave(prompt, translation, cefr, parsedFrequency)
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
    val alternatives = partialAlternatives.filter { it.isNotBlank() }.ifEmpty { finalAlternatives.filter { it.isNotBlank() } }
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
                            synonym,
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
