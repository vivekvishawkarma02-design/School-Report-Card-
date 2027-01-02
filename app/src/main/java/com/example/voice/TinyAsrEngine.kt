package com.example.voice

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import androidx.annotation.Keep
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

@Keep
internal object TinyAsrNative {
    external fun version(): Int
    external fun transcribe(model: String, vad: String, lang: String, context: String, samples: ShortArray): ByteArray?
}

internal fun tinyAsrAvailable(): Boolean = try {
    if (Build.SUPPORTED_ABIS.firstOrNull() != "arm64-v8a") false
    else {
        System.loadLibrary("tinyasr_jni")
        TinyAsrNative.version() >= 11
    }
} catch (_: LinkageError) {
    false
} catch (_: SecurityException) {
    false
}

internal fun decodeTinyWords(bytes: ByteArray?): String {
    if (bytes == null) return ""
    return buildString {
        bytes.toString(Charsets.UTF_8).lineSequence().filter { it.isNotBlank() }.forEach { line ->
            val words = org.json.JSONArray(line)
            for (i in 0 until words.length()) {
                val word = words.getJSONObject(i)
                if (isNotEmpty() && !word.optBoolean("join", false)) append(' ')
                append(word.getString("text"))
            }
        }
    }.trim()
}

internal class TinyAsrEngine(
    private val models: LocalAsrModelManager,
    private val language: String
) : OnDeviceAsrEngine {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val finish = CompletableDeferred<Unit>()
    private val started = CompletableDeferred<Boolean>()
    private var audio: Deferred<ShortArray>? = null
    private var files: Pair<File, File>? = null
    override val isModelReady get() = files != null

    override suspend fun initializeModel(): Boolean {
        files = withContext(Dispatchers.IO) {
            if (!tinyAsrAvailable()) return@withContext null
            val pack = TelegramSpeech.group(language).speech
            val model = models.verified(language, pack) ?: return@withContext null
            val vad = models.detector() ?: return@withContext null
            model to vad
        }
        return isModelReady
    }

    override suspend fun startListening(): Boolean {
        if (!isModelReady || audio != null) return false
        audio = scope.async { capture() }.also { task ->
            task.invokeOnCompletion { started.complete(false) }
        }
        return started.await()
    }

    @SuppressLint("MissingPermission") // The UI checks RECORD_AUDIO immediately before starting.
    private suspend fun capture(): ShortArray {
        val minimum = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        check(minimum > 0)
        val recorder = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT, maxOf(minimum, RATE / 2)
        )
        try {
            currentCoroutineContext().ensureActive()
            check(recorder.state == AudioRecord.STATE_INITIALIZED)
            recorder.startRecording()
            check(recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING)
            started.complete(true)
            val samples = ShortArray(RATE * 30)
            var size = 0
            while (!finish.isCompleted && size < samples.size) {
                currentCoroutineContext().ensureActive()
                val count = recorder.read(samples, size, minOf(1600, samples.size - size), AudioRecord.READ_NON_BLOCKING)
                check(count >= 0)
                if (count == 0) delay(12) else size += count
            }
            return samples.copyOf(size)
        } finally {
            runCatching { recorder.stop() }
            recorder.release()
        }
    }

    override suspend fun awaitEnd() { audio?.join() }

    override suspend fun stopAndTranscribe(): String {
        finish.complete(Unit)
        val (file, vad) = files ?: return ""
        val pcm = audio?.await() ?: return ""
        return withContext(Dispatchers.Default) {
            if (pcm.isEmpty()) "" else decodeTinyWords(
                TinyAsrNative.transcribe(
                    file.absolutePath, vad.absolutePath,
                    TelegramSpeech.language(language), TelegramSpeech.hints(language), pcm
                )
            )
        }
    }

    override fun release() {
        finish.complete(Unit)
        scope.cancel()
        audio = null
        files = null
    }

    private companion object { const val RATE = 16000 }
}
