package com.example.domain

import java.text.SimpleDateFormat
import java.util.Locale

internal data class FeeReminder(
    val school: String,
    val student: String,
    val dueInr: Int,
    val dueDate: String,
    val phone: String,
    val hindi: Boolean
) {
    // Accept Indian mobile numbers only. Reject dial controls, extensions and USSD.
    val recipient: String? get() {
        val number = phone.filterNot { it in " ()-" }
        if (!number.matches(Regex("(?:[+]?91)?[6-9][0-9]{9}"))) return null
        return "+91" + number.takeLast(10)
    }

    val complete: Boolean get() {
        if (student.isBlank() || school.isBlank() || dueInr <= 0 ||
            !dueDate.matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}"))) return false
        return runCatching {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }.parse(dueDate)
        }.getOrNull() != null
    }

    fun manualScript(): String = if (hindi) {
        "नमस्ते, मैं $school से बोल रहा/रही हूँ। क्या मैं $student के अभिभावक से बात कर रहा/रही हूँ?\n\n" +
            "पुष्टि के बाद — ₹$dueInr की फ़ीस $dueDate तक देय है। अगर आपने भुगतान कर दिया है तो धन्यवाद। किसी सहायता के लिए कृपया स्कूल कार्यालय से संपर्क करें।"
    } else {
        "Hello, I’m calling from $school. Am I speaking to the guardian of $student?\n\n" +
            "After confirmation — The fee balance is ₹$dueInr, due by $dueDate. Thank you if already paid. Please contact the school office if you need help."
    }

    fun cloudScript(): String = if (hindi) {
        "नमस्ते, यह $school का स्वचालित सहायक है। क्या आप $student के अभिभावक हैं? " +
            "पुष्टि होने पर ही बताएं कि ₹$dueInr की फ़ीस $dueDate तक देय है। भुगतान हो चुका है तो धन्यवाद। सहायता के लिए स्कूल कार्यालय से संपर्क करें।"
    } else {
        "Hello, this is the automated assistant from $school. Are you the guardian of $student? " +
            "Only after confirmation, remind them that ₹$dueInr is due by $dueDate. Thank them if paid and refer questions to the school office."
    }
}

internal data class FeeCallConsent(
    val guardian: Boolean,
    val traiDlt: Boolean,
    val live: Boolean
)

internal fun interface FeeCallAdapter {
    suspend fun request(reminder: FeeReminder, maxSeconds: Int): Boolean
}

internal enum class FeeCallResult { BLOCKED, PREVIEW, ACCEPTED, UNCONFIRMED }

internal object FeeCallBridge {
    fun dialTarget(reminder: FeeReminder, guardianConfirmed: Boolean): String? =
        reminder.recipient?.takeIf { guardianConfirmed && reminder.complete }

    suspend fun submit(
        reminder: FeeReminder,
        consent: FeeCallConsent,
        remaining: Int,
        maxSeconds: Int,
        adapter: FeeCallAdapter?
    ): FeeCallResult {
        if (!reminder.complete || !consent.guardian || !consent.traiDlt || maxSeconds !in 60..120)
            return FeeCallResult.BLOCKED
        if (!consent.live) return FeeCallResult.PREVIEW
        if (remaining <= 0 || reminder.recipient == null || adapter == null) return FeeCallResult.BLOCKED
        return if (adapter.request(reminder, maxSeconds)) FeeCallResult.ACCEPTED else FeeCallResult.UNCONFIRMED
    }
}
