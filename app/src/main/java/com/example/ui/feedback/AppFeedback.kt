package com.example.ui.feedback

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import com.example.domain.RegionalLanguageRegistry
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.design.DesignTokens
import com.example.ui.design.StatusTone
import com.example.ui.design.semanticColorsFor
import com.example.ui.designsystem.LogoLoadingCard
import com.example.ui.theme.AppTheme
import com.example.ui.theme.LocalGlassStyle
import com.example.ui.theme.LocalMotionConfig
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class FeedbackType {
    SUCCESS,
    ERROR,
    INFO
}

sealed interface FeedbackText {
    data class Plain(val value: String) : FeedbackText
    data class Resource(
        @StringRes val resId: Int,
        val formatArgs: List<Any> = emptyList()
    ) : FeedbackText

    fun signatureKey(): String = when (this) {
        is Plain -> FeedbackSanitizer.sanitizeMessage(value).trim()
        is Resource -> "res:$resId:${formatArgs.joinToString(",")}"
    }
}

@Composable
fun FeedbackText.resolveComposable(): String {
    val context = LocalContext.current
    return remember(this, context) {
        resolve(context)
    }
}

fun FeedbackText.resolve(context: Context): String {
    val raw = when (this) {
        is FeedbackText.Plain -> value
        is FeedbackText.Resource -> {
            if (formatArgs.isEmpty()) {
                context.getString(resId)
            } else {
                context.getString(resId, *formatArgs.toTypedArray())
            }
        }
    }
    return FeedbackSanitizer.sanitizeMessage(raw)
}

object FeedbackSanitizer {
    private val STACK_TRACE_LINE_REGEX = Regex("""(?m)^\s*at\s+[\w.$]+\([^)]*\).*$""")
    private val EXCEPTION_PREFIX_REGEX = Regex(
        """(?i)\b(?:java|kotlin|kotlinx|android|androidx|com\.google\.firebase)\.[a-z0-9_.$]*Exception:\s*"""
    )
    private val AADHAAR_REGEX = Regex("""\b(\d{4})[\s-]?(\d{4})[\s-]?(\d{4})\b""")
    private val PHONE_REGEX = Regex("""(?<!\d)(?:\+91[\s-]?)?([6-9]\d{5})(\d{4})(?!\d)""")
    private val EMAIL_REGEX = Regex("""\b([A-Za-z0-9._%+-])[A-Za-z0-9._%+-]*@([A-Za-z0-9.-]+\.[A-Za-z]{2,})\b""")

    fun sanitizeMessage(raw: String): String {
        val withoutStack = raw
            .replace(STACK_TRACE_LINE_REGEX, "")
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("Caused by:", ignoreCase = true) }
            .firstOrNull()
            .orEmpty()
            .replace(EXCEPTION_PREFIX_REGEX, "")
            .trim()

        if (withoutStack.isEmpty()) {
            return "अनुरोध पूरा नहीं हो सका। कृपया फिर कोशिश करें।"
        }

        return withoutStack
            .replace(AADHAAR_REGEX) { match ->
                "XXXX-XXXX-${match.groupValues[3]}"
            }
            .replace(PHONE_REGEX) { match ->
                "XXXXXX${match.groupValues[2]}"
            }
            .replace(EMAIL_REGEX) { match ->
                "${match.groupValues[1]}***@${match.groupValues[2]}"
            }
    }

    fun isLikelyErrorMessage(message: String): Boolean {
        val lower = message.lowercase()
        return lower.contains("error") ||
            lower.contains("fail") ||
            lower.contains("could not") ||
            lower.contains("cannot") ||
            lower.contains("unable") ||
            lower.contains("invalid") ||
            lower.contains("denied") ||
            lower.contains("missing") ||
            lower.contains("please select") ||
            lower.contains("please pick") ||
            lower.contains("नहीं") ||
            lower.contains("त्रुटि") ||
            lower.contains("गड़बड़") ||
            lower.contains("असफल") ||
            lower.contains("कृपया")
    }
}

