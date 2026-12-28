package com.example

import com.example.domain.ApaarUdiseRow
import com.example.domain.HolisticProgressInput
import com.example.domain.IndianErp2026ModulesEngine
import com.example.domain.StudentRiskInput
import com.example.domain.TeacherAvailabilitySlot
import java.security.SecureRandom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IndianErp2026ModulesTest {

    @Test
    fun `APAAR 12-digit and PEN 11-digit validator and safe CSV export work`() {
        val valid = ApaarUdiseRow("1", "=Asha", "Class 8", "123456789012", "12345678901", parentConsentGiven = true)
        assertTrue(IndianErp2026ModulesEngine.validateApaarAndPen(valid).readyForUdiseExport)

        val missingConsent = valid.copy(parentConsentGiven = false)
        assertFalse(IndianErp2026ModulesEngine.validateApaarAndPen(missingConsent).readyForUdiseExport)

        val badApaar = valid.copy(apaarId = "12345")
        assertFalse(IndianErp2026ModulesEngine.validateApaarAndPen(badApaar).apaarValid)

        val csv = IndianErp2026ModulesEngine.exportUdiseApaarCsv(listOf(valid))
        assertTrue(csv.startsWith("\uFEFFStudentID,Name,Class,APAAR_12,PEN_11,ParentConsent,Ready"))
        assertTrue(csv.contains("\"'=Asha\""))
    }

    @Test
    fun `NEP 2020 holistic progress card computes band and escapes HTML`() {
        val input = HolisticProgressInput(
            schoolName = "Vidya <Modern>",
            studentName = "Kabir",
            classOrBatch = "Class 6",
            sessionLabel = "2026-27",
            cognitiveScore = 90,
            socioEmotionalScore = 88,
            coCurricularScore = 86,
            selfReflection = "I enjoyed <Science> labs",
            peerAppreciation = "",
            teacherRemark = ""
        )
        val (avg, band) = IndianErp2026ModulesEngine.computeHolisticBand(input)
        assertEquals(88, avg)
        assertTrue(band.contains("Stream"))
        val html = IndianErp2026ModulesEngine.buildHolisticProgressHtml(input)
        assertTrue(html.contains("Vidya &lt;Modern&gt;"))
        assertTrue(html.contains("I enjoyed &lt;Science&gt; labs"))
    }

    @Test
    fun `smart proxy recommender avoids absent or busy teachers and balances load`() {
        val slots = listOf(
            TeacherAvailabilitySlot("Priya", "Math", isAbsent = false, isBusyThisPeriod = false, proxiesAssignedToday = 2),
            TeacherAvailabilitySlot("Kiran", "Math", isAbsent = true, isBusyThisPeriod = false, proxiesAssignedToday = 0),
            TeacherAvailabilitySlot("Neha", "Math", isAbsent = false, isBusyThisPeriod = true, proxiesAssignedToday = 0),
            TeacherAvailabilitySlot("Ritu", "Math", isAbsent = false, isBusyThisPeriod = false, proxiesAssignedToday = 0)
        )
        val pick = IndianErp2026ModulesEngine.recommendProxyTeacher("Math", slots)
        assertNotNull(pick)
        assertEquals("Ritu", pick?.teacherName)

        assertNull(IndianErp2026ModulesEngine.recommendProxyTeacher("Math", listOf(slots[1], slots[2])))
    }

    @Test
    fun `gate pass OTP is 6 numeric digits and early warning radar flags multi-risk`() {
        val otp = IndianErp2026ModulesEngine.generateGatePassOtp(SecureRandom())
        assertTrue(Regex("^\\d{6}$").matches(otp))

        val high = IndianErp2026ModulesEngine.evaluateStudentRisk(
            StudentRiskInput("Arjun", attendancePercent = 65, priorExamPercent = 80, latestExamPercent = 58, overdueFeeDays = 40)
        )
        assertEquals("HIGH", high.severity)
        assertEquals(3, high.reasonsEn.size)
    }

    @Test
    fun `Bharat UPI builder validates VPA and amount safely`() {
        val ok = IndianErp2026ModulesEngine.buildBharatUpiUri("school@upi", "Apex School", 1500, "April Fee")
        assertTrue(ok.isSuccess)
        assertTrue(ok.getOrThrow().startsWith("upi://pay?pa=school@upi&pn=Apex+School&am=1500.00&cu=INR"))

        assertTrue(IndianErp2026ModulesEngine.buildBharatUpiUri("invalid-vpa", "School", 500, "Fee").isFailure)
        assertTrue(IndianErp2026ModulesEngine.buildBharatUpiUri("school@upi", "School", 0, "Fee").isFailure)
    }
}
