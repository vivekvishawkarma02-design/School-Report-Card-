package com.example.domain

/**
 * ORG-CODE-2 — Pure Kotlin planner for assigning a single immutable 8-character alias code
 * (`orgCodes/{aliasCode}` -> same `orgId`) to an existing legacy organisation whose primary code
 * is longer than 8 characters.
 *
 * Immutability decision:
 * - An alias code is **set ONCE** by the Owner only and cannot be changed or removed afterwards.
 * - Rationale: keeps printed Parent/Transport slips permanently valid once distributed, prevents
 *   code-hoarding/churn across the 816M keyspace, and avoids stale `orgCodes/{oldAlias}` orphans.
 *
 * Security invariants:
 * - Zero Android / Firebase imports (pure JVM-testable).
 * - Gated strictly by `org_alias_code_enabled` Remote Config flag, Owner role, legacy primary
 *   code length (`> 8`), and empty `existingAliasCode`.
 */
sealed interface OrgCodeAliasEligibility {
    data object Eligible : OrgCodeAliasEligibility
    data object FlagDisabled : OrgCodeAliasEligibility
    data object NotOwner : OrgCodeAliasEligibility
    data class AlreadyHasAlias(val aliasDisplayCode: String) : OrgCodeAliasEligibility
    data object AlreadyShortCode : OrgCodeAliasEligibility
}

data class OrgCodeAliasDisplayInfo(
    val primaryRawCode: String,
    val primaryDisplayCode: String,
    val aliasRawCode: String,
    val aliasDisplayCode: String,
    val effectiveRawCode: String,
    val effectiveDisplayCode: String,
    val hasAlias: Boolean,
    val showLegacyCodeWarning: Boolean
)

object OrgCodeAliasPlanner {
    const val LEGACY_PRIMARY_MIN_LENGTH_EXCLUSIVE: Int = OrgCodeGenerator.CODE_LENGTH // > 8
    const val LEGACY_LONG_CODE_WARN_THRESHOLD: Int = 20
    const val MAX_RESERVATION_ATTEMPTS: Int = OrgCodeGenerator.DEFAULT_MAX_RESERVATION_ATTEMPTS

    fun evaluateEligibility(
        featureEnabled: Boolean,
        isOwner: Boolean,
        primaryCode: String,
        existingAliasCode: String
    ): OrgCodeAliasEligibility {
        if (!featureEnabled) return OrgCodeAliasEligibility.FlagDisabled
        if (!isOwner) return OrgCodeAliasEligibility.NotOwner
        val cleanAlias = existingAliasCode.trim()
        if (cleanAlias.isNotEmpty()) {
            return OrgCodeAliasEligibility.AlreadyHasAlias(
                aliasDisplayCode = OrgCodeGenerator.displayCode(cleanAlias)
            )
        }
        if (primaryCode.trim().length <= LEGACY_PRIMARY_MIN_LENGTH_EXCLUSIVE) {
            return OrgCodeAliasEligibility.AlreadyShortCode
        }
        return OrgCodeAliasEligibility.Eligible
    }

    /**
     * Generates and reserves an unused 8-character alias code using [OrgCodeGenerator.generateAvailableCode].
     * Explicitly skips any candidate that collides with [primaryCode].
     */
    suspend fun reserveAliasCode(
        featureEnabled: Boolean,
        isOwner: Boolean,
        primaryCode: String,
        existingAliasCode: String,
        maxAttempts: Int = MAX_RESERVATION_ATTEMPTS,
        generator: () -> String = OrgCodeGenerator::generateOrgCode,
        isAvailable: suspend (storageId: String) -> Result<Boolean>
    ): OrgCodeReservationResult {
        val eligibility = evaluateEligibility(
            featureEnabled = featureEnabled,
            isOwner = isOwner,
            primaryCode = primaryCode,
            existingAliasCode = existingAliasCode
        )
        if (eligibility != OrgCodeAliasEligibility.Eligible) {
            return OrgCodeReservationResult.Error(
                IllegalStateException("ALIAS_INELIGIBLE:${eligibility::class.simpleName}")
            )
        }
        val primaryStorage = OrgCodeGenerator.storageId(primaryCode)
        return OrgCodeGenerator.generateAvailableCode(
            maxAttempts = maxAttempts,
            generator = generator,
            isAvailable = { candidateStorageId ->
                if (candidateStorageId == primaryStorage) {
                    Result.success(false)
                } else {
                    isAvailable(candidateStorageId)
                }
            }
        )
    }

    /** Returns the code to show/share with staff, parents, and drivers (alias preferred when present). */
    fun effectiveCode(primaryCode: String, aliasCode: String): String =
        aliasCode.trim().ifBlank { primaryCode.trim() }

    /** Formats the effective share code (`UPPERCASE` for 8-char alias/new code, as-is for legacy). */
    fun effectiveDisplayCode(primaryCode: String, aliasCode: String): String =
        OrgCodeGenerator.displayCode(effectiveCode(primaryCode, aliasCode))

    /**
     * Warns about a long legacy school code (`> 20` chars) ONLY when no short alias code exists yet.
     */
    fun shouldWarnLegacyLongCode(primaryCode: String, aliasCode: String): Boolean {
        if (aliasCode.trim().isNotEmpty()) return false
        return primaryCode.trim().length > LEGACY_LONG_CODE_WARN_THRESHOLD
    }

    fun resolveDisplayInfo(primaryCode: String, aliasCode: String): OrgCodeAliasDisplayInfo {
        val cleanPrimary = primaryCode.trim()
        val cleanAlias = aliasCode.trim()
        val hasAlias = cleanAlias.isNotEmpty()
        val effectiveRaw = if (hasAlias) cleanAlias else cleanPrimary
        return OrgCodeAliasDisplayInfo(
            primaryRawCode = cleanPrimary,
            primaryDisplayCode = OrgCodeGenerator.displayCode(cleanPrimary),
            aliasRawCode = cleanAlias,
            aliasDisplayCode = if (hasAlias) OrgCodeGenerator.displayCode(cleanAlias) else "",
            effectiveRawCode = effectiveRaw,
            effectiveDisplayCode = OrgCodeGenerator.displayCode(effectiveRaw),
            hasAlias = hasAlias,
            showLegacyCodeWarning = shouldWarnLegacyLongCode(cleanPrimary, cleanAlias)
        )
    }

    /** Exact 4-key payload matching `A2(a)` in `firestore.rules` for `orgCodes/{aliasCode}`. */
    fun buildOrgCodeDocFields(
        orgId: String,
        orgName: String,
        ownerUid: String,
        createdAtValue: Any
    ): Map<String, Any> = mapOf(
        "orgId" to orgId.trim(),
        "name" to orgName.trim().take(120),
        "ownerUid" to ownerUid.trim(),
        "createdAt" to createdAtValue
    )

    /** Exact 2-key update map matching `y(['aliasCode'])` in `firestore.rules` for `organisations/{O}`. */
    fun buildOrgAliasUpdateFields(
        aliasStorageId: String,
        updatedAtValue: Any
    ): Map<String, Any> = mapOf(
        "aliasCode" to OrgCodeGenerator.storageId(aliasStorageId),
        "updatedAt" to updatedAtValue
    )
}
