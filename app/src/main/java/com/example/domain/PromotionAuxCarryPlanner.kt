package com.example.domain

import java.security.MessageDigest

/**
 * TASK D6-2 — Pure Kotlin planner for auxiliary student data carry-forward after promotion.
 *
 * Zero Android / Firebase dependencies.
 * Matches existing `firestore.rules` constraints with ZERO rules edits:
 * - `studentInfo/{newDocId}`: exact 6 + 5 group maps (NO extra metadata allowed).
 *   Writer: `students:edit | studentRegister:edit | OWNER`. Delete: `OWNER` only.
 * - `studentDocuments/{newDocId}`: exact 7 top-level keys (NO extra top-level metadata).
 *   Writer: `students:edit | studentRegister:edit | OWNER`. Delete: `OWNER` only.
 * - `consentRecords/{newDocId}`: exact 7 top-level keys; nested `ConsentEntry` carries
 *   `carriedFromSession` & `carriedFromStudentId` (nested entry keys are unrestricted).
 *   `WITHDRAWN` is always sticky (never reverted to `GIVEN`); original `consentDateIso` preserved.
 *   Writer: `students:edit | studentRegister:edit | settings:edit | OWNER`. Delete: `OWNER` only.
 * - `studentAuthorizedPickups/{pkp_cf_<sha256_20>}`: exact 15 + optional 3 keys (NO extra metadata).
 *   Carry ONLY `active == true` rows.
 *   Writer/Delete: `studentRegister:edit | OWNER` ONLY.
 * - `studentFeeOverrides/{fovr_<sch>_<toSes>_<newDocId>}`: carries ONLY `concessionTypeId`
 *   and `installmentPlanId` (never `cellOverrides` or `stockDueCharges`), gated by
 *   `copyConcessionsAndInstallments` checkbox (default `true`).
 *   Writer: `fees:edit | sessionPromotion:edit | stock:edit | OWNER`.
 *   Delete: `fees:edit | sessionPromotion:edit | OWNER`.
 * - `libraryLoans`: NEVER duplicated (preserves `activeLoanByAccession` 1:1 invariant).
 *   Resolved via read-side lineage (`StudentLineageHelper`).
 */
enum class AuxCarryCollection(val wireKey: String, val labelHi: String, val labelEn: String) {
    STUDENT_INFO("studentInfo", "छात्र विस्तृत जानकारी", "Student Info"),
    STUDENT_DOCUMENTS("studentDocuments", "दस्तावेज़ चेकलिस्ट", "Document Checklist"),
    CONSENT_RECORDS("consentRecords", "सहमति रिकॉर्ड (DPDP)", "Consent Records (DPDP)"),
    AUTHORIZED_PICKUPS("studentAuthorizedPickups", "अधिकृत पिकअप व्यक्ति", "Authorized Pickups"),
    FEE_CONCESSION_INSTALLMENT("studentFeeOverrides", "फीस रियायत / किश्त योजना", "Concession & Installment Plan"),
    LIBRARY_LOANS("libraryLoans", "पुस्तकालय ऋण (रीड-ओनली लिंकेज)", "Library Loans (Read-Only Lineage)")
}

enum class AuxCarryDisposition {
    COPY,
    MERGE_EXISTING,
    SKIP_NO_SOURCE,
    SKIP_ALREADY_CARRIED,
    SKIP_NON_CARRY,
    SKIP_NO_PERMISSION,
    SKIP_OPTION_OFF,
    SKIP_INACTIVE_PICKUP,
    READ_ONLY_LINEAGE
}

