package com.example.util

import android.util.Log
import com.example.BuildConfig
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write")
}

/**
 * Carries the Firestore collection/document path and operation type alongside
 * the underlying exception so UI error dialogs and messages can display a small
 * technical line ("<collection path> / <operation>") without ever exposing data.
 */
class FirestoreOperationException(
    val collectionPath: String,
    val operationType: OperationType,
    cause: Throwable,
    val stepIndex: Int? = null,
    val totalSteps: Int? = null,
    val stepLabelEn: String? = null,
    val stepLabelHi: String? = null
) : Exception(cause.message, cause)

data class SyncErrorDetails(
    val friendlyMessage: String,
    val technicalLine: String,
    val stepLineEn: String = "",
    val stepLineHi: String = ""
)

/**
 * State for the centered step-aware error dialog on the Members & Access screen.
 */
data class MembersActionErrorDialogState(
    val titleEn: String,
    val titleHi: String,
    val stepProgressEn: String,
    val stepProgressHi: String,
    val friendlyMessageEn: String,
    val friendlyMessageHi: String,
    val technicalLine: String
) {
    val actionTitleEn: String get() = titleEn
    val actionTitleHi: String get() = titleHi
    val stepLineEn: String get() = stepProgressEn
    val stepLineHi: String get() = stepProgressHi
    val bilingualStepText: String
        get() = when {
            stepProgressEn.isNotBlank() && stepProgressHi.isNotBlank() -> "$stepProgressEn\n$stepProgressHi"
            stepProgressEn.isNotBlank() -> stepProgressEn
            else -> stepProgressHi
        }
}

const val SYNC_TECH_LINE_SEPARATOR = "\n__SYNC_TECH__:"

fun formatStepProgressLineEn(stepIndex: Int, totalSteps: Int, stepLabelEn: String): String {
    val cleanLabel = stepLabelEn.trim()
    if (stepIndex <= 0 || totalSteps <= 0 || cleanLabel.isBlank()) return ""
    return "Step $stepIndex of $totalSteps: $cleanLabel"
}

fun formatStepProgressLineHi(stepIndex: Int, totalSteps: Int, stepLabelHi: String): String {
    val cleanLabel = stepLabelHi.trim()
    if (stepIndex <= 0 || totalSteps <= 0 || cleanLabel.isBlank()) return ""
    return "चरण $stepIndex / $totalSteps: $cleanLabel"
}

fun formatBilingualStepProgressLine(
    stepIndex: Int?,
    totalSteps: Int?,
    stepLabelEn: String?,
    stepLabelHi: String?
): String {
    if (stepIndex == null || totalSteps == null || stepIndex <= 0 || totalSteps <= 0) return ""
    val en = formatStepProgressLineEn(stepIndex, totalSteps, stepLabelEn.orEmpty())
    val hi = formatStepProgressLineHi(stepIndex, totalSteps, stepLabelHi.orEmpty())
    return when {
        en.isNotBlank() && hi.isNotBlank() -> "$en • $hi"
        en.isNotBlank() -> en
        else -> hi
    }
}

fun extractFirestoreOperationException(exception: Throwable): FirestoreOperationException? =
    generateSequence(exception) { it.cause }
        .firstOrNull { it is FirestoreOperationException } as? FirestoreOperationException

/**
 * Sanitizes a Firestore path so only clean collection/document path segments appear
 * (never document field values, emails, phone numbers, or query payloads).
 */
fun sanitizeFirestorePathForDisplay(rawPath: String?): String {
    if (rawPath.isNullOrBlank()) return ""
    val cleaned = rawPath
        .trim()
        .substringBefore('?')
        .substringBefore(' ')
        .trim('/')
        .replace(Regex("/+"), "/")
    return cleaned.take(160)
}

/**
 * Formats the small technical line shown below friendly error text:
 * "<collection path> / <operation>" (no data).
 */
fun formatTechnicalErrorLine(
    path: String?,
    operationType: OperationType?
): String {
    val cleanPath = sanitizeFirestorePathForDisplay(path)
    if (cleanPath.isBlank() && operationType == null) return ""
    val resolvedPath = cleanPath.ifBlank { "firestore" }
    val resolvedOp = operationType?.value ?: OperationType.WRITE.value
    return "$resolvedPath / $resolvedOp"
}

/**
 * Extracts "<collection path> / <operation>" from a [FirestoreOperationException]
 * anywhere in the exception cause chain, falling back to optional explicit args.
 */
fun extractTechnicalErrorLine(
    exception: Throwable,
    fallbackPath: String? = null,
    fallbackOperation: OperationType? = null
): String {
    val opErr = extractFirestoreOperationException(exception)
    return if (opErr != null) {
        formatTechnicalErrorLine(opErr.collectionPath, opErr.operationType)
    } else {
        formatTechnicalErrorLine(fallbackPath, fallbackOperation)
    }
}

/**
 * Wraps [exception] in [FirestoreOperationException] unless it is already wrapped
 * or is a [CancellationException].
 */
