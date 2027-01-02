#include <jni.h>

// CPU-only decoder extension point. Never advertise readiness or invent a transcript
// until a compatible decoder has been linked and the verified pack can be opened.
extern "C" JNIEXPORT jboolean JNICALL
Java_com_example_voice_TinyAsrNative_supports(JNIEnv*, jobject, jstring) {
    return JNI_FALSE;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_example_voice_TinyAsrNative_transcribe(JNIEnv*, jobject, jstring, jshortArray) {
    return nullptr;
}