data class AuxCarryPermissionSet(
    val canEditStudentInfo: Boolean = false,
    val canEditStudentDocuments: Boolean = false,
    val canEditConsentRecords: Boolean = false,
    val canEditAuthorizedPickups: Boolean = false,
    val canEditFeeOverrides: Boolean = false,
    val canDeleteOwnerOnly: Boolean = false,
    val canDeletePickups: Boolean = false,
    val canDeleteFeeOverrides: Boolean = false
) {
    companion object {
        fun allAllowed(): AuxCarryPermissionSet = AuxCarryPermissionSet(
            canEditStudentInfo = true,
            canEditStudentDocuments = true,
            canEditConsentRecords = true,
            canEditAuthorizedPickups = true,
            canEditFeeOverrides = true,
            canDeleteOwnerOnly = true,
            canDeletePickups = true,
            canDeleteFeeOverrides = true
        )

        fun fromAccessProfile(
            member: MemberAccessProfile?,
            schoolDocId: String
        ): AuxCarryPermissionSet {
            if (!OrgAccessEvaluator.isActive(member)) return AuxCarryPermissionSet()
            val m = member ?: return AuxCarryPermissionSet()
            if (m.role == OrgRole.OWNER) return allAllowed()
            if (!OrgAccessEvaluator.canAccessSchool(m, schoolDocId)) return AuxCarryPermissionSet()

            val editStudents = OrgAccessEvaluator.canEditModule(m, AppModule.STUDENTS)
            val editRegister = OrgAccessEvaluator.canEditModule(m, AppModule.STUDENT_REGISTER)
            val editSettings = OrgAccessEvaluator.canEditModule(m, AppModule.SETTINGS)
            val editFees = OrgAccessEvaluator.canEditModule(m, AppModule.FEES)
            val editPromo = OrgAccessEvaluator.canEditModule(m, AppModule.SESSION_PROMOTION)
            val editStock = OrgAccessEvaluator.canEditModule(m, AppModule.STOCK)

            return AuxCarryPermissionSet(
                canEditStudentInfo = editStudents || editRegister,
                canEditStudentDocuments = editStudents || editRegister,
                canEditConsentRecords = editStudents || editRegister || editSettings,
                canEditAuthorizedPickups = editRegister,
                canEditFeeOverrides = editFees || editPromo || editStock,
                canDeleteOwnerOnly = false,
                canDeletePickups = editRegister,
                canDeleteFeeOverrides = editFees || editPromo
            )
        }
    }
}

data class AuxCarryInputRow(
    val oldStudentDocId: String,
    val newStudentDocId: String,
    val decision: PromotionDecision,
    val newStudentName: String = "",
    val newAdmNo: String = "",
    val newClassName: String = "",
    val newSection: String = ""
)

data class AuxCarrySourceSnapshot(
    val studentInfoByDocId: Map<String, StudentInfoRecord> = emptyMap(),
    val studentDocumentsByDocId: Map<String, StudentDocumentsRecord> = emptyMap(),
    val consentRecordsByDocId: Map<String, StudentConsentRecord> = emptyMap(),
    val authorizedPickupsByStudentId: Map<String, List<AuthorizedPickupPerson>> = emptyMap(),
    val oldFeeOverridesByDocId: Map<String, StudentFeeOverride> = emptyMap(),
    val existingNewFeeOverridesByDocId: Map<String, StudentFeeOverride> = emptyMap(),
    val libraryLoans: List<LibraryLoanRecord> = emptyList(),
    val promotionRecordsForLineage: List<PromotionRecord> = emptyList()
)

sealed interface AuxCarryWriteOp {
    val collection: AuxCarryCollection
    val docId: String

    data class WriteStudentInfo(
        val record: StudentInfoRecord,
        val isMerge: Boolean
    ) : AuxCarryWriteOp {
        override val collection: AuxCarryCollection = AuxCarryCollection.STUDENT_INFO
        override val docId: String = record.studentId
    }

    data class WriteStudentDocuments(
        val record: StudentDocumentsRecord,
        val isMerge: Boolean
    ) : AuxCarryWriteOp {
        override val collection: AuxCarryCollection = AuxCarryCollection.STUDENT_DOCUMENTS
        override val docId: String = record.studentId
    }

    data class WriteConsentRecord(
        val record: StudentConsentRecord,
        val isMerge: Boolean
    ) : AuxCarryWriteOp {
        override val collection: AuxCarryCollection = AuxCarryCollection.CONSENT_RECORDS
        override val docId: String = record.studentId
    }

    data class WriteAuthorizedPickup(
        val person: AuthorizedPickupPerson
    ) : AuxCarryWriteOp {
        override val collection: AuxCarryCollection = AuxCarryCollection.AUTHORIZED_PICKUPS
        override val docId: String = person.id
    }

    data class WriteFeeOverrideConcession(
        val overrideRecord: StudentFeeOverride,
        val isNewDoc: Boolean
    ) : AuxCarryWriteOp {
        override val collection: AuxCarryCollection = AuxCarryCollection.FEE_CONCESSION_INSTALLMENT
        override val docId: String = overrideRecord.id
    }
}