data class FeedbackBannerItem(
    val id: Long,
    val type: FeedbackType,
    val text: FeedbackText,
    val actionLabel: FeedbackText? = null,
    val onAction: (() -> Unit)? = null,
    val isRetryAction: Boolean = false,
    val autoDismissMs: Long = FeedbackController.DEFAULT_AUTO_DISMISS_MS
)

data class FeedbackDialogRequest(
    val id: Long,
    val title: FeedbackText,
    val message: FeedbackText,
    val confirmLabel: FeedbackText? = null,
    val cancelLabel: FeedbackText? = null,
    val onConfirm: (() -> Unit)? = null,
    val onCancel: (() -> Unit)? = null,
    val onRetry: (() -> Unit)? = null,
    val destructive: Boolean = false,
    val isErrorDialog: Boolean = false
)

data class FeedbackLoadingState(
    val id: Long,
    val message: FeedbackText,
    val onCancel: (() -> Unit)? = null,
    val isTakingLonger: Boolean = false,
    val progress: Float? = null,
    val progressLabel: String? = null
)

class FeedbackController(
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val loadingShowDelayMs: Long = LOADING_SHOW_DELAY_MS,
    private val loadingMinVisibleMs: Long = LOADING_MIN_VISIBLE_MS
) {
    companion object {
        const val DEFAULT_AUTO_DISMISS_MS = 2_500L
        const val PREEMPT_SHORT_DISMISS_MS = 450L
        const val DUPLICATE_SUPPRESSION_WINDOW_MS = 2_000L
        const val LOADING_SHOW_DELAY_MS = 300L
        const val LOADING_MIN_VISIBLE_MS = 500L
        const val LOADING_TAKING_LONGER_MS = 10_000L
    }

    private val idGenerator = AtomicLong(1L)
    private val lock = Any()

    private val _activeBanner = MutableStateFlow<FeedbackBannerItem?>(null)
    val activeBanner: StateFlow<FeedbackBannerItem?> = _activeBanner.asStateFlow()

    private val _activeDialog = MutableStateFlow<FeedbackDialogRequest?>(null)
    val activeDialog: StateFlow<FeedbackDialogRequest?> = _activeDialog.asStateFlow()

    /** Immediate logical loading state (non-null for the full duration of an operation). */
    private val _loadingState = MutableStateFlow<FeedbackLoadingState?>(null)
    val loadingState: StateFlow<FeedbackLoadingState?> = _loadingState.asStateFlow()

    /**
     * UI-presented loading state with anti-flash / anti-flicker timing:
     * - Shown only after [loadingShowDelayMs] (~300ms) so fast ops never flash a spinner.
     * - Once shown, held for at least [loadingMinVisibleMs] (~500ms) so it never flickers off.
     */
    private val _visibleLoadingState = MutableStateFlow<FeedbackLoadingState?>(null)
    val visibleLoadingState: StateFlow<FeedbackLoadingState?> = _visibleLoadingState.asStateFlow()

    private val pendingQueue = ArrayDeque<FeedbackBannerItem>()
    private val recentSignatures = LinkedHashMap<String, Long>()
    private val dismissedBannerIds = LinkedHashSet<Long>()

    private var bannerAutoDismissJob: Job? = null
    private var loadingShowJob: Job? = null
    private var loadingHideJob: Job? = null
    private var loadingEscalationJob: Job? = null
    private var visibleLoadingShownAtMs: Long = 0L

    val queuedBannerCount: Int
        get() = synchronized(lock) { pendingQueue.size }

    fun isBannerDismissed(id: Long): Boolean = synchronized(lock) {
        dismissedBannerIds.contains(id)
    }

    fun showSuccess(message: String): Boolean =
        enqueueBanner(
            type = FeedbackType.SUCCESS,
            text = FeedbackText.Plain(message)
        )

    fun showSuccess(@StringRes resId: Int, vararg formatArgs: Any): Boolean =
        enqueueBanner(
            type = FeedbackType.SUCCESS,
            text = FeedbackText.Resource(resId, formatArgs.toList())
        )

    fun showInfo(
        message: String,
        actionLabel: String? = null,
        onAction: (() -> Unit)? = null
    ): Boolean = enqueueBanner(
        type = FeedbackType.INFO,
        text = FeedbackText.Plain(message),
        actionLabel = actionLabel?.let { FeedbackText.Plain(it) },
        onAction = onAction,
        isRetryAction = false
    )

    fun showInfo(
        @StringRes resId: Int,
        vararg formatArgs: Any,
        @StringRes actionLabelResId: Int? = null,
        onAction: (() -> Unit)? = null
    ): Boolean = enqueueBanner(
        type = FeedbackType.INFO,
        text = FeedbackText.Resource(resId, formatArgs.toList()),
        actionLabel = actionLabelResId?.let { FeedbackText.Resource(it) },
        onAction = onAction,
        isRetryAction = false
    )

    fun showError(
        message: String,
        retry: (() -> Unit)? = null,
        severe: Boolean = false
    ): Boolean {
        val cleanText = FeedbackText.Plain(message)
        if (severe) {
            showErrorDialog(cleanText, retry)
            return true
        }
        return enqueueBanner(
            type = FeedbackType.ERROR,
            text = cleanText,
            actionLabel = if (retry != null) FeedbackText.Resource(R.string.feedback_retry_label) else null,
            onAction = retry,
            isRetryAction = retry != null
        )
    }

    fun showError(
        @StringRes resId: Int,
        vararg formatArgs: Any,
        retry: (() -> Unit)? = null,
        severe: Boolean = false
    ): Boolean {
        val resText = FeedbackText.Resource(resId, formatArgs.toList())
        if (severe) {
            showErrorDialog(resText, retry)
            return true
        }
        return enqueueBanner(
            type = FeedbackType.ERROR,
            text = resText,
            actionLabel = if (retry != null) FeedbackText.Resource(R.string.feedback_retry_label) else null,
            onAction = retry,
            isRetryAction = retry != null
        )
    }

    fun showResult(
        ok: Boolean,
        message: String,
        retry: (() -> Unit)? = null
    ): Boolean {
        return if (ok) {
            showSuccess(message)
        } else {
            showError(message, retry = retry)
        }
    }

    fun showSmartMessage(
        message: String,
        retry: (() -> Unit)? = null
    ): Boolean {
        val trimmed = message.trim()
        if (trimmed.isEmpty()) return false
        return if (FeedbackSanitizer.isLikelyErrorMessage(trimmed)) {
            showError(trimmed, retry = retry)
        } else {
            showSuccess(trimmed)
        }
    }

    fun confirm(
        title: String,
        message: String,
        confirmLabel: String? = null,
        onConfirm: () -> Unit,
        destructive: Boolean = false,
        cancelLabel: String? = null,
        onCancel: (() -> Unit)? = null
    ) {
        _activeDialog.value = FeedbackDialogRequest(
            id = idGenerator.getAndIncrement(),
            title = FeedbackText.Plain(title),
            message = FeedbackText.Plain(message),
            confirmLabel = confirmLabel?.let { FeedbackText.Plain(it) },
            cancelLabel = cancelLabel?.let { FeedbackText.Plain(it) },
            onConfirm = onConfirm,
            onCancel = onCancel,
            destructive = destructive,
            isErrorDialog = false
        )
    }

    fun confirm(
        @StringRes titleResId: Int,
        @StringRes messageResId: Int,
        @StringRes confirmLabelResId: Int? = null,
        onConfirm: () -> Unit,
        destructive: Boolean = false,
        @StringRes cancelLabelResId: Int? = null,
        onCancel: (() -> Unit)? = null
    ) {
        _activeDialog.value = FeedbackDialogRequest(
            id = idGenerator.getAndIncrement(),
            title = FeedbackText.Resource(titleResId),
            message = FeedbackText.Resource(messageResId),
            confirmLabel = confirmLabelResId?.let { FeedbackText.Resource(it) },
            cancelLabel = cancelLabelResId?.let { FeedbackText.Resource(it) },
            onConfirm = onConfirm,
            onCancel = onCancel,
            destructive = destructive,
            isErrorDialog = false
        )
    }

    private fun showErrorDialog(
        message: FeedbackText,
        retry: (() -> Unit)?
    ) {
        _activeDialog.value = FeedbackDialogRequest(
            id = idGenerator.getAndIncrement(),
            title = FeedbackText.Resource(R.string.feedback_error_title),
            message = message,
            onRetry = retry,
            destructive = true,
            isErrorDialog = true
        )
    }

    fun dismissDialog() {
        _activeDialog.value = null
    }

    fun showLoading(
        message: String,
        onCancel: (() -> Unit)? = null,
        progress: Float? = null,
        progressLabel: String? = null
    ) {
        startLoading(
            text = FeedbackText.Plain(message),
            onCancel = onCancel,
            progress = progress,
            progressLabel = progressLabel
        )
    }

    fun showLoading(
        @StringRes resId: Int,
        vararg formatArgs: Any,
        onCancel: (() -> Unit)? = null,
        progress: Float? = null,
        progressLabel: String? = null
    ) {
        startLoading(
            text = FeedbackText.Resource(resId, formatArgs.toList()),
            onCancel = onCancel,
            progress = progress,
            progressLabel = progressLabel
        )
    }

    fun updateLoadingProgress(
        progress: Float?,
        progressLabel: String? = null,
        message: String? = null
    ) {
        val current = _loadingState.value ?: return
        val updated = current.copy(
            progress = progress?.coerceIn(0f, 1f),
            progressLabel = progressLabel ?: current.progressLabel,
            message = if (message != null) FeedbackText.Plain(message) else current.message
        )
        _loadingState.value = updated
        val visible = _visibleLoadingState.value
        if (visible != null && visible.id == current.id) {
            _visibleLoadingState.value = updated
        }
    }

    private fun startLoading(
        text: FeedbackText,
        onCancel: (() -> Unit)?,
        progress: Float? = null,
        progressLabel: String? = null
    ) {
        val loadingId = idGenerator.getAndIncrement()
        loadingShowJob?.cancel()
        loadingHideJob?.cancel()
        loadingEscalationJob?.cancel()

        val initialState = FeedbackLoadingState(
            id = loadingId,
            message = text,
            onCancel = onCancel,
            isTakingLonger = false,
            progress = progress?.coerceIn(0f, 1f),
            progressLabel = progressLabel
        )
        _loadingState.value = initialState

        val alreadyVisible = _visibleLoadingState.value != null
        if (loadingShowDelayMs <= 0L || alreadyVisible) {
            _visibleLoadingState.value = initialState
            if (!alreadyVisible) {
                visibleLoadingShownAtMs = clockMs()
            }
        } else {
            loadingShowJob = scope.launch {
                delay(loadingShowDelayMs)
                val active = _loadingState.value
                if (active != null && active.id == loadingId) {
                    _visibleLoadingState.value = active
                    visibleLoadingShownAtMs = clockMs()
                }
            }
        }

        loadingEscalationJob = scope.launch {
            delay(LOADING_TAKING_LONGER_MS)
            val current = _loadingState.value
            if (current != null && current.id == loadingId) {
                val escalated = current.copy(isTakingLonger = true)
                _loadingState.value = escalated
                val visible = _visibleLoadingState.value
                if (visible != null && visible.id == loadingId) {
                    _visibleLoadingState.value = escalated
                }
            }
        }
    }

    fun hideLoading(immediate: Boolean = false) {
        loadingShowJob?.cancel()
        loadingShowJob = null
        loadingEscalationJob?.cancel()
        loadingEscalationJob = null
        loadingHideJob?.cancel()
        loadingHideJob = null

        val previousVisible = _visibleLoadingState.value
        _loadingState.value = null

        if (previousVisible == null) {
            // Fast operation finished before 300ms show-delay elapsed -> never shown, no flash.
            return
        }
        if (immediate || loadingMinVisibleMs <= 0L) {
            _visibleLoadingState.value = null
            return
        }
        val elapsedMs = (clockMs() - visibleLoadingShownAtMs).coerceAtLeast(0L)
        val remainingMs = (loadingMinVisibleMs - elapsedMs).coerceAtLeast(0L)
        if (remainingMs == 0L) {
            _visibleLoadingState.value = null
        } else {
            val shownId = previousVisible.id
            loadingHideJob = scope.launch {
                delay(remainingMs)
                val currentVisible = _visibleLoadingState.value
                if (_loadingState.value == null && currentVisible != null && currentVisible.id == shownId) {
                    _visibleLoadingState.value = null
                }
            }
        }
    }

    suspend fun <T> withLoading(
        message: String,
        onCancel: (() -> Unit)? = null,
        block: suspend () -> T
    ): T {
        showLoading(message = message, onCancel = onCancel)
        return try {
            block()
        } finally {
            hideLoading()
        }
    }

    suspend fun <T> withLoading(
        @StringRes resId: Int,
        vararg formatArgs: Any,
        onCancel: (() -> Unit)? = null,
        block: suspend () -> T
    ): T {
        showLoading(resId = resId, formatArgs = formatArgs, onCancel = onCancel)
        return try {
            block()
        } finally {
            hideLoading()
        }
    }

    fun dismissCurrentBanner(bannerId: Long? = null) {
        var nextToDisplay: FeedbackBannerItem? = null
        synchronized(lock) {
            val current = _activeBanner.value ?: return
            if (bannerId != null && current.id != bannerId) return
            dismissedBannerIds.add(current.id)
            bannerAutoDismissJob?.cancel()
            bannerAutoDismissJob = null
            while (pendingQueue.isNotEmpty()) {
                val candidate = pendingQueue.removeFirst()
                if (!dismissedBannerIds.contains(candidate.id)) {
                    nextToDisplay = candidate
                    break
                }
            }
            _activeBanner.value = nextToDisplay
        }
        nextToDisplay?.let { scheduleAutoDismiss(it) }
    }

    private fun enqueueBanner(
        type: FeedbackType,
        text: FeedbackText,
        actionLabel: FeedbackText? = null,
        onAction: (() -> Unit)? = null,
        isRetryAction: Boolean = false
    ): Boolean {
        val signature = "${type.name}:${text.signatureKey()}"
        val now = clockMs()
        var startedImmediately: FeedbackBannerItem? = null
        var shortenCurrentToPreempt: FeedbackBannerItem? = null

        synchronized(lock) {
            val previousTime = recentSignatures[signature]
            if (previousTime != null && (now - previousTime) in 0 until DUPLICATE_SUPPRESSION_WINDOW_MS) {
                return false
            }
            recentSignatures[signature] = now
            if (recentSignatures.size > 64) {
                val firstKey = recentSignatures.keys.firstOrNull()
                if (firstKey != null) recentSignatures.remove(firstKey)
            }

            val item = FeedbackBannerItem(
                id = idGenerator.getAndIncrement(),
                type = type,
                text = text,
                actionLabel = actionLabel,
                onAction = onAction,
                isRetryAction = isRetryAction,
                autoDismissMs = DEFAULT_AUTO_DISMISS_MS
            )

            val current = _activeBanner.value
            if (current == null) {
                _activeBanner.value = item
                startedImmediately = item
            } else {
                pendingQueue.addLast(item)
                shortenCurrentToPreempt = current
            }
        }

        startedImmediately?.let {
            scheduleAutoDismiss(it)
        } ?: shortenCurrentToPreempt?.let {
            scheduleAutoDismiss(it, overrideDelayMs = PREEMPT_SHORT_DISMISS_MS)
        }
        return true
    }

    private fun scheduleAutoDismiss(
        item: FeedbackBannerItem,
        overrideDelayMs: Long? = null
    ) {
        bannerAutoDismissJob?.cancel()
        val delayMs = overrideDelayMs ?: item.autoDismissMs
        bannerAutoDismissJob = scope.launch {
            delay(delayMs)
            dismissCurrentBanner(item.id)
        }
    }
}

