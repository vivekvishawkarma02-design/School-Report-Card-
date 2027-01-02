package com.example.voice

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun appendDictation(previous: String, spoken: String): String =
    listOf(previous.trimEnd(), spoken.trim()).filter(String::isNotEmpty).joinToString(" ")

@Composable
internal fun VoiceInput(isHindi: Boolean, onInsert: (String) -> Unit) {
    if (!BuildConfig.OFFLINE_ASSISTANT) return
    val code = voiceCode(isHindi)
    key(code) { DictationSession(code, onInsert) }
}

@Composable
private fun DictationSession(code: String, onInsert: (String) -> Unit) {
    val context = LocalContext.current.applicationContext
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val scope = rememberCoroutineScope()
    var job by remember { mutableStateOf<Job?>(null) }
    var engine by remember { mutableStateOf<OfflineAsrSession?>(null) }
    var stop by remember { mutableStateOf<CompletableDeferred<Unit>?>(null) }
    var preview by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var permissionGranted by remember { mutableStateOf(false) }

    fun cancelSession() {
        job?.cancel()
        engine?.release()
        engine = null
        stop = null
        job = null
        status = ""
    }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                permissionGranted = false
                cancelSession()
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            cancelSession()
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (allowed) permissionGranted = true else status = VoiceText.denied(code)
    }
    // Permission results can arrive before ON_RESUME. Never restart a paused session automatically.
    val lifecycleState by lifecycle.currentStateFlow.collectAsState()
    LaunchedEffect(permissionGranted, lifecycleState) {
        if (!permissionGranted || lifecycleState != Lifecycle.State.RESUMED || job != null) return@LaunchedEffect
        permissionGranted = false
        status = "…"
        job = scope.launch {
            kotlinx.coroutines.yield()
            var session: OfflineAsrSession? = null
            try {
                val models = LocalAsrModelManager(context.filesDir)
                val active = OfflineAsrSession(
                    TinyAsrEngine(models, code),
                    PlatformAsrEngine(context, code)
                )
                session = active
                engine = active
                if (!active.initializeModel() || !active.startListening()) {
                    status = VoiceText.unavailable(code)
                    return@launch
                }
                val end = CompletableDeferred<Unit>()
                stop = end
                status = ""
                val automatic = launch { active.awaitEnd(); end.complete(Unit) }
                end.await()
                automatic.cancelAndJoin()
                stop = null
                status = "…"
                preview = active.stopAndTranscribe()
                status = if (preview.isBlank()) VoiceText.unavailable(code) else ""
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: LinkageError) {
                status = VoiceText.unavailable(code)
            } catch (_: Exception) {
                status = VoiceText.unavailable(code)
            } finally {
                session?.release()
                if (engine === session) {
                    engine = null
                    stop = null
                    job = null
                }
            }
        }
    }

    Column {
        if (preview.isNotBlank()) {
            Text(preview, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("voice_preview"))
            Row {
                TextButton(onClick = { onInsert(preview); preview = "" }) { Text(VoiceText.insert(code)) }
                TextButton(onClick = { preview = "" }) { Text(VoiceText.cancel(code)) }
            }
        } else {
            val listening = stop != null
            TextButton(
                modifier = Modifier.testTag("voice_mic"),
                enabled = job == null || listening,
                onClick = {
                    val end = stop
                    when {
                        end != null -> end.complete(Unit)
                        context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED ->
                            permissionGranted = true
                        else -> permission.launch(Manifest.permission.RECORD_AUDIO)
                    }
                }
            ) {
                Icon(if (listening) Icons.Default.Stop else Icons.Default.Mic, contentDescription = null) // decorative
                Text(if (listening) VoiceText.stop(code) else VoiceText.mic(code))
            }
            if (status.isNotEmpty()) Text(status, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
internal fun VoicePackControls(isHindi: Boolean) {
    if (!BuildConfig.OFFLINE_ASSISTANT) return
    val context = LocalContext.current.applicationContext
    val code = voiceCode(isHindi)
    val manager = remember(context) { LocalAsrModelManager(context.filesDir) }
    key(code) {
        val scope = rememberCoroutineScope()
        val group = remember(code) { TelegramSpeech.group(code) }
        var available by remember { mutableStateOf(false) }
        var bytes by remember { mutableStateOf(0L) }
        var shared by remember { mutableStateOf(0L) }
        var busy by remember { mutableStateOf(false) }
        var failed by remember { mutableStateOf(false) }
        var confirm by remember { mutableStateOf(false) }
        var percent by remember { mutableStateOf(0) }
        fun size(n: Long) = android.text.format.Formatter.formatFileSize(context, n)
        suspend fun refresh() {
            val sizes = withContext(Dispatchers.IO) { manager.storageBytes(code) to manager.detectorBytes() }
            bytes = sizes.first
            shared = sizes.second
        }
        LaunchedEffect(code) {
            refresh()
            available = withContext(Dispatchers.IO) { tinyAsrAvailable() }
        }
        if (available || bytes > 0L) {
            Column(Modifier.fillMaxWidth()) {
                Text(VoiceText.offline(code) + " · TinyASR", style = MaterialTheme.typography.titleSmall)
                Text(group.codes.joinToString(" / ") { it.uppercase(java.util.Locale.ROOT) },
                    style = MaterialTheme.typography.bodySmall)
                if (bytes > 0L) Text(size(bytes) + " + VAD " + size(shared), style = MaterialTheme.typography.bodySmall)
                val pending = group.speech.bytes + if (shared == 0L) TelegramSpeech.vad.bytes else 0L
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        modifier = Modifier.testTag("speech_pack_action"),
                        enabled = !busy,
                        onClick = {
                            if (bytes > 0L && !confirm) {
                                confirm = true
                            } else {
                                val remove = confirm
                                confirm = false
                                busy = true
                                failed = false
                                percent = 0
                                scope.launch {
                                    try {
                                        withContext(Dispatchers.IO) {
                                            if (remove) check(manager.removePack(code))
                                            else manager.download(code) { n, total ->
                                                percent = (n * 100 / total).toInt().coerceIn(0, 100)
                                            }
                                        }
                                    } catch (cancelled: CancellationException) {
                                        throw cancelled
                                    } catch (_: Exception) {
                                        failed = true
                                    } finally {
                                        refresh()
                                        busy = false
                                    }
                                }
                            }
                        }
                    ) {
                        Text(when {
                            busy -> "$percent%"
                            confirm -> VoiceText.removePack(code) + "?"
                            bytes > 0L -> VoiceText.removePack(code)
                            else -> VoiceText.download(code) + " · " + size(pending)
                        })
                    }
                    if (confirm) TextButton(onClick = { confirm = false }) { Text(VoiceText.cancel(code)) }
                }
                if (failed) Text(VoiceText.failed(code))
            }
        }
    }
}
