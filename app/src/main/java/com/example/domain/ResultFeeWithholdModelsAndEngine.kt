package com.example.domain

/**
 * [OWNER TO CONFIRM] Fee-Due Result Withhold Policy per `(orgId, schoolDocId)`.
 * Off by default; active only when BOTH Remote Config `result_fee_withhold_enabled` is true
 * AND school policy [enabled] is true.
 */
data class ResultFeeWithholdPolicy(
    val enabled: Boolean = false,
    val minDueThresholdRs: Int = 0,
    val holdMessageEn: String = DEFAULT_MESSAGE_EN,
    val holdMessageHi: String = DEFAULT_MESSAGE_HI,
    val updatedAtMs: Long = 0L
) {
    companion object {
        const val DEFAULT_MESSAGE_EN =
            "Result card preview and sharing are temporarily held until pending school fees are cleared."
        const val DEFAULT_MESSAGE_HI =
            "विद्यालय शुल्क बकाया जमा होने तक परीक्षा परिणाम कार्ड व साझा करना अस्थायी रूप से रोका गया है।"
    }
}

data class ResultWithholdDecision(
    val isWithheld: Boolean,
    val dueAmountRs: Int,
    val thresholdRs: Int,
    val messageEn: String,
    val messageHi: String,
    val canOwnerOverride: Boolean
)

object ResultFeeWithholdEngine {

    fun evaluate(
        featureFlagEnabled: Boolean,
        policy: ResultFeeWithholdPolicy,
        totalRemainingDueRs: Int,
        isOwnerOrAdmin: Boolean,
        ownerOverrideActive: Boolean = false
    ): ResultWithholdDecision {
        val safeDue = totalRemainingDueRs.coerceAtLeast(0)
        val safeThreshold = policy.minDueThresholdRs.coerceAtLeast(0)
        val policyTriggered = featureFlagEnabled && policy.enabled && safeDue > safeThreshold
        val withheld = policyTriggered && !(isOwnerOrAdmin && ownerOverrideActive)
        val msgEn = policy.holdMessageEn.ifBlank { ResultFeeWithholdPolicy.DEFAULT_MESSAGE_EN }
        val msgHi = policy.holdMessageHi.ifBlank { ResultFeeWithholdPolicy.DEFAULT_MESSAGE_HI }
        return ResultWithholdDecision(
            isWithheld = withheld,
            dueAmountRs = safeDue,
            thresholdRs = safeThreshold,
            messageEn = msgEn,
            messageHi = msgHi,
            canOwnerOverride = policyTriggered && isOwnerOrAdmin
        )
    }
}
