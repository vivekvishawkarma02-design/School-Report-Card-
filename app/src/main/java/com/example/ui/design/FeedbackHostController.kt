package com.example.ui.design

import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

/**
 * Feedback message categories supported by [FeedbackHost].
 */
enum class FeedbackKind {
    SUCCESS,
    ERROR,
    INFO,
    UNDO
}

/**
 * Immutable active feedback event displayed by [FeedbackHost].
 */
data class FeedbackMessage(
    val id: Long,
    val kind: FeedbackKind,
    val text: String,
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null,
    val durationMs: Long
)

/**
 * Single-slot app-wide feedback controller.
 *
 * Guarantees at most ONE visible message at any instant: posting a new message
 * immediately replaces the current message and cancels any pending auto-dismiss timer.
 */
class FeedbackHostController(
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
) {
    private val idCounter = AtomicLong(1L)
    private val lock = Any()
    private var dismissJob: Job? = null

    private val _currentMessage = MutableStateFlow<FeedbackMessage?>(null)
    val currentMessage: StateFlow<FeedbackMessage?> = _currentMessage.asStateFlow()

    fun showSuccess(text: String) {
        if (text.isBlank()) return
        post(
            kind = FeedbackKind.SUCCESS,
            text = text.trim(),
            durationMs = SUCCESS_DURATION_MS
        )
    }

    fun showError(text: String, retry: (() -> Unit)? = null) {
        if (text.isBlank()) return
        post(
            kind = FeedbackKind.ERROR,
            text = text.trim(),
            onAction = retry,
            durationMs = ERROR_DURATION_MS
        )
    }

    fun showInfo(text: String) {
        if (text.isBlank()) return
        post(
            kind = FeedbackKind.INFO,
            text = text.trim(),
            durationMs = INFO_DURATION_MS
        )
    }

    fun showUndo(text: String, onUndo: () -> Unit) {
        if (text.isBlank()) return
        post(
            kind = FeedbackKind.UNDO,
            text = text.trim(),
            onAction = onUndo,
            durationMs = UNDO_DURATION_MS
        )
    }

    fun dismiss() {
        synchronized(lock) {
            dismissJob?.cancel()
            dismissJob = null
            _currentMessage.value = null
        }
    }

    private fun post(
        kind: FeedbackKind,
        text: String,
        actionLabel: String? = null,
        onAction: (() -> Unit)? = null,
        durationMs: Long
    ) {
        val message = FeedbackMessage(
            id = idCounter.getAndIncrement(),
            kind = kind,
            text = text,
            actionLabel = actionLabel,
            onAction = onAction,
            durationMs = durationMs
        )
        synchronized(lock) {
            dismissJob?.cancel()
            _currentMessage.value = message
            dismissJob = scope.launch {
                delay(durationMs)
                synchronized(lock) {
                    if (_currentMessage.value?.id == message.id) {
                        _currentMessage.value = null
                    }
                }
            }
        }
    }

    companion object {
        const val SUCCESS_DURATION_MS: Long = 3_000L
        const val INFO_DURATION_MS: Long = 3_000L
        const val ERROR_DURATION_MS: Long = 5_000L
        const val UNDO_DURATION_MS: Long = 5_000L
    }
}

val LocalAppFeedbackHost = staticCompositionLocalOf<FeedbackHostController?> { null }