fun wrapFirestoreOperationError(
    exception: Throwable,
    operationType: OperationType,
    path: String?,
    stepIndex: Int? = null,
    totalSteps: Int? = null,
    stepLabelEn: String? = null,
    stepLabelHi: String? = null
): Throwable {
    if (exception is CancellationException) return exception
    val existing = extractFirestoreOperationException(exception)
    if (existing != null) {
        if (existing.stepIndex == null && stepIndex != null) {
            return FirestoreOperationException(
                collectionPath = existing.collectionPath,
                operationType = existing.operationType,
                cause = existing.cause ?: existing,
                stepIndex = stepIndex,
                totalSteps = totalSteps,
                stepLabelEn = stepLabelEn,
                stepLabelHi = stepLabelHi
            )
        }
        return exception
    }
    val cleanPath = sanitizeFirestorePathForDisplay(path)
    if (cleanPath.isBlank()) return exception
    return FirestoreOperationException(
        collectionPath = cleanPath,
        operationType = operationType,
        cause = exception,
        stepIndex = stepIndex,
        totalSteps = totalSteps,
        stepLabelEn = stepLabelEn,
        stepLabelHi = stepLabelHi
    )
}

/**
 * Encodes a friendly sync error + technical line into a single repository syncError string
 * so [com.example.domain.OfflineSyncEngine.computeSyncUiState] can split them cleanly.
 */
fun formatTaggedSyncError(
    exception: Throwable,
    fallback: String,
    operationType: OperationType,
    path: String?,
    isHindi: Boolean = false
): String {
    val friendly = friendlyFirestoreErrorTextOnly(exception, fallback, isHindi)
    val tech = extractTechnicalErrorLine(exception, path, operationType)
    return if (tech.isBlank()) friendly else "$friendly$SYNC_TECH_LINE_SEPARATOR$tech"
}

fun buildSyncErrorDetails(
    exception: Throwable,
    fallback: String,
    isHindi: Boolean = false,
    path: String? = null,
    operationType: OperationType? = null
): SyncErrorDetails {
    val friendly = friendlyFirestoreErrorTextOnly(exception, fallback, isHindi)
    val tech = extractTechnicalErrorLine(exception, path, operationType)
    val opErr = extractFirestoreOperationException(exception)
    val stepEn = if (opErr?.stepIndex != null && opErr.totalSteps != null) {
        formatStepProgressLineEn(opErr.stepIndex, opErr.totalSteps, opErr.stepLabelEn.orEmpty())
    } else ""
    val stepHi = if (opErr?.stepIndex != null && opErr.totalSteps != null) {
        formatStepProgressLineHi(opErr.stepIndex, opErr.totalSteps, opErr.stepLabelHi.orEmpty())
    } else ""
    return SyncErrorDetails(
        friendlyMessage = friendly,
        technicalLine = tech,
        stepLineEn = stepEn,
        stepLineHi = stepHi
    )
}

fun buildMembersActionErrorDialogState(
    error: Throwable,
    actionTitleEn: String,
    actionTitleHi: String,
    fallbackActionMessage: String,
    fallbackHi: String = fallbackActionMessage,
    defaultStepIndex: Int = 1,
    defaultTotalSteps: Int = 1,
    defaultStepLabelEn: String = actionTitleEn.lowercase(),
    defaultStepLabelHi: String = actionTitleHi,
    defaultPath: String? = null,
    defaultOperation: OperationType? = null
): MembersActionErrorDialogState {
    val opErr = extractFirestoreOperationException(error)
    val sIdx = opErr?.stepIndex ?: defaultStepIndex
    val sTotal = opErr?.totalSteps ?: defaultTotalSteps
    val sEn = opErr?.stepLabelEn?.takeIf { it.isNotBlank() } ?: defaultStepLabelEn
    val sHi = opErr?.stepLabelHi?.takeIf { it.isNotBlank() } ?: defaultStepLabelHi
    return MembersActionErrorDialogState(
        titleEn = actionTitleEn,
        titleHi = actionTitleHi,
        stepProgressEn = formatStepProgressLineEn(sIdx, sTotal, sEn),
        stepProgressHi = formatStepProgressLineHi(sIdx, sTotal, sHi),
        friendlyMessageEn = friendlyFirestoreErrorTextOnly(error, fallbackActionMessage, isHindi = false),
        friendlyMessageHi = friendlyFirestoreErrorTextOnly(error, fallbackHi, isHindi = true),
        technicalLine = extractTechnicalErrorLine(error, defaultPath, defaultOperation)
    )
}

fun formatTechnicalLineLabel(technicalLine: String, isHindi: Boolean = false): String {
    val clean = technicalLine.trim()
    if (clean.isBlank()) return ""
    return if (isHindi) "तकनीकी: $clean" else "Technical: $clean"
}

fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?
): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException && it !is FirestoreOperationException }
        ?: exception

    val currentUser = try {
        FirebaseAuth.getInstance().currentUser
    } catch (_: Exception) {
        null
    }

    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    val cleanArea = buildString {
        append("firestore_")
        append(operationType.value)
        val topCollection = sanitizeFirestorePathForDisplay(path)
            .split('/')
            .filterIndexed { index, _ -> index % 2 == 0 }
            .joinToString("_")
            .take(36)
        if (topCollection.isNotBlank()) {
            append('_')
            append(topCollection)
        }
    }
    if (BuildConfig.DEBUG) {
        try {
            Log.e("FirestoreError", "Firestore Error: $jsonString")
        } catch (_: Throwable) {
            // Safe in pure JVM unit tests
        }
    }
    CrashReporter.recordNonFatal(rootError, cleanArea)
    return jsonString
}

/**
 * Returns only the friendly Hindi/English user-facing error message (no technical suffix).
 */
fun friendlyFirestoreErrorTextOnly(
    exception: Throwable,
    fallback: String,
    isHindi: Boolean = false
): String {
    val causes = generateSequence(exception) { it.cause }
    val fsErr = causes.firstOrNull { it is FirebaseFirestoreException } as? FirebaseFirestoreException
    return when (fsErr?.code) {
        FirebaseFirestoreException.Code.PERMISSION_DENIED ->
            if (isHindi) {
                "इस काम की अनुमति नहीं है। आगे क्या करें: स्कूल मालिक (Owner) से इस सेक्शन का एक्सेस मांगें।"
            } else {
                "You do not have permission for this action. Next step: ask the school Owner to enable access for you."
            }
        FirebaseFirestoreException.Code.UNAVAILABLE ->
            if (isHindi) {
                "अभी इंटरनेट बंद है। आपका डेटा फ़ोन में सुरक्षित है — इंटरनेट आते ही अपने आप सिंक हो जाएगा।"
            } else {
                "You are offline right now. Your change is saved on this device and will sync automatically when internet returns."
            }
        FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ->
            if (isHindi) {
                "नेटवर्क धीमा है। आगे क्या करें: इंटरनेट जांचें और कुछ सेकंड बाद फिर प्रयास करें।"
            } else {
                "The connection took too long. Next step: check your internet signal and tap Retry."
            }
        FirebaseFirestoreException.Code.NOT_FOUND ->
            if (isHindi) {
                "यह रिकॉर्ड नहीं मिला। हो सकता है किसी अन्य सदस्य ने इसे हटा दिया हो — स्क्रीन रिफ्रेश करके जांचें।"
            } else {
                "This record could not be found. Next step: go back and check the updated list."
            }
        FirebaseFirestoreException.Code.ALREADY_EXISTS ->
            if (isHindi) {
                "यह रिकॉर्ड पहले से मौजूद है। आगे क्या करें: सूची में खोजें और उसी रिकॉर्ड को एडिट करें।"
            } else {
                "This record already exists. Next step: search the list and edit the existing entry instead."
            }
        FirebaseFirestoreException.Code.UNAUTHENTICATED ->
            if (isHindi) {
                "आपका लॉगिन सत्र समाप्त हो गया है। आगे क्या करें: दोबारा साइन-इन करें।"
            } else {
                "Your sign-in session expired. Next step: sign in again to continue."
            }
        FirebaseFirestoreException.Code.FAILED_PRECONDITION ->
            if (isHindi) {
                "डेटाबेस इंडेक्स अभी तैयार नहीं है (कोड: IDX-01)। कृपया थोड़ी देर बाद फिर प्रयास करें या ऐप अपडेट जांचें।"
            } else {
                "A database index is still being prepared (Ref: IDX-01). Next step: check for an app update or try again in a few minutes."
            }
        else -> {
            val raw = fsErr?.localizedMessage
                ?: causes.firstOrNull { it !is FirestoreOperationException }?.localizedMessage
                ?: exception.localizedMessage
            if (raw.isNullOrBlank()) {
                fallback
            } else if (isHindi) {
                "$fallback ($raw) — कृपया जानकारी जांचकर फिर प्रयास करें।"
            } else {
                "$fallback ($raw). Please review the details and try again."
            }
        }
    }
}

/**
 * Returns the friendly Hindi/English message, and when [exception] carries a
 * [FirestoreOperationException] (path + operation), appends a small technical line
 * below the friendly text: "<collection path> / <operation>" (no data).
 */
fun friendlyFirestoreErrorMessage(
    exception: Throwable,
    fallback: String,
    isHindi: Boolean = false
): String {
    val friendly = friendlyFirestoreErrorTextOnly(exception, fallback, isHindi)
    val opErr = extractFirestoreOperationException(exception)
    val stepLine = formatBilingualStepProgressLine(
        stepIndex = opErr?.stepIndex,
        totalSteps = opErr?.totalSteps,
        stepLabelEn = opErr?.stepLabelEn,
        stepLabelHi = opErr?.stepLabelHi
    )
    val techLine = extractTechnicalErrorLine(exception)
    return buildString {
        append(friendly)
        if (stepLine.isNotBlank()) {
            append('\n')
            append(stepLine)
        }
        if (techLine.isNotBlank()) {
            append('\n')
            append(formatTechnicalLineLabel(techLine, isHindi))
        }
    }
}
