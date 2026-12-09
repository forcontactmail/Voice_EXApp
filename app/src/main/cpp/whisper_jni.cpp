#include <jni.h>
#include <android/log.h>
#include <algorithm>
#include <atomic>
#include <chrono>
#include <string>
#include <thread>

#include "whisper.h"

namespace {

constexpr char kWhisperDiagnosticsTag[] = "VoiceExWhisperDiag";
std::atomic<jlong> cancelledAttemptId{0};

void throwIllegalState(JNIEnv *env, const char *message) {
    jclass exceptionClass = env->FindClass("java/lang/IllegalStateException");
    if (exceptionClass != nullptr) {
        env->ThrowNew(exceptionClass, message);
    }
}

struct ProgressCallbackData {
    JavaVM *javaVm;
    jobject listener;
    jmethodID onProgress;
    jlong attemptId;
};

bool shouldAbort(void *userData) {
    const auto *callbackData = static_cast<ProgressCallbackData *>(userData);
    return cancelledAttemptId.load(std::memory_order_relaxed) == callbackData->attemptId;
}

void reportProgress(
    whisper_context *,
    whisper_state *,
    int progress,
    void *userData
) {
    auto *callbackData = static_cast<ProgressCallbackData *>(userData);
    JNIEnv *env = nullptr;
    bool attachedHere = false;
    const jint envStatus = callbackData->javaVm->GetEnv(
        reinterpret_cast<void **>(&env),
        JNI_VERSION_1_6
    );
    if (envStatus == JNI_EDETACHED) {
        if (callbackData->javaVm->AttachCurrentThread(&env, nullptr) != JNI_OK) {
            return;
        }
        attachedHere = true;
    } else if (envStatus != JNI_OK) {
        return;
    }

    env->CallVoidMethod(callbackData->listener, callbackData->onProgress, progress);
    if (attachedHere) {
        callbackData->javaVm->DetachCurrentThread();
    }
}

}

extern "C" JNIEXPORT jlong JNICALL
Java_com_voiceex_app_WhisperEngine_nativeLoadModel(
    JNIEnv *env,
    jobject,
    jstring modelPath
) {
    const char *path = env->GetStringUTFChars(modelPath, nullptr);
    if (path == nullptr) {
        return 0;
    }

    whisper_context_params params = whisper_context_default_params();
    params.use_gpu = false;
    whisper_context *context = whisper_init_from_file_with_params(path, params);
    env->ReleaseStringUTFChars(modelPath, path);
    return reinterpret_cast<jlong>(context);
}

extern "C" JNIEXPORT void JNICALL
Java_com_voiceex_app_WhisperEngine_nativeFreeModel(
    JNIEnv *,
    jobject,
    jlong contextPtr
) {
    auto *context = reinterpret_cast<whisper_context *>(contextPtr);
    if (context != nullptr) {
        whisper_free(context);
    }
}