data class AuxCarryCollectionSummary(
    val collection: AuxCarryCollection,
    val plannedWriteCount: Int = 0,
    val mergedCount: Int = 0,
    val skippedAlreadyCarriedCount: Int = 0,
    val skippedNoSourceCount: Int = 0,
    val skippedNonCarryCount: Int = 0,
    val skippedInactiveCount: Int = 0,
    val skippedNoPermissionCount: Int = 0,
    val skippedOptionOffCount: Int = 0,
    val blockedReasonHi: String = "",
    val blockedReasonEn: String = ""
) {
    val totalSkippedCount: Int
        get() = skippedAlreadyCarriedCount +
            skippedNoSourceCount +
            skippedNonCarryCount +
            skippedInactiveCount +
            skippedNoPermissionCount +
            skippedOptionOffCount
}

data class AuxCarryPreviewSummary(
    val fromSession: String,
    val toSession: String,
    val collections: List<AuxCarryCollectionSummary>,
    val libraryOpenBooksCount: Int = 0,
    val libraryPendingFinePaise: Long = 0L,
    val libraryAffectedStudentsCount: Int = 0,
    val copyConcessionsAndInstallments: Boolean = true
) {
    val totalWriteOps: Int get() = collections.sumOf { it.plannedWriteCount }
    fun summaryFor(collection: AuxCarryCollection): AuxCarryCollectionSummary? =
        collections.firstOrNull { it.collection == collection }
}

data class AuxCarryPlan(
    val writeOps: List<AuxCarryWriteOp>,
    val preview: AuxCarryPreviewSummary,
    val createdDocIdsByCollection: Map<AuxCarryCollection, List<String>>
) {
    fun chunkedOps(
        maxOpsPerBatch: Int = PromotionAuxCarryPlanner.MAX_BATCH_OPS
    ): List<List<AuxCarryWriteOp>> =
        writeOps.chunked(maxOpsPerBatch.coerceIn(1, PromotionAuxCarryPlanner.MAX_BATCH_OPS))
}

sealed interface AuxUndoOp {
    val collection: AuxCarryCollection
    val docId: String

    data class DeleteDoc(
        override val collection: AuxCarryCollection,
        override val docId: String
    ) : AuxUndoOp

    data class ClearConcessionAndInstallmentFields(
        override val docId: String,
        val updatedOverride: StudentFeeOverride
    ) : AuxUndoOp {
        override val collection: AuxCarryCollection = AuxCarryCollection.FEE_CONCESSION_INSTALLMENT
    }
}

data class AuxUndoPlan(
    val ops: List<AuxUndoOp>,
    val skippedNoPermissionCount: Int = 0,
    val skippedManualPickupCount: Int = 0
) {
    fun chunkedOps(
        maxOpsPerBatch: Int = PromotionAuxCarryPlanner.MAX_BATCH_OPS
    ): List<List<AuxUndoOp>> =
        ops.chunked(maxOpsPerBatch.coerceIn(1, PromotionAuxCarryPlanner.MAX_BATCH_OPS))
}

object PromotionAuxCarryPlanner {
    const val MAX_BATCH_OPS: Int = 400
    const val CARRIED_PICKUP_ID_PREFIX: String = "pkp_cf_"

    fun isCarriedPickupDocId(docId: String): Boolean =
        docId.trim().startsWith(CARRIED_PICKUP_ID_PREFIX)

