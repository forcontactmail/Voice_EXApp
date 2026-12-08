#include <jni.h>
#include <string>

#include "whisper.h"

namespace {

void throwIllegalState(JNIEnv *env, const char *message) {
    jclass exceptionClass = env->FindClass("java/lang/IllegalStateException");
    if (exceptionClass != nullptr) {
        env->ThrowNew(exceptionClass, message);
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

extern "C" JNIEXPORT jstring JNICALL
Java_com_voiceex_app_WhisperEngine_nativeTranscribe(
    JNIEnv *env,
    jobject,
    jlong contextPtr,
    jfloatArray audioData,
    jstring language,
    jstring initialPrompt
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

    whisper_full_params params = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    params.print_realtime = false;
    params.print_progress = false;
    params.print_timestamps = false;
    params.print_special = false;
    params.translate = false;
    params.language = languageChars;
    params.initial_prompt = promptChars;
    params.no_context = true;
    params.single_segment = false;
    params.n_threads = 4;

    const int result = whisper_full(context, params, audio, audioLength);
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
