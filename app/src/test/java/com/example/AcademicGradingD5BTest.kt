package com.example

import androidx.test.core.app.ApplicationProvider
import com.example.data.cloud.AcademicDepthFlagValues
import com.example.data.cloud.AcademicDepthFlags
import com.example.data.cloud.OfflinePrefsStore
import com.example.domain.AcademicGradingEngine
import com.example.domain.AcademicGradingStructureConfig
import com.example.domain.GradeBoundaryRule
import com.example.domain.SplitEvaluationOutcome
import com.example.domain.SubjectComponentSplitRule
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AcademicGradingD5BTest {

    @After
    fun tearDown() {
        AcademicDepthFlags.resetForTest()
    }

    @Test
    fun `grade boundaries enforce FAIL vs Grade E invariant decimals and equal boundaries`() {
        val cfg = AcademicGradingStructureConfig(
            enabled = true,
            defaultPassPercent = 33,
            passPercentByClassGroup = mapOf("SENIOR_SECONDARY" to 40),
            gradeBoundaries = listOf(
                GradeBoundaryRule("A+", "Distinction", 85.0),
                GradeBoundaryRule("A", "First", 60.0),
                GradeBoundaryRule("B", "Second", 45.0),
                GradeBoundaryRule("P", "Pass", 33.0),
                GradeBoundaryRule("E", "Need improvement", 0.0)
            )
        )

        assertEquals(33, AcademicGradingEngine.effectivePassPercent(cfg, "PRIMARY"))
        assertEquals(40, AcademicGradingEngine.effectivePassPercent(cfg, "SENIOR_SECONDARY"))

        assertEquals("A+", AcademicGradingEngine.calculateGradeWithConfig(85.0, 33, cfg).grade)
        assertEquals("A", AcademicGradingEngine.calculateGradeWithConfig(84.99, 33, cfg).grade)
        assertEquals("P", AcademicGradingEngine.calculateGradeWithConfig(33.0, 33, cfg).grade)
        assertEquals("E", AcademicGradingEngine.calculateGradeWithConfig(32.99, 33, cfg).grade)
        assertEquals("E", AcademicGradingEngine.calculateGradeWithConfig(0.0, 33, cfg).grade)
        // Senior Secondary passPercent = 40 -> 39.5% MUST receive E even if boundary P = 33
        assertEquals("E", AcademicGradingEngine.calculateGradeWithConfig(39.5, 40, cfg).grade)
        assertEquals("P", AcademicGradingEngine.calculateGradeWithConfig(40.0, 40, cfg).grade)
    }

    @Test
    fun `invalid or overlapping grade scales are rejected cleanly`() {
        assertTrue(AcademicGradingEngine.isValidGradeScale(AcademicGradingStructureConfig.defaultGradeBoundaries()))
        assertFalse(
            AcademicGradingEngine.isValidGradeScale(
                listOf(
                    GradeBoundaryRule("A", "Top", 80.0),
                    GradeBoundaryRule("B", "Overlap", 80.0),
                    GradeBoundaryRule("E", "Fail", 0.0)
                )
            )
        )
        assertFalse(
            AcademicGradingEngine.isValidGradeScale(
                listOf(GradeBoundaryRule("A", "No Zero", 50.0))
            )
        )
    }

    @Test
    fun `Theory plus Practical split handles zero marks absent exempt decimals and independent fail`() {
        val physicsRule = SubjectComponentSplitRule(
            subjectName = "PHYSICS",
            theoryMaxMarks = 70,
            practicalMaxMarks = 30,
            minTheoryPassPercent = 33,
            minPracticalPassPercent = 33
        )

        // Exact decimal + pass in both
        val passRes = AcademicGradingEngine.evaluateTheoryPracticalSplit("23.5", "10", physicsRule)
        assertEquals(SplitEvaluationOutcome.PASS, passRes.outcome)
        assertEquals(33.5, passRes.totalObtained, 0.001)

        // High overall total (60 + 5 = 65/100) MUST still FAIL when Practical (5/30 = 16.67%) < 33%
        val prFail = AcademicGradingEngine.evaluateTheoryPracticalSplit("60", "5", physicsRule)
        assertEquals(SplitEvaluationOutcome.FAIL, prFail.outcome)

        // Zero marks -> FAIL
        val zeroFail = AcademicGradingEngine.evaluateTheoryPracticalSplit("0", "0", physicsRule)
        assertEquals(SplitEvaluationOutcome.FAIL, zeroFail.outcome)
        assertEquals(0.0, zeroFail.totalObtained, 0.001)

        // Absent in either -> ABSENT
        val abRes = AcademicGradingEngine.evaluateTheoryPracticalSplit("50", "AB", physicsRule)
        assertEquals(SplitEvaluationOutcome.ABSENT, abRes.outcome)

        // Both Exempt -> EXEMPT
        val exRes = AcademicGradingEngine.evaluateTheoryPracticalSplit("EX", "EX", physicsRule)
        assertEquals(SplitEvaluationOutcome.EXEMPT, exRes.outcome)
    }

    @Test
    fun `OfflinePrefsStore persists grading structure per org and school cleanly`() {
        AcademicDepthFlags.setForTest(AcademicDepthFlagValues(gradingStructureEnabled = true))
        val prefs = OfflinePrefsStore(ApplicationProvider.getApplicationContext())
        val custom = AcademicGradingStructureConfig(
            enabled = true,
            defaultPassPercent = 35,
            passPercentByClassGroup = mapOf("MIDDLE" to 38)
        )
        prefs.saveAcademicGradingStructure("org_1", "sch_a", custom)
        val loaded = prefs.loadAcademicGradingStructure("org_1", "sch_a")
        assertTrue(loaded.enabled)
        assertEquals(35, loaded.defaultPassPercent)
        assertEquals(38, loaded.passPercentByClassGroup["MIDDLE"])
        assertNotEquals(custom.rulesDigest(), AcademicGradingStructureConfig().rulesDigest())
        assertFalse(prefs.loadAcademicGradingStructure("org_1", "sch_b").enabled)
    }
}
