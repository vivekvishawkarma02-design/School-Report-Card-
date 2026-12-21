package com.example

import com.example.data.cloud.PromotionContinuityFlagValues
import com.example.data.cloud.PromotionContinuityFlags
import com.example.domain.AccessLevel
import com.example.domain.AuthorizedPickupPerson
import com.example.domain.AuxCarryCollection
import com.example.domain.AuxCarryInputRow
import com.example.domain.AuxCarryPermissionSet
import com.example.domain.AuxCarrySourceSnapshot
import com.example.domain.AuxCarryWriteOp
import com.example.domain.AuxUndoOp
import com.example.domain.ConsentEntry
import com.example.domain.ConsentStatus
import com.example.domain.MemberAccessProfile
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.OrgRole
import com.example.domain.PromotionAuxCarryPlanner
import com.example.domain.PromotionDecision
import com.example.domain.StudentConsentRecord
import com.example.domain.StudentDocumentEntry
import com.example.domain.StudentDocumentStatus
import com.example.domain.StudentDocumentsRecord
import com.example.domain.StudentFeeOverride
import com.example.domain.StudentInfoRecord
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PromotionAuxCarryPlannerTest {

    private val schoolId = "sch_1"
    private val nowMs = 1_775_000_000_000L

    @After
    fun tearDown() {
        PromotionContinuityFlags.resetForTest()
    }

    @Test
    fun carriesAllEligibleCategoriesForPromotedAndDetained_skipsLeftAndPassedOut() {
        val rows = listOf(
            AuxCarryInputRow("old_p", "new_p", PromotionDecision.PROMOTED, "Aarav", "A1", "6", "A"),
            AuxCarryInputRow("old_d", "new_d", PromotionDecision.DETAINED, "Diya", "D1", "5", "A"),
            AuxCarryInputRow("old_l", "new_l", PromotionDecision.LEFT, "Kabir", "K1", "", ""),
            AuxCarryInputRow("old_po", "new_po", PromotionDecision.PASSED_OUT, "Meera", "M1", "", "")
        )
        val sources = AuxCarrySourceSnapshot(
            studentInfoByDocId = mapOf(
                "old_p" to StudentInfoRecord(studentId = "old_p", schoolId = schoolId, pen = "PEN123"),
                "old_d" to StudentInfoRecord(studentId = "old_d", schoolId = schoolId, pen = "PEN456"),
                "old_l" to StudentInfoRecord(studentId = "old_l", schoolId = schoolId, pen = "PEN789")
            ),
            studentDocumentsByDocId = mapOf(
                "old_p" to StudentDocumentsRecord(
                    studentId = "old_p",
                    schoolId = schoolId,
                    entries = mapOf("birth_cert" to StudentDocumentEntry(status = StudentDocumentStatus.RECEIVED))
                )
            ),
            consentRecordsByDocId = mapOf(
                "old_p" to StudentConsentRecord(
                    studentId = "old_p",
                    schoolId = schoolId,
                    entries = mapOf(
                        "photo" to ConsentEntry(
                            purposeKey = "photo",
                            status = ConsentStatus.GIVEN,
                            consentDateIso = "2024-04-10"
                        )
                    )
                )
            ),
            authorizedPickupsByStudentId = mapOf(
                "old_p" to listOf(
                    AuthorizedPickupPerson("pkp_1", schoolId, "old_p", "A1", "Aarav", "5", "A", "Uncle", "Uncle", "9800000001", active = true),
                    AuthorizedPickupPerson("pkp_2", schoolId, "old_p", "A1", "Aarav", "5", "A", "Old Driver", "Driver", "9800000002", active = false)
                )
            ),
            oldFeeOverridesByDocId = mapOf(
                "old_p" to StudentFeeOverride(
                    id = "fovr_old_p",
                    schoolId = schoolId,
                    session = "2025-26",
                    studentId = "old_p",
                    cellOverrides = mapOf("ALL|TUITION" to 100),
                    concessionTypeId = "conc_rte",
                    installmentPlanId = "inst_qtr"
                )
            )
        )

        val plan = PromotionAuxCarryPlanner.buildAuxCarryPlan(
            schoolId = schoolId,
            fromSession = "2025-26",
            toSession = "2026-27",
            rows = rows,
            sources = sources,
            permissions = AuxCarryPermissionSet.allAllowed(),
            copyConcessionsAndInstallments = true,
            nowMs = nowMs
        )

        assertEquals(2, plan.preview.summaryFor(AuxCarryCollection.STUDENT_INFO)?.plannedWriteCount)
        assertEquals(2, plan.preview.summaryFor(AuxCarryCollection.STUDENT_INFO)?.skippedNonCarryCount)
        assertEquals(1, plan.preview.summaryFor(AuxCarryCollection.STUDENT_DOCUMENTS)?.plannedWriteCount)
        assertEquals(1, plan.preview.summaryFor(AuxCarryCollection.CONSENT_RECORDS)?.plannedWriteCount)
        assertEquals(1, plan.preview.summaryFor(AuxCarryCollection.AUTHORIZED_PICKUPS)?.plannedWriteCount)
        assertEquals(1, plan.preview.summaryFor(AuxCarryCollection.AUTHORIZED_PICKUPS)?.skippedInactiveCount)
        assertEquals(1, plan.preview.summaryFor(AuxCarryCollection.FEE_CONCESSION_INSTALLMENT)?.plannedWriteCount)
        assertEquals(0, plan.preview.summaryFor(AuxCarryCollection.LIBRARY_LOANS)?.plannedWriteCount)

        // Concession override MUST NOT copy cellOverrides or stockDueCharges
        val feeOp = plan.writeOps.filterIsInstance<AuxCarryWriteOp.WriteFeeOverrideConcession>().single()
        assertEquals("conc_rte", feeOp.overrideRecord.concessionTypeId)
        assertEquals("inst_qtr", feeOp.overrideRecord.installmentPlanId)
        assertTrue(feeOp.overrideRecord.cellOverrides.isEmpty())
        assertTrue(feeOp.overrideRecord.stockDueCharges.isEmpty())

        // Pickup uses deterministic pkp_cf_ ID
        val pkpOp = plan.writeOps.filterIsInstance<AuxCarryWriteOp.WriteAuthorizedPickup>().single()
        assertTrue(PromotionAuxCarryPlanner.isCarriedPickupDocId(pkpOp.person.id))
        assertEquals("new_p", pkpOp.person.studentId)
    }

    @Test
    fun concessionCheckboxOff_skipsFeeOverrideCarry() {
        val plan = PromotionAuxCarryPlanner.buildAuxCarryPlan(
            schoolId = schoolId,
            fromSession = "2025-26",
            toSession = "2026-27",
            rows = listOf(AuxCarryInputRow("old_1", "new_1", PromotionDecision.PROMOTED)),
            sources = AuxCarrySourceSnapshot(
                oldFeeOverridesByDocId = mapOf(
                    "old_1" to StudentFeeOverride("fovr_1", schoolId, "2025-26", "old_1", concessionTypeId = "conc_staff")
                )
            ),
            permissions = AuxCarryPermissionSet.allAllowed(),
            copyConcessionsAndInstallments = false,
            nowMs = nowMs
        )
        val feeSummary = plan.preview.summaryFor(AuxCarryCollection.FEE_CONCESSION_INSTALLMENT)
        assertEquals(0, feeSummary?.plannedWriteCount)
        assertEquals(1, feeSummary?.skippedOptionOffCount)
    }

    @Test
    fun consentMerge_withdrawnIsStickyAndPreservesOriginalDateAndMetadata() {
        val oldConsent = StudentConsentRecord(
            studentId = "old_1",
            schoolId = schoolId,
            entries = mapOf(
                "photo" to ConsentEntry(
                    purposeKey = "photo",
                    status = ConsentStatus.WITHDRAWN,
                    consentDateIso = "2024-04-02",
                    withdrawalDateIso = "2025-01-15",
                    withdrawalReason = "Parent request"
                ),
                "whatsapp" to ConsentEntry(
                    purposeKey = "whatsapp",
                    status = ConsentStatus.GIVEN,
                    consentDateIso = "2024-04-05"
                )
            )
        )
        val existingNew = StudentConsentRecord(
            studentId = "new_1",
            schoolId = schoolId,
            entries = mapOf(
                "photo" to ConsentEntry(
                    purposeKey = "photo",
                    status = ConsentStatus.GIVEN,
                    consentDateIso = "2026-04-01"
                )
            )
        )
        val merged = PromotionAuxCarryPlanner.mergeConsentRecords(
            oldRecord = oldConsent,
            newRecord = existingNew,
            schoolId = schoolId,
            fromSession = "2025-26",
            oldStudentDocId = "old_1",
            newStudentDocId = "new_1",
            nowMs = nowMs
        )
        assertNotNull(merged)
        val photo = merged!!.entries["photo"]!!
        assertEquals(ConsentStatus.WITHDRAWN, photo.status)
        assertEquals("2024-04-02", photo.consentDateIso)
        assertEquals("2025-01-15", photo.withdrawalDateIso)
        assertEquals("2025-26", photo.carriedFromSession)
        assertEquals("old_1", photo.carriedFromStudentId)

        val wa = merged.entries["whatsapp"]!!
        assertEquals(ConsentStatus.GIVEN, wa.status)
        assertEquals("2024-04-05", wa.consentDateIso)
        assertEquals("2025-26", wa.carriedFromSession)

        // Idempotent re-run returns null
        val rerun = PromotionAuxCarryPlanner.mergeConsentRecords(
            oldRecord = oldConsent,
            newRecord = merged,
            schoolId = schoolId,
            fromSession = "2025-26",
            oldStudentDocId = "old_1",
            newStudentDocId = "new_1",
            nowMs = nowMs
        )
        assertNull(rerun)
    }

    @Test
    fun permissionGating_promoOnlyMemberSkipsDisallowedCollections() {
        val promoOnlyMember = MemberAccessProfile(
            uid = "u_staff",
            role = OrgRole.OFFICE_OPERATOR,
            status = MemberStatus.ACTIVE,
            allSchools = false,
            allowedSchoolIds = listOf(schoolId),
            permissions = MemberPermissions(sessionPromotion = AccessLevel.EDIT)
        )
        val perms = AuxCarryPermissionSet.fromAccessProfile(promoOnlyMember, schoolId)
        assertFalse(perms.canEditStudentInfo)
        assertFalse(perms.canEditStudentDocuments)
        assertFalse(perms.canEditConsentRecords)
        assertFalse(perms.canEditAuthorizedPickups)
        assertTrue(perms.canEditFeeOverrides)
        assertFalse(perms.canDeleteOwnerOnly)

        val plan = PromotionAuxCarryPlanner.buildAuxCarryPlan(
            schoolId = schoolId,
            fromSession = "2025-26",
            toSession = "2026-27",
            rows = listOf(AuxCarryInputRow("old_1", "new_1", PromotionDecision.PROMOTED)),
            sources = AuxCarrySourceSnapshot(
                studentInfoByDocId = mapOf("old_1" to StudentInfoRecord("old_1", schoolId, pen = "123")),
                authorizedPickupsByStudentId = mapOf(
                    "old_1" to listOf(AuthorizedPickupPerson("p1", schoolId, "old_1", "A1", "N", "5", "A", "Dad", "Father", "99", active = true))
                ),
                oldFeeOverridesByDocId = mapOf(
                    "old_1" to StudentFeeOverride("f1", schoolId, "2025-26", "old_1", concessionTypeId = "c1")
                )
            ),
            permissions = perms,
            copyConcessionsAndInstallments = true,
            nowMs = nowMs
        )
        assertEquals(1, plan.writeOps.size)
        assertEquals(AuxCarryCollection.FEE_CONCESSION_INSTALLMENT, plan.writeOps.single().collection)
        assertEquals(1, plan.preview.summaryFor(AuxCarryCollection.STUDENT_INFO)?.skippedNoPermissionCount)
        assertEquals(1, plan.preview.summaryFor(AuxCarryCollection.AUTHORIZED_PICKUPS)?.skippedNoPermissionCount)
    }

    @Test
    fun chunkingFor2000Students_staysStrictlyUnder400OpsPerBatch() {
        val rows = (1..2000).map { i ->
            AuxCarryInputRow("old_$i", "new_$i", PromotionDecision.PROMOTED)
        }
        val infoMap = (1..2000).associate { i ->
            "old_$i" to StudentInfoRecord(studentId = "old_$i", schoolId = schoolId, pen = "PEN$i")
        }
        val plan = PromotionAuxCarryPlanner.buildAuxCarryPlan(
            schoolId = schoolId,
            fromSession = "2025-26",
            toSession = "2026-27",
            rows = rows,
            sources = AuxCarrySourceSnapshot(studentInfoByDocId = infoMap),
            permissions = AuxCarryPermissionSet.allAllowed(),
            copyConcessionsAndInstallments = true,
            nowMs = nowMs
        )
        assertEquals(2000, plan.writeOps.size)
        val chunks = plan.chunkedOps()
        assertEquals(5, chunks.size)
        assertTrue(chunks.all { it.size <= 400 })
    }

    @Test
    fun undoPlan_skipsManualPickupsAndPreservesFeeOverrideWithDues() {
        val carriedPkpId = PromotionAuxCarryPlanner.deterministicCarryPickupId("old_pkp", "new_1")
        val undoPlan = PromotionAuxCarryPlanner.buildAuxUndoPlan(
            createdStudentDocIds = listOf("new_1"),
            existingPickupDocIdsByStudentId = mapOf("new_1" to listOf(carriedPkpId, "manual_pkp_99")),
            existingFeeOverridesByDocId = mapOf(
                "new_1" to StudentFeeOverride(
                    id = "fovr_new_1",
                    schoolId = schoolId,
                    session = "2026-27",
                    studentId = "new_1",
                    previousSessionDueAmount = 1500,
                    concessionTypeId = "conc_1",
                    installmentPlanId = "inst_1"
                )
            ),
            permissions = AuxCarryPermissionSet.allAllowed(),
            nowMs = nowMs
        )
        assertEquals(1, undoPlan.skippedManualPickupCount)
        assertTrue(undoPlan.ops.any { it is AuxUndoOp.DeleteDoc && it.docId == carriedPkpId })
        assertFalse(undoPlan.ops.any { it is AuxUndoOp.DeleteDoc && it.docId == "manual_pkp_99" })
        val feeUndo = undoPlan.ops.filterIsInstance<AuxUndoOp.ClearConcessionAndInstallmentFields>().single()
        assertEquals(1500, feeUndo.updatedOverride.previousSessionDueAmount)
        assertEquals("", feeUndo.updatedOverride.concessionTypeId)
        assertEquals("", feeUndo.updatedOverride.installmentPlanId)
    }

    @Test
    fun auxFlag_requiresV2Enabled() {
        PromotionContinuityFlags.setForTest(
            PromotionContinuityFlagValues(v2Enabled = false, carryAuxEnabled = true)
        )
        assertFalse(PromotionContinuityFlags.isCarryAuxActive())

        PromotionContinuityFlags.setForTest(
            PromotionContinuityFlagValues(v2Enabled = true, carryAuxEnabled = true)
        )
        assertTrue(PromotionContinuityFlags.isCarryAuxActive())
    }
}
