package com.example.domain

import kotlinx.coroutines.CancellationException

/**
 * Context passed to post-leave side-effect hooks after a student leaving batch commits.
 * Contains ONLY safe identifiers and dates — NEVER Aadhaar/PAN/sensitive document numbers.
 */
data class LeavingHookContext(
    val orgId: String,
    val schoolDocId: String,
    val studentDocId: String,
    val studentAdmNo: String,
    val studentName: String,
    val session: String,
    val leftDateIso: String,
    val tcNumber: String = "",
    val triggeredAtMs: Long = System.currentTimeMillis(),
    val readOnlyWindowDays: Int = DEFAULT_READ_ONLY_WINDOW_DAYS
) {
    val readOnlyUntilMs: Long
        get() = triggeredAtMs + readOnlyWindowDays.coerceAtLeast(1).toLong() * MILLIS_PER_DAY

    companion object {
        const val DEFAULT_READ_ONLY_WINDOW_DAYS = 30
        const val MILLIS_PER_DAY = 86_400_000L
    }
}

/**
 * Outcome of executing a single [LeavingSideEffectHook].
 */
data class HookExecutionResult(
    val hookName: String,
    val succeeded: Boolean,
    val isNoOp: Boolean = false,
    val errorMessage: String? = null
)

/**
 * Base contract for side-effects executed after a student leaves the school.
 * Future chapters register concrete implementations in [LeavingSideEffects] without
 * modifying [StudentLeavingEngine].
 */
interface LeavingSideEffectHook {
    val hookName: String
    suspend fun onStudentLeft(context: LeavingHookContext): Result<Unit>
}

/**
 * Hook 1 (Transport — Chapter 5): revokes any active transport QR pass / secret token
 * issued for the student when they leave the school.
 */
interface TransportQrTokenRevoker : LeavingSideEffectHook {
    override val hookName: String get() = HOOK_NAME
    suspend fun revokeTransportQrTokens(context: LeavingHookContext): Result<Unit>
    override suspend fun onStudentLeft(context: LeavingHookContext): Result<Unit> =
        revokeTransportQrTokens(context)

    companion object {
        const val HOOK_NAME = "TransportQrTokenRevoker"
    }
}

/**
 * Hook 2 (Parent App Linking — later chapter): updates parent link access to
 * [ACCESS_READ_ONLY] for 30 days, after which it transitions to [ACCESS_REMOVED].
 */
interface ParentLinkAccessUpdater : LeavingSideEffectHook {
    override val hookName: String get() = HOOK_NAME
    suspend fun updateParentLinkAccess(
        context: LeavingHookContext,
        targetAccessState: String = ACCESS_READ_ONLY,
        readOnlyUntilMs: Long = context.readOnlyUntilMs
    ): Result<Unit>

    override suspend fun onStudentLeft(context: LeavingHookContext): Result<Unit> =
        updateParentLinkAccess(context, ACCESS_READ_ONLY, context.readOnlyUntilMs)

    companion object {
        const val HOOK_NAME = "ParentLinkAccessUpdater"
        const val ACCESS_READ_ONLY = "READ_ONLY"
        const val ACCESS_REMOVED = "REMOVED"
    }
}

/**
 * Hook 3 (Parent App Child Summary — later chapter): deactivates the student's parent-facing
 * summary document with a 30-day read-only grace window (`readOnlyUntilMs`).
 */
interface ChildSummaryDeactivator : LeavingSideEffectHook {
    override val hookName: String get() = HOOK_NAME
    suspend fun deactivateChildSummary(
        context: LeavingHookContext,
        readOnlyUntilMs: Long = context.readOnlyUntilMs
    ): Result<Unit>

    override suspend fun onStudentLeft(context: LeavingHookContext): Result<Unit> =
        deactivateChildSummary(context, context.readOnlyUntilMs)

    companion object {
        const val HOOK_NAME = "ChildSummaryDeactivator"
    }
}

object NoOpTransportQrTokenRevoker : TransportQrTokenRevoker {
    override suspend fun revokeTransportQrTokens(context: LeavingHookContext): Result<Unit> =
        Result.success(Unit)
}

object NoOpParentLinkAccessUpdater : ParentLinkAccessUpdater {
    override suspend fun updateParentLinkAccess(
        context: LeavingHookContext,
        targetAccessState: String,
        readOnlyUntilMs: Long
    ): Result<Unit> = Result.success(Unit)
}

object NoOpChildSummaryDeactivator : ChildSummaryDeactivator {
    override suspend fun deactivateChildSummary(
        context: LeavingHookContext,
        readOnlyUntilMs: Long
    ): Result<Unit> = Result.success(Unit)
}

/**
 * Single ordered registry of side-effects executed after a student leaving batch commits.
 *
 * Guarantees:
 * - Hooks run strictly in registration order.
 * - Each hook runs at most once per leaving execution.
 * - Any hook failure is caught, reported via [onHookError], and recorded in [HookExecutionResult];
 *   a failing hook NEVER rolls back the committed leave.
 */
class LeavingSideEffects(
    val hooks: List<LeavingSideEffectHook> = defaultHooks()
) {
    suspend fun executeAll(
        context: LeavingHookContext,
        onHookError: (hookName: String, error: Throwable) -> Unit = { _, _ -> }
    ): List<HookExecutionResult> {
        val results = ArrayList<HookExecutionResult>(hooks.size)
        for (hook in hooks) {
            val isNoOp = hook === NoOpTransportQrTokenRevoker ||
                hook === NoOpParentLinkAccessUpdater ||
                hook === NoOpChildSummaryDeactivator
            val outcome = try {
                val r = hook.onStudentLeft(context)
                if (r.isSuccess) {
                    HookExecutionResult(
                        hookName = hook.hookName,
                        succeeded = true,
                        isNoOp = isNoOp
                    )
                } else {
                    val ex = r.exceptionOrNull() ?: IllegalStateException("Hook ${hook.hookName} failed")
                    onHookError(hook.hookName, ex)
                    HookExecutionResult(
                        hookName = hook.hookName,
                        succeeded = false,
                        isNoOp = isNoOp,
                        errorMessage = ex.message ?: "Hook execution failed"
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                onHookError(hook.hookName, t)
                HookExecutionResult(
                    hookName = hook.hookName,
                    succeeded = false,
                    isNoOp = isNoOp,
                    errorMessage = t.message ?: t::class.java.simpleName
                )
            }
            results.add(outcome)
        }
        return results
    }

    companion object {
        fun defaultHooks(): List<LeavingSideEffectHook> = listOf(
            NoOpTransportQrTokenRevoker,
            NoOpParentLinkAccessUpdater,
            NoOpChildSummaryDeactivator
        )

        val DEFAULT = LeavingSideEffects(defaultHooks())
    }
}
