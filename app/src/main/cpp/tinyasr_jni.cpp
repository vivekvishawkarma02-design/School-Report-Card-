#include <jni.h>
#include <algorithm>
#include <cstring>
#include <memory>
#include <mutex>
#include <string>
#include <vector>
#include "tinyasr.h"

namespace {
struct Utf {
    JNIEnv *env;
    jstring value;
    const char *str;
    Utf(JNIEnv *e, jstring v) : env(e), value(v), str(e->GetStringUTFChars(v, nullptr)) {}
    ~Utf() { if (str) env->ReleaseStringUTFChars(value, str); }
};
std::mutex decodeLock;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_example_voice_TinyAsrNative_version(JNIEnv*, jobject) {
    return static_cast<jint>(tinyasr_version());
}

// The complete native session lives on one worker. No JNI handle escapes to a cancelled UI scope.
extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_example_voice_TinyAsrNative_transcribe(
        JNIEnv *env, jobject, jstring path, jstring vadPath, jstring language,
        jstring hints, jshortArray samples) {
    if (!path || !vadPath || !language || !hints || !samples) return nullptr;
    const jsize length = env->GetArrayLength(samples);
    if (length <= 0 || length > 30 * 16000 || tinyasr_version() < 11) return nullptr;
    try {
        std::lock_guard<std::mutex> guard(decodeLock);
        Utf asr(env, path);
        if (!asr.str) return nullptr;
        Utf vad(env, vadPath);
        if (!vad.str) return nullptr;
        Utf lang(env, language);
        if (!lang.str) return nullptr;
        Utf vocabulary(env, hints);
        if (!vocabulary.str) return nullptr;
        char error[512] = {};
        std::unique_ptr<tinyasr_models, decltype(&tinyasr_free)> model(
            tinyasr_load_file(asr.str, vad.str, error, sizeof(error)), tinyasr_free);
        if (!model) return nullptr;
        tinyasr_set_threads(model.get(), 2);
        std::unique_ptr<tinyasr_file, decltype(&tinyasr_file_free)> file(
            tinyasr_file_new(model.get(), lang.str, 0, error, sizeof(error)), tinyasr_file_free);
        if (!file) return nullptr;
        tinyasr_file_set_context(file.get(), nullptr, vocabulary.str, nullptr, 0.0f);
        std::vector<jshort> pcm(4096);
        std::vector<float> floats(4096);
        std::string json;
        auto drain = [&] {
            while (const char *words = tinyasr_file_next(file.get())) {
                json.append(words).push_back('\n');
                if (json.size() > 1024 * 1024) return false;
            }
            return true;
        };
        for (jsize offset = 0; offset < length; offset += 4096) {
            auto n = std::min<jsize>(4096, length - offset);
            env->GetShortArrayRegion(samples, offset, n, pcm.data());
            if (env->ExceptionCheck()) return nullptr;
            for (int i = 0; i < n; ++i) floats[i] = pcm[i] / 32768.0f;
            tinyasr_file_push(file.get(), floats.data(), n);
            if (!drain()) return nullptr;
        }
        tinyasr_file_finish(file.get());
        if (!drain() || json.empty()) return nullptr;
        auto n = static_cast<jsize>(json.size());
        auto out = env->NewByteArray(n);
        if (out) env->SetByteArrayRegion(out, 0, n, reinterpret_cast<const jbyte*>(json.data()));
        return out;
    } catch (...) {
        return nullptr;
    }
}