extern "C" JNIEXPORT void JNICALL
Java_com_voiceex_app_WhisperEngine_nativeCancelTranscription(
    JNIEnv *,
    jobject,
    jlong attemptId
) {
    cancelledAttemptId.store(attemptId, std::memory_order_relaxed);
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_voiceex_app_WhisperEngine_nativeTranscribe(
    JNIEnv *env,
    jobject,
    jlong contextPtr,
    jlong attemptId,
    jfloatArray audioData,
    jstring language,
    jstring initialPrompt,
    jint audioContextTokens,
    jobject progressListener
) {
    auto *context = reinterpret_cast<whisper_context *>(contextPtr);
    if (context == nullptr || audioData == nullptr) {
        throwIllegalState(env, "Whisper model or audio is unavailable.");
        return nullptr;
    }

    const char *languageChars = env->GetStringUTFChars(language, nullptr);
    const char *promptChars = env->GetStringUTFChars(initialPrompt, nullptr);
    if (languageChars == nullptr || promptChars == nullptr) {
        if (languageChars != nullptr) {
            env->ReleaseStringUTFChars(language, languageChars);
        }
        if (promptChars != nullptr) {
            env->ReleaseStringUTFChars(initialPrompt, promptChars);
        }
        return nullptr;
    }

    const jsize audioLength = env->GetArrayLength(audioData);
    jfloat *audio = env->GetFloatArrayElements(audioData, nullptr);
    if (audio == nullptr) {
        env->ReleaseStringUTFChars(language, languageChars);
        env->ReleaseStringUTFChars(initialPrompt, promptChars);
        return nullptr;
    }

    jclass listenerClass = env->GetObjectClass(progressListener);
    jmethodID onProgress = listenerClass == nullptr
        ? nullptr
        : env->GetMethodID(listenerClass, "onProgress", "(I)V");
    if (listenerClass != nullptr) {
        env->DeleteLocalRef(listenerClass);
    }
    JavaVM *javaVm = nullptr;
    if (onProgress == nullptr || env->GetJavaVM(&javaVm) != JNI_OK) {
        env->ReleaseFloatArrayElements(audioData, audio, JNI_ABORT);
        env->ReleaseStringUTFChars(language, languageChars);
        env->ReleaseStringUTFChars(initialPrompt, promptChars);
        return nullptr;
    }
    jobject listenerGlobal = env->NewGlobalRef(progressListener);
    if (listenerGlobal == nullptr) {
        env->ReleaseFloatArrayElements(audioData, audio, JNI_ABORT);
        env->ReleaseStringUTFChars(language, languageChars);
        env->ReleaseStringUTFChars(initialPrompt, promptChars);
        return nullptr;
    }

    ProgressCallbackData callbackData{javaVm, listenerGlobal, onProgress, attemptId};
    whisper_full_params params = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    params.print_realtime = false;
    params.print_progress = false;
    params.print_timestamps = false;
    params.print_special = false;
    params.translate = false;
    params.language = languageChars;
    params.initial_prompt = promptChars;
    params.no_context = true;
    params.no_timestamps = true;
    params.suppress_nst = true;
    params.single_segment = true;
    params.max_tokens = 128;
    params.temperature_inc = 0.0f;
    params.greedy.best_of = 1;
    params.n_threads = std::max(1, std::min(4, static_cast<int>(std::thread::hardware_concurrency())));
    params.audio_ctx = std::min(
        std::max(1, static_cast<int>(audioContextTokens)),
        whisper_model_n_audio_ctx(context)
    );
    params.progress_callback = reportProgress;
    params.progress_callback_user_data = &callbackData;
    params.abort_callback = shouldAbort;
    params.abort_callback_user_data = &callbackData;

    const auto inferenceStartedAt = std::chrono::steady_clock::now();
    __android_log_print(
        ANDROID_LOG_INFO,
        kWhisperDiagnosticsTag,
        "attempt=%lld phase=whisper_full_start audioMs=%lld threads=%d",
        static_cast<long long>(attemptId),
        static_cast<long long>(audioLength) * 1000 / 16000,
        params.n_threads
    );
    const int result = whisper_full(context, params, audio, audioLength);
    const auto inferenceDurationMs = std::chrono::duration_cast<std::chrono::milliseconds>(
        std::chrono::steady_clock::now() - inferenceStartedAt
    ).count();
    __android_log_print(
        result == 0 ? ANDROID_LOG_INFO : ANDROID_LOG_ERROR,
        kWhisperDiagnosticsTag,
        "attempt=%lld phase=whisper_full_complete durationMs=%lld result=%d",
        static_cast<long long>(attemptId),
        static_cast<long long>(inferenceDurationMs),
        result
    );
    env->DeleteGlobalRef(listenerGlobal);
    env->ReleaseFloatArrayElements(audioData, audio, JNI_ABORT);
    env->ReleaseStringUTFChars(language, languageChars);
    env->ReleaseStringUTFChars(initialPrompt, promptChars);
    if (result != 0) {
        throwIllegalState(env, "Whisper could not transcribe the audio.");
        return nullptr;
    }

    std::string text;
    const int segmentCount = whisper_full_n_segments(context);
    for (int i = 0; i < segmentCount; ++i) {
        text += whisper_full_get_segment_text(context, i);
    }
    return env->NewStringUTF(text.c_str());
}