    fun deterministicCarryPickupId(oldPickupId: String, newStudentDocId: String): String {
        val raw = "${oldPickupId.trim()}|${newStudentDocId.trim()}"
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) sb.append(String.format("%02x", b))
        return CARRIED_PICKUP_ID_PREFIX + sb.toString().take(20)
    }

    fun buildAuxCarryPlan(
        schoolId: String,
        fromSession: String,
        toSession: String,
        rows: List<AuxCarryInputRow>,
        sources: AuxCarrySourceSnapshot,
        permissions: AuxCarryPermissionSet,
        copyConcessionsAndInstallments: Boolean,
        nowMs: Long
    ): AuxCarryPlan {
        val safeNowMs = nowMs.coerceAtLeast(1_577_836_800_000L)
        val seenPairs = HashSet<String>()
        val ops = mutableListOf<AuxCarryWriteOp>()

        var infoWrite = 0; var infoNoSrc = 0; var infoSkipAlready = 0; var infoSkipNonCarry = 0; var infoSkipPerm = 0
        var docWrite = 0; var docNoSrc = 0; var docSkipAlready = 0; var docSkipNonCarry = 0; var docSkipPerm = 0
        var conWrite = 0; var conMerged = 0; var conNoSrc = 0; var conSkipAlready = 0; var conSkipNonCarry = 0; var conSkipPerm = 0
        var pkpWrite = 0; var pkpNoSrc = 0; var pkpSkipAlready = 0; var pkpSkipInactive = 0; var pkpSkipNonCarry = 0; var pkpSkipPerm = 0
        var feeWrite = 0; var feeMerged = 0; var feeNoSrc = 0; var feeSkipAlready = 0; var feeSkipNonCarry = 0; var feeSkipPerm = 0; var feeSkipOptOff = 0

        val createdByCol = LinkedHashMap<AuxCarryCollection, MutableList<String>>()
        fun trackCreated(col: AuxCarryCollection, id: String) {
            createdByCol.getOrPut(col) { mutableListOf() }.add(id)
        }

        val schoolLoans = sources.libraryLoans.filter { it.schoolId == schoolId }
        var libOpenBooks = 0
        var libPendingFinePaise = 0L
        var libAffectedStudents = 0
        val lineageSeen = HashSet<String>()

        for (row in rows) {
            val oldId = row.oldStudentDocId.trim()
            val newId = row.newStudentDocId.trim()
            if (oldId.isEmpty() || newId.isEmpty() || oldId == newId) continue
            if (!seenPairs.add("$oldId->$newId")) continue

            val shouldCarry = PromotionContinuityPlanner.shouldCarryDecision(row.decision)
            if (!shouldCarry) {
                infoSkipNonCarry++
                docSkipNonCarry++
                conSkipNonCarry++
                pkpSkipNonCarry++
                feeSkipNonCarry++
                continue
            }

            // 1. studentInfo
            val oldInfo = sources.studentInfoByDocId[oldId]?.takeIf { it.schoolId == schoolId && it.hasAnyData() }
            if (!permissions.canEditStudentInfo) {
                if (oldInfo != null) infoSkipPerm++ else infoNoSrc++
            } else if (oldInfo == null) {
                infoNoSrc++
            } else {
                val existingNewInfo = sources.studentInfoByDocId[newId]
                if (existingNewInfo != null && existingNewInfo.schoolId == schoolId && existingNewInfo.hasAnyData()) {
                    infoSkipAlready++
                } else {
                    val carriedInfo = oldInfo.copy(
                        studentId = newId,
                        schoolId = schoolId,
                        updatedAtMs = safeNowMs
                    )
                    ops.add(AuxCarryWriteOp.WriteStudentInfo(carriedInfo, isMerge = false))
                    trackCreated(AuxCarryCollection.STUDENT_INFO, newId)
                    infoWrite++
                }
            }

            // 2. studentDocuments
            val oldDocs = sources.studentDocumentsByDocId[oldId]?.takeIf {
                it.schoolId == schoolId && it.entries.isNotEmpty()
            }
            if (!permissions.canEditStudentDocuments) {
                if (oldDocs != null) docSkipPerm++ else docNoSrc++
            } else if (oldDocs == null) {
                docNoSrc++
            } else {
                val existingNewDocs = sources.studentDocumentsByDocId[newId]
                if (existingNewDocs != null && existingNewDocs.schoolId == schoolId && existingNewDocs.entries.isNotEmpty()) {
                    docSkipAlready++
                } else {
                    val carriedDocs = oldDocs.copy(
                        studentId = newId,
                        schoolId = schoolId,
                        updatedAtMs = safeNowMs
                    )
                    ops.add(AuxCarryWriteOp.WriteStudentDocuments(carriedDocs, isMerge = false))
                    trackCreated(AuxCarryCollection.STUDENT_DOCUMENTS, newId)
                    docWrite++
                }
            }

            // 3. consentRecords (DPDP — WITHDRAWN is sticky; original consentDateIso preserved)
            val oldConsent = sources.consentRecordsByDocId[oldId]?.takeIf {
                it.schoolId == schoolId && it.entries.isNotEmpty()
            }
            if (!permissions.canEditConsentRecords) {
                if (oldConsent != null) conSkipPerm++ else conNoSrc++
            } else if (oldConsent == null) {
                conNoSrc++
            } else {
                val existingNewConsent = sources.consentRecordsByDocId[newId]?.takeIf { it.schoolId == schoolId }
                val merged = mergeConsentRecords(
                    oldRecord = oldConsent,
                    newRecord = existingNewConsent,
                    schoolId = schoolId,
                    fromSession = fromSession,
                    oldStudentDocId = oldId,
                    newStudentDocId = newId,
                    nowMs = safeNowMs
                )
                if (merged == null) {
                    conSkipAlready++
                } else {
                    val isMerge = existingNewConsent != null
                    ops.add(AuxCarryWriteOp.WriteConsentRecord(merged, isMerge = isMerge))
                    if (!isMerge) trackCreated(AuxCarryCollection.CONSENT_RECORDS, newId)
                    conWrite++
                    if (isMerge) conMerged++
                }
            }

            // 4. studentAuthorizedPickups (active == true ONLY, deterministic pkp_cf_ ID)
            val oldPickups = sources.authorizedPickupsByStudentId[oldId].orEmpty()
                .filter { it.schoolId == schoolId }
            val activePickups = oldPickups.filter { it.active }
            val inactiveCount = oldPickups.size - activePickups.size
            pkpSkipInactive += inactiveCount

            if (!permissions.canEditAuthorizedPickups) {
                if (activePickups.isNotEmpty()) pkpSkipPerm += activePickups.size else if (oldPickups.isEmpty()) pkpNoSrc++
            } else if (activePickups.isEmpty()) {
                if (oldPickups.isEmpty()) pkpNoSrc++
            } else {
                val existingNewIds = sources.authorizedPickupsByStudentId[newId].orEmpty()
                    .filter { it.schoolId == schoolId }
                    .map { it.id }
                    .toSet()
                for (src in activePickups) {
                    val targetId = deterministicCarryPickupId(src.id, newId)
                    if (targetId in existingNewIds) {
                        pkpSkipAlready++
                        continue
                    }
                    val carried = src.copy(
                        id = targetId,
                        schoolId = schoolId,
                        studentId = newId,
                        studentAdmNo = row.newAdmNo.ifBlank { src.studentAdmNo },
                        studentName = row.newStudentName.ifBlank { src.studentName },
                        className = row.newClassName.ifBlank { src.className },
                        section = row.newSection.ifBlank { src.section },
                        active = true,
                        closedDateIso = "",
                        closedReason = "",
                        updatedAtMs = safeNowMs
                    )
                    ops.add(AuxCarryWriteOp.WriteAuthorizedPickup(carried))
                    trackCreated(AuxCarryCollection.AUTHORIZED_PICKUPS, targetId)
                    pkpWrite++
                }
            }

            // 5. studentFeeOverrides — ONLY concessionTypeId & installmentPlanId (Q6)
            val oldOv = sources.oldFeeOverridesByDocId[oldId]?.takeIf {
                it.schoolId == schoolId && (it.concessionTypeId.isNotBlank() || it.installmentPlanId.isNotBlank())
            }
            if (!copyConcessionsAndInstallments) {
                if (oldOv != null) feeSkipOptOff++ else feeNoSrc++
            } else if (!permissions.canEditFeeOverrides) {
                if (oldOv != null) feeSkipPerm++ else feeNoSrc++
            } else if (oldOv == null) {
                feeNoSrc++
            } else {
                val newOvId = StudentFeeOverride.makeDocId(schoolId, toSession, newId)
                val existingNewOv = sources.existingNewFeeOverridesByDocId[newId]
                    ?.takeIf { it.schoolId == schoolId }
                val mergedOv = buildConcessionCarryOverride(
                    oldOverride = oldOv,
                    existingNewOverride = existingNewOv,
                    newOverrideDocId = newOvId,
                    schoolId = schoolId,
                    toSession = toSession,
                    newStudentDocId = newId,
                    newStudentName = row.newStudentName,
                    nowMs = safeNowMs
                )
                if (mergedOv == null) {
                    feeSkipAlready++
                } else {
                    val isNewDoc = existingNewOv == null
                    ops.add(AuxCarryWriteOp.WriteFeeOverrideConcession(mergedOv, isNewDoc = isNewDoc))
                    if (isNewDoc) trackCreated(AuxCarryCollection.FEE_CONCESSION_INSTALLMENT, mergedOv.id)
                    feeWrite++
                    if (!isNewDoc) feeMerged++
                }
            }

            // 6. libraryLoans — READ-SIDE LINEAGE ONLY (Q9: never duplicated)
            if (schoolLoans.isNotEmpty() && lineageSeen.add(oldId)) {
                val lineageIds = StudentLineageHelper.resolveLineageIds(
                    schoolId = schoolId,
                    studentDocId = oldId,
                    promotionRecords = sources.promotionRecordsForLineage
                ) + setOf(oldId, newId)
                val clearance = LibraryPolicyEngine.computeStudentClearanceForLineage(
                    studentDocIds = lineageIds,
                    loans = schoolLoans
                )
                if (clearance.heldLoans.isNotEmpty() || clearance.totalPendingFinePaise > 0L) {
                    libOpenBooks += clearance.heldLoans.size
                    libPendingFinePaise += clearance.totalPendingFinePaise
                    libAffectedStudents++
                }
            }
        }

        val summaries = listOf(
            AuxCarryCollectionSummary(
                collection = AuxCarryCollection.STUDENT_INFO,
                plannedWriteCount = infoWrite,
                skippedAlreadyCarriedCount = infoSkipAlready,
                skippedNoSourceCount = infoNoSrc,
                skippedNonCarryCount = infoSkipNonCarry,
                skippedNoPermissionCount = infoSkipPerm,
                blockedReasonHi = if (!permissions.canEditStudentInfo) "students:edit या studentRegister:edit अनुमति आवश्यक" else "",
                blockedReasonEn = if (!permissions.canEditStudentInfo) "Requires students:edit or studentRegister:edit permission" else ""
            ),
            AuxCarryCollectionSummary(
                collection = AuxCarryCollection.STUDENT_DOCUMENTS,
                plannedWriteCount = docWrite,
                skippedAlreadyCarriedCount = docSkipAlready,
                skippedNoSourceCount = docNoSrc,
                skippedNonCarryCount = docSkipNonCarry,
                skippedNoPermissionCount = docSkipPerm,
                blockedReasonHi = if (!permissions.canEditStudentDocuments) "students:edit या studentRegister:edit अनुमति आवश्यक" else "",
                blockedReasonEn = if (!permissions.canEditStudentDocuments) "Requires students:edit or studentRegister:edit permission" else ""
            ),
            AuxCarryCollectionSummary(
                collection = AuxCarryCollection.CONSENT_RECORDS,
                plannedWriteCount = conWrite,
                mergedCount = conMerged,
                skippedAlreadyCarriedCount = conSkipAlready,
                skippedNoSourceCount = conNoSrc,
                skippedNonCarryCount = conSkipNonCarry,
                skippedNoPermissionCount = conSkipPerm,
                blockedReasonHi = if (!permissions.canEditConsentRecords) "students/studentRegister/settings:edit अनुमति आवश्यक" else "",
                blockedReasonEn = if (!permissions.canEditConsentRecords) "Requires students, studentRegister, or settings edit permission" else ""
            ),
            AuxCarryCollectionSummary(
                collection = AuxCarryCollection.AUTHORIZED_PICKUPS,
                plannedWriteCount = pkpWrite,
                skippedAlreadyCarriedCount = pkpSkipAlready,
                skippedNoSourceCount = pkpNoSrc,
                skippedNonCarryCount = pkpSkipNonCarry,
                skippedInactiveCount = pkpSkipInactive,
                skippedNoPermissionCount = pkpSkipPerm,
                blockedReasonHi = if (!permissions.canEditAuthorizedPickups) "studentRegister:edit या मालिक अनुमति आवश्यक" else "",
                blockedReasonEn = if (!permissions.canEditAuthorizedPickups) "Requires studentRegister:edit or Owner permission" else ""
            ),
            AuxCarryCollectionSummary(
                collection = AuxCarryCollection.FEE_CONCESSION_INSTALLMENT,
                plannedWriteCount = feeWrite,
                mergedCount = feeMerged,
                skippedAlreadyCarriedCount = feeSkipAlready,
                skippedNoSourceCount = feeNoSrc,
                skippedNonCarryCount = feeSkipNonCarry,
                skippedNoPermissionCount = feeSkipPerm,
                skippedOptionOffCount = feeSkipOptOff,
                blockedReasonHi = when {
                    !copyConcessionsAndInstallments -> "विकल्प बंद है"
                    !permissions.canEditFeeOverrides -> "fees/sessionPromotion/stock:edit अनुमति आवश्यक"
                    else -> ""
                },
                blockedReasonEn = when {
                    !copyConcessionsAndInstallments -> "Option disabled"
                    !permissions.canEditFeeOverrides -> "Requires fees, sessionPromotion, or stock edit permission"
                    else -> ""
                }
            ),
            AuxCarryCollectionSummary(
                collection = AuxCarryCollection.LIBRARY_LOANS,
                plannedWriteCount = 0,
                blockedReasonHi = "कॉपी नहीं की जाती — लिंकेज से पुराने ऋण/जुर्माना दिखता है",
                blockedReasonEn = "Not duplicated — old open books & fines resolved via lineage"
            )
        )

        val preview = AuxCarryPreviewSummary(
            fromSession = fromSession,
            toSession = toSession,
            collections = summaries,
            libraryOpenBooksCount = libOpenBooks,
            libraryPendingFinePaise = libPendingFinePaise,
            libraryAffectedStudentsCount = libAffectedStudents,
            copyConcessionsAndInstallments = copyConcessionsAndInstallments
        )

        return AuxCarryPlan(
            writeOps = ops,
            preview = preview,
            createdDocIdsByCollection = createdByCol
        )
    }

    /**
     * Merges DPDP consent entries from [oldRecord] into [newRecord] for [newStudentDocId].
     * Returns `null` if no change is needed (idempotent re-run).
     *
     * Rules (Q8):
     * - Original `consentDateIso` is ALWAYS preserved.
     * - `WITHDRAWN` is sticky: if either old or new is `WITHDRAWN`, result stays `WITHDRAWN`.
     * - Newly carried entries record `carriedFromSession` and `carriedFromStudentId`.
     */
    fun mergeConsentRecords(
        oldRecord: StudentConsentRecord,
        newRecord: StudentConsentRecord?,
        schoolId: String,
        fromSession: String,
        oldStudentDocId: String,
        newStudentDocId: String,
        nowMs: Long
    ): StudentConsentRecord? {
        val merged = LinkedHashMap<String, ConsentEntry>()
        if (newRecord != null) {
            merged.putAll(newRecord.entries)
        }
        var changed = false

        for ((purposeKey, oldEntry) in oldRecord.entries) {
            val cleanKey = purposeKey.trim().take(48)
            if (cleanKey.isEmpty()) continue
            val current = merged[cleanKey]

            val carriedEntry = oldEntry.copy(
                purposeKey = cleanKey,
                carriedFromSession = oldEntry.carriedFromSession.ifBlank { fromSession.trim().take(30) },
                carriedFromStudentId = oldEntry.carriedFromStudentId.ifBlank { oldStudentDocId.trim().take(128) }
            )

            when {
                current == null -> {
                    merged[cleanKey] = carriedEntry
                    changed = true
                }
                oldEntry.status == ConsentStatus.WITHDRAWN && current.status != ConsentStatus.WITHDRAWN -> {
                    // Enforce sticky WITHDRAWN across promotion
                    merged[cleanKey] = carriedEntry
                    changed = true
                }
                current.status == ConsentStatus.PENDING && oldEntry.status == ConsentStatus.GIVEN -> {
                    merged[cleanKey] = carriedEntry
                    changed = true
                }
                else -> {
                    // Preserve existing new-session entry (including new-session WITHDRAWN or GIVEN)
                }
            }
        }

        if (!changed) return null
        return StudentConsentRecord(
            studentId = newStudentDocId,
            schoolId = schoolId,
            entries = merged,
            updatedByUid = newRecord?.updatedByUid ?: oldRecord.updatedByUid,
            updatedByName = newRecord?.updatedByName ?: oldRecord.updatedByName,
            updatedAtMs = nowMs
        )
    }

    /**
     * Builds a carry-forward [StudentFeeOverride] carrying ONLY `concessionTypeId` & `installmentPlanId`.
     * Returns `null` if nothing new needs to be written.
     */
    fun buildConcessionCarryOverride(
        oldOverride: StudentFeeOverride,
        existingNewOverride: StudentFeeOverride?,
        newOverrideDocId: String,
        schoolId: String,
        toSession: String,
        newStudentDocId: String,
        newStudentName: String,
        nowMs: Long
    ): StudentFeeOverride? {
        val oldConc = oldOverride.concessionTypeId.trim()
        val oldInst = oldOverride.installmentPlanId.trim()
        if (oldConc.isEmpty() && oldInst.isEmpty()) return null

        val targetConc = existingNewOverride?.concessionTypeId?.trim().orEmpty().ifBlank { oldConc }
        val targetInst = existingNewOverride?.installmentPlanId?.trim().orEmpty().ifBlank { oldInst }

        if (existingNewOverride != null &&
            targetConc == existingNewOverride.concessionTypeId.trim() &&
            targetInst == existingNewOverride.installmentPlanId.trim()
        ) {
            return null
        }

        return if (existingNewOverride != null) {
            existingNewOverride.copy(
                concessionTypeId = targetConc,
                installmentPlanId = targetInst,
                clientEditedAtMs = nowMs
            )
        } else {
            StudentFeeOverride(
                id = newOverrideDocId,
                schoolId = schoolId,
                session = toSession.trim().take(30),
                studentId = newStudentDocId,
                studentName = newStudentName.ifBlank { oldOverride.studentName }.trim().take(120),
                cellOverrides = emptyMap(),
                remark = "Concession/installment carried forward",
                previousSessionDueAmount = 0,
                previousSessionDueLabel = "",
                concessionTypeId = targetConc,
                installmentPlanId = targetInst,
                stockDueCharges = emptyList(),
                updatedByUid = oldOverride.updatedByUid,
                updatedByName = oldOverride.updatedByName,
                clientEditedAtMs = nowMs
            )
        }
    }

    /**
     * Builds a safe undo plan for a reverted session transition.
     * - Never touches manual pickup docs (only `pkp_cf_*` deterministic IDs).
     * - Never deletes `studentFeeOverrides` that hold dues/cells/stock charges; clears only
     *   `concessionTypeId` & `installmentPlanId`.
     * - Skips deletes when the actor lacks `firestore.rules` delete permission.
     */
    fun buildAuxUndoPlan(
        createdStudentDocIds: Collection<String>,
        existingPickupDocIdsByStudentId: Map<String, List<String>>,
        existingFeeOverridesByDocId: Map<String, StudentFeeOverride>,
        permissions: AuxCarryPermissionSet,
        nowMs: Long
    ): AuxUndoPlan {
        val ops = mutableListOf<AuxUndoOp>()
        var skippedNoPerm = 0
        var skippedManualPickup = 0

        for (rawId in createdStudentDocIds) {
            val studentDocId = rawId.trim()
            if (studentDocId.isEmpty()) continue

            if (permissions.canDeleteOwnerOnly) {
                ops.add(AuxUndoOp.DeleteDoc(AuxCarryCollection.STUDENT_INFO, studentDocId))
                ops.add(AuxUndoOp.DeleteDoc(AuxCarryCollection.STUDENT_DOCUMENTS, studentDocId))
                ops.add(AuxUndoOp.DeleteDoc(AuxCarryCollection.CONSENT_RECORDS, studentDocId))
            } else {
                skippedNoPerm += 3
            }

            val pickups = existingPickupDocIdsByStudentId[studentDocId].orEmpty()
            for (pkpId in pickups) {
                if (!isCarriedPickupDocId(pkpId)) {
                    skippedManualPickup++
                    continue
                }
                if (permissions.canDeletePickups) {
                    ops.add(AuxUndoOp.DeleteDoc(AuxCarryCollection.AUTHORIZED_PICKUPS, pkpId))
                } else {
                    skippedNoPerm++
                }
            }

            val ov = existingFeeOverridesByDocId[studentDocId]
            if (ov != null && (ov.concessionTypeId.isNotBlank() || ov.installmentPlanId.isNotBlank())) {
                if (!permissions.canDeleteFeeOverrides && !permissions.canEditFeeOverrides) {
                    skippedNoPerm++
                } else {
                    val hasOtherData = ov.previousSessionDueAmount > 0 ||
                        ov.cellOverrides.isNotEmpty() ||
                        ov.stockDueCharges.isNotEmpty()
                    if (hasOtherData) {
                        ops.add(
                            AuxUndoOp.ClearConcessionAndInstallmentFields(
                                docId = ov.id,
                                updatedOverride = ov.copy(
                                    concessionTypeId = "",
                                    installmentPlanId = "",
                                    clientEditedAtMs = nowMs.coerceAtLeast(0L)
                                )
                            )
                        )
                    } else if (permissions.canDeleteFeeOverrides) {
                        ops.add(AuxUndoOp.DeleteDoc(AuxCarryCollection.FEE_CONCESSION_INSTALLMENT, ov.id))
                    } else {
                        skippedNoPerm++
                    }
                }
            }
        }

        return AuxUndoPlan(
            ops = ops,
            skippedNoPermissionCount = skippedNoPerm,
            skippedManualPickupCount = skippedManualPickup
        )
    }
}
