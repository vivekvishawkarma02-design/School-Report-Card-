package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

// Prefer-offline alone is advisory. Require Android's dedicated on-device service.
internal class PlatformAsrEngine(private val context: Context, private val code: String) :
    OnDeviceAsrEngine, RecognitionListener {
    private var service: SpeechRecognizer? = null
    private val result = CompletableDeferred<String>()
    override val isModelReady get() = service != null

    override suspend fun initializeModel(): Boolean {
        if (Build.VERSION.SDK_INT < 31 || !SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) return false
        service = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        service?.setRecognitionListener(this)
        return isModelReady
    }

    override suspend fun startListening(): Boolean {
        val recognizer = service ?: return false
        recognizer.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, code + "-IN")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        })
        return true
    }

    override suspend fun awaitEnd() { result.join() }

    override suspend fun stopAndTranscribe(): String {
        if (!result.isCompleted) service?.stopListening()
        return withTimeoutOrNull(5000L) { result.await() }.orEmpty()
    }

    override fun release() {
        result.complete("")
        val recognizer = service
        service = null
        runCatching { recognizer?.cancel() }
        runCatching { recognizer?.destroy() }
    }

    override fun onResults(results: Bundle?) {
        result.complete(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty())
    }
    override fun onError(error: Int) { result.complete("") }
    override fun onReadyForSpeech(params: Bundle?) = Unit
    override fun onBeginningOfSpeech() = Unit
    override fun onRmsChanged(rmsdB: Float) = Unit
    override fun onBufferReceived(buffer: ByteArray?) = Unit
    override fun onEndOfSpeech() = Unit
    override fun onPartialResults(partialResults: Bundle?) = Unit
    override fun onEvent(eventType: Int, params: Bundle?) = Unit
}