val LocalFeedbackController = staticCompositionLocalOf<FeedbackController> {
    FeedbackController()
}

@Composable
fun AppFeedbackHost(
    controller: FeedbackController,
    isHindi: Boolean = false,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val activeBanner by controller.activeBanner.collectAsStateWithLifecycle()
    val activeDialog by controller.activeDialog.collectAsStateWithLifecycle()
    val visibleLoadingState by controller.visibleLoadingState.collectAsStateWithLifecycle()
    val reduceMotion = LocalMotionConfig.current.reduceMotion || com.example.ui.design.LocalIsLowRamDevice.current
    val lastLoadingForFade = remember { androidx.compose.runtime.mutableStateOf<FeedbackLoadingState?>(null) }
    if (visibleLoadingState != null) {
        lastLoadingForFade.value = visibleLoadingState
    }

    CompositionLocalProvider(LocalFeedbackController provides controller) {
        Box(modifier = modifier.fillMaxSize()) {
            content()

            // 1. Bottom non-stacking Banner overlay (never overlaps top bars or tab strips)
            val enterTransition = if (reduceMotion) {
                EnterTransition.None
            } else {
                slideInVertically(
                    initialOffsetY = { it },
                    animationSpec = tween(
                        durationMillis = com.example.ui.design.DesignTokens.Motion.STANDARD_MS,
                        easing = com.example.ui.design.DesignTokens.Motion.enterEasing
                    )
                ) + fadeIn(animationSpec = tween(durationMillis = com.example.ui.design.DesignTokens.Motion.MICRO_MS))
            }
            val exitTransition = if (reduceMotion) {
                ExitTransition.None
            } else {
                slideOutVertically(
                    targetOffsetY = { it },
                    animationSpec = tween(
                        durationMillis = com.example.ui.design.DesignTokens.Motion.MICRO_MS,
                        easing = com.example.ui.design.DesignTokens.Motion.exitEasing
                    )
                ) + fadeOut(animationSpec = tween(durationMillis = com.example.ui.design.DesignTokens.Motion.MICRO_MS))
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                    )
                    .padding(start = 12.dp, top = 12.dp, end = 12.dp, bottom = 96.dp)
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
            ) {
                AnimatedVisibility(
                    visible = activeBanner != null,
                    enter = enterTransition,
                    exit = exitTransition
                ) {
                    val banner = activeBanner
                    if (banner != null && !controller.isBannerDismissed(banner.id)) {
                        FeedbackTopBannerCard(
                            item = banner,
                            isHindi = isHindi,
                            onDismiss = { controller.dismissCurrentBanner(banner.id) }
                        )
                    }
                }
            }

            // 2. Centered Confirmation or Severe Error Dialog overlay
            val dialog = activeDialog
            if (dialog != null) {
                FeedbackModalDialogOverlay(
                    request = dialog,
                    isHindi = isHindi,
                    onDismiss = { controller.dismissDialog() }
                )
            }

            // 3. Centered Branded Blocking Loading Card overlay (150-200ms fade, Back interception)
            val loadingEnter = if (reduceMotion) {
                EnterTransition.None
            } else {
                fadeIn(tween(durationMillis = com.example.ui.design.DesignTokens.Motion.STANDARD_MS))
            }
            val loadingExit = if (reduceMotion) {
                ExitTransition.None
            } else {
                fadeOut(tween(durationMillis = com.example.ui.design.DesignTokens.Motion.MICRO_MS))
            }
            AnimatedVisibility(
                visible = visibleLoadingState != null,
                enter = loadingEnter,
                exit = loadingExit
            ) {
                val loading = visibleLoadingState ?: lastLoadingForFade.value
                if (loading != null) {
                    BackHandler(enabled = visibleLoadingState != null) {
                        val cancelHandler = loading.onCancel
                        if (cancelHandler != null) {
                            controller.hideLoading(immediate = true)
                            cancelHandler.invoke()
                        }
                        // Non-cancellable loading consumes Back so user cannot back out mid-write
                    }
                    FeedbackBlockingLoadingOverlay(
                        state = loading,
                        isHindi = isHindi,
                        onCancelRequested = loading.onCancel?.let { cancelHandler ->
                            {
                                controller.hideLoading(immediate = true)
                                cancelHandler.invoke()
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun localizedFeedbackRes(@StringRes baseRes: Int, @StringRes hiRes: Int, isHindi: Boolean): String {
    val active = RegionalLanguageRegistry.activeLanguageCode.value
    val resId = when {
        active == RegionalLanguageRegistry.DEFAULT_CODE -> if (isHindi) hiRes else baseRes
        active == "hi" -> hiRes
        else -> baseRes
    }
    return stringResource(resId)
}

@Composable
private fun FeedbackTopBannerCard(
    item: FeedbackBannerItem,
    isHindi: Boolean,
    onDismiss: () -> Unit
) {
    val isDark = AppTheme.colors.isDark
    val message = item.text.resolveComposable()
    val retryDefaultLabel = localizedFeedbackRes(R.string.feedback_retry_label, R.string.feedback_retry_label_hi, isHindi)
    val dismissLabel = localizedFeedbackRes(R.string.feedback_dismiss_label, R.string.feedback_dismiss_label_hi, isHindi)

    val tone = when (item.type) {
        FeedbackType.SUCCESS -> StatusTone.SUCCESS
        FeedbackType.ERROR -> StatusTone.ERROR
        FeedbackType.INFO -> StatusTone.INFO
    }
    val semantic = semanticColorsFor(tone = tone, isDark = isDark)
    val icon = when (item.type) {
        FeedbackType.SUCCESS -> Icons.Default.CheckCircle
        FeedbackType.ERROR -> Icons.Default.ErrorOutline
        FeedbackType.INFO -> Icons.Default.Info
    }
    val containerColor = semantic.container
    val contentColor = semantic.content
    val borderColor = semantic.border

    val liveMode = if (item.type == FeedbackType.ERROR) {
        LiveRegionMode.Assertive
    } else {
        LiveRegionMode.Polite
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("feedback_banner")
            .semantics {
                liveRegion = liveMode
                contentDescription = message
            }
            .pointerInput(item.id) {
                var accumulatedDy = 0f
                detectVerticalDragGestures(
                    onDragStart = { accumulatedDy = 0f },
                    onVerticalDrag = { _, dragAmount ->
                        accumulatedDy += dragAmount
                        if (accumulatedDy < -24f) {
                            onDismiss()
                        }
                    }
                )
            },
        shape = RoundedCornerShape(DesignTokens.Radius.card),
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = DesignTokens.Elevation.floatingActionBar,
        shadowElevation = DesignTokens.Elevation.floatingActionBar
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = borderColor,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = contentColor,
                    maxLines = 4,
                    softWrap = true,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = dismissLabel,
                        tint = contentColor
                    )
                }
            }
            if (item.onAction != null) {
                val actionText = item.actionLabel?.resolveComposable() ?: retryDefaultLabel
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 8.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = {
                            val action = item.onAction
                            onDismiss()
                            action.invoke()
                        },
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .let { mod ->
                                if (item.isRetryAction) {
                                    mod.testTag("feedback_retry_button")
                                } else {
                                    mod
                                }
                            },
                        colors = ButtonDefaults.textButtonColors(contentColor = contentColor)
                    ) {
                        Text(
                            text = actionText,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            maxLines = 2,
                            softWrap = true,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

private data class BannerVisualPalette(
    val container: Color,
    val content: Color,
    val border: Color,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FeedbackModalDialogOverlay(
    request: FeedbackDialogRequest,
    isHindi: Boolean,
    onDismiss: () -> Unit
) {
    val glassStyle = LocalGlassStyle.current
    val scrimAlpha = if (glassStyle.glassEnabled) 0.56f else 0.62f
    val titleText = request.title.resolveComposable()
    val messageText = request.message.resolveComposable()

    val confirmText = request.confirmLabel?.resolveComposable()
        ?: localizedFeedbackRes(R.string.feedback_confirm_label, R.string.feedback_confirm_label_hi, isHindi)
    val cancelText = request.cancelLabel?.resolveComposable()
        ?: localizedFeedbackRes(R.string.feedback_cancel_label, R.string.feedback_cancel_label_hi, isHindi)
    val okText = localizedFeedbackRes(R.string.feedback_ok_label, R.string.feedback_ok_label_hi, isHindi)
    val retryText = localizedFeedbackRes(R.string.feedback_retry_label, R.string.feedback_retry_label_hi, isHindi)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = scrimAlpha))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    request.onCancel?.invoke()
                    onDismiss()
                }
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .testTag("feedback_dialog")
                .semantics {
                    liveRegion = LiveRegionMode.Assertive
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                ),
            shape = RoundedCornerShape(DesignTokens.Radius.dialog),
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(
                width = 1.dp,
                color = if (request.destructive) {
                    MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                }
            ),
            tonalElevation = DesignTokens.Elevation.dialog,
            shadowElevation = DesignTokens.Elevation.dialog
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (request.destructive) {
                            Icons.Default.WarningAmber
                        } else {
                            Icons.Default.Info
                        },
                        contentDescription = null,
                        tint = if (request.destructive) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.size(26.dp)
                    )
                    Text(
                        text = titleText,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        softWrap = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Text(
                    text = messageText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    softWrap = true
                )

                Spacer(modifier = Modifier.height(4.dp))

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (request.isErrorDialog) {
                        OutlinedButton(
                            onClick = {
                                request.onCancel?.invoke()
                                onDismiss()
                            },
                            modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        ) {
                            Text(text = okText, softWrap = true)
                        }
                        if (request.onRetry != null) {
                            Button(
                                onClick = {
                                    val retry = request.onRetry
                                    onDismiss()
                                    retry.invoke()
                                },
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                    .testTag("feedback_retry_button")
                            ) {
                                Text(text = retryText, softWrap = true)
                            }
                        }
                    } else {
                        OutlinedButton(
                            onClick = {
                                request.onCancel?.invoke()
                                onDismiss()
                            },
                            modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        ) {
                            Text(text = cancelText, softWrap = true)
                        }
                        Button(
                            onClick = {
                                val confirm = request.onConfirm
                                onDismiss()
                                confirm?.invoke()
                            },
                            modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
                            colors = if (request.destructive) {
                                ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError
                                )
                            } else {
                                ButtonDefaults.buttonColors()
                            }
                        ) {
                            Text(text = confirmText, softWrap = true)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FeedbackBlockingLoadingOverlay(
    state: FeedbackLoadingState,
    isHindi: Boolean,
    onCancelRequested: (() -> Unit)? = state.onCancel
) {
    val glassStyle = LocalGlassStyle.current
    val backdropAlpha = if (glassStyle.glassEnabled) 0.52f else 0.60f
    val primaryText = state.message.resolveComposable()
    val takingLongerText = localizedFeedbackRes(R.string.feedback_taking_longer, R.string.feedback_taking_longer_hi, isHindi)
    val cancelLabel = localizedFeedbackRes(R.string.feedback_cancel_label, R.string.feedback_cancel_label_hi, isHindi)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = backdropAlpha))
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent()
                    }
                }
            }
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        LogoLoadingCard(
            message = primaryText,
            isHindi = isHindi,
            progress = state.progress,
            progressLabel = state.progressLabel,
            isTakingLonger = state.isTakingLonger,
            takingLongerText = takingLongerText,
            cancelLabel = cancelLabel,
            onCancel = onCancelRequested
        )
    }
}
