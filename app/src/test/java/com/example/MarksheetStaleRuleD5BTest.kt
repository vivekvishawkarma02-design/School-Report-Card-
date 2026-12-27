package com.example

import androidx.test.core.app.ApplicationProvider
import com.example.data.cloud.AcademicDepthFlagValues
import com.example.data.cloud.AcademicDepthFlags
import com.example.data.cloud.AcademicDepthPrefsStore
import com.example.domain.AcademicGradingStructureConfig
import com.example.domain.GradeBoundaryRule
import com.example.domain.MarkComponent
import com.example.domain.MarksheetRegisterEngine
import com.example.domain.MarksheetRegisterRecord
import com.example.domain.MarksheetRegisterStatus
import com.example.domain.MarksheetStaleReason
import com.example.domain.MarksheetStaleRuleEngine
import com.example.domain.ReportType
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MarksheetStaleRuleD5BTest {

    @After
    fun tearDown() {
        AcademicDepthFlags.resetForTest()
    }

    @Test
    fun `changing passPercent or grading boundaries triggers Outdated badge when flag is on`() {
        val subjects = listOf("ENGLISH", "MATHS")
        val marks = mapOf(
            ("ENGLISH" to MarkComponent.T1_EXAM.key) to "48",
            ("MATHS" to MarkComponent.T1_EXAM.key) to "52"
        )
        val marksHash = MarksheetRegisterEngine.computeMarksHash(subjects, marks, ReportType.HALF_YEARLY)
        val record = MarksheetRegisterRecord(
            id = "ms_1",
            schoolId = "sch_1",
            session = "2026-27",
            studentId = "stu_1",
            studentName = "Aarav",
            studentAdmNo = "101",
            className = "5th",
            section = "A",
            rollNo = 1,
            examsCovered = listOf("HALF_YEARLY"),
            examScopeKey = "HALF_YEARLY",
            templateLabel = "Half-Yearly",
            subjectsSnapshot = emptyList(),
            marksHash = marksHash,
            totalObtained = 100.0,
            totalMax = 200,
            percentage = 50.0,
            grade = "C1",
            resultStatus = "PASS",
            serial = "SRC-2026-27-0001",
            sequenceNo = 1,
            status = MarksheetRegisterStatus.ISSUED,
            issuedAtMs = 1_700_000_000_000L,
            issuedByUid = "owner_1",
            issuedByName = "Principal"
        )

        val prefs = AcademicDepthPrefsStore(ApplicationProvider.getApplicationContext())
        val initialGrading = AcademicGradingStructureConfig(enabled = true, defaultPassPercent = 33)
        val issuedDigest = MarksheetStaleRuleEngine.computeCombinedRulesDigest(33, initialGrading)
        prefs.saveMarksheetRulesDigest("org_1", "sch_1", record.id, issuedDigest)

        val updatedGrading = initialGrading.copy(
            passPercentByClassGroup = mapOf("MIDDLE" to 40),
            gradeBoundaries = listOf(
                GradeBoundaryRule("A", "First", 75.0),
                GradeBoundaryRule("E", "Need improvement", 0.0)
            )
        )
        val changedDigest = MarksheetStaleRuleEngine.computeCombinedRulesDigest(40, updatedGrading)
        val loadedDigest = prefs.loadMarksheetRulesDigests("org_1", "sch_1")[record.id]

        // Flag OFF -> unchanged marks only, ignores rule drift
        AcademicDepthFlags.setForTest(AcademicDepthFlagValues(marksheetStaleBadgeEnabled = false))
        val offStatus = MarksheetStaleRuleEngine.evaluateStaleness(
            record = record,
            liveSubjects = subjects,
            liveMarksBySubjectAndKey = marks,
            staleRuleFlagEnabled = AcademicDepthFlags.isMarksheetStaleBadgeEnabled(),
            storedRulesDigest = loadedDigest,
            currentRulesDigest = changedDigest
        )
        assertFalse(offStatus.isStale)
        assertEquals(MarksheetStaleReason.NONE, offStatus.reason)

        // Flag ON -> detects rule drift even when marks are identical
        AcademicDepthFlags.setForTest(AcademicDepthFlagValues(marksheetStaleBadgeEnabled = true))
        val onStatus = MarksheetStaleRuleEngine.evaluateStaleness(
            record = record,
            liveSubjects = subjects,
            liveMarksBySubjectAndKey = marks,
            staleRuleFlagEnabled = AcademicDepthFlags.isMarksheetStaleBadgeEnabled(),
            storedRulesDigest = loadedDigest,
            currentRulesDigest = changedDigest
        )
        assertTrue(onStatus.isStale)
        assertEquals(MarksheetStaleReason.RULES_CHANGED, onStatus.reason)
        assertTrue(MarksheetStaleRuleEngine.outdatedBadgeText(onStatus.reason, isHindi = true).contains("अद्यतन नहीं"))
        assertTrue(MarksheetStaleRuleEngine.outdatedBadgeText(onStatus.reason, isHindi = false).contains("Outdated"))
    }
}
