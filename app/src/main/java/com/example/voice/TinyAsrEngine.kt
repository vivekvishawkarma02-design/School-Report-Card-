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
    external fun supports(model: String): Boolean
    external fun transcribe(model: String, samples: ShortArray): String?
}

internal class TinyAsrEngine(
    private val models: LocalAsrModelManager,
    private val language: String,
    private val pack: ModelPack?
) : OnDeviceAsrEngine {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val finish = CompletableDeferred<Unit>()
    private val started = CompletableDeferred<Boolean>()
    private var audio: Deferred<ShortArray>? = null
    private var verifiedFile: File? = null
    override val isModelReady get() = verifiedFile != null

    override suspend fun initializeModel(): Boolean {
        val candidate = pack ?: return false
        verifiedFile = withContext(Dispatchers.IO) {
            if ("arm64-v8a" !in Build.SUPPORTED_ABIS) return@withContext null
            val file = models.verified(language, candidate) ?: return@withContext null
            System.loadLibrary("tinyasr_jni")
            file.takeIf { TinyAsrNative.supports(it.absolutePath) }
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
        val file = verifiedFile ?: return ""
        val pcm = audio?.await() ?: return ""
        return withContext(Dispatchers.Default) {
            if (pcm.isEmpty()) "" else TinyAsrNative.transcribe(file.absolutePath, pcm).orEmpty()
        }
    }

    override fun release() {
        finish.complete(Unit)
        scope.cancel()
        audio = null
        verifiedFile = null
    }

    private companion object { const val RATE = 16000 }
}
