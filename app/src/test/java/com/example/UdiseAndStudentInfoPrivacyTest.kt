package com.example

import com.example.data.StudentEntity
import com.example.domain.ChildSummaryContract
import com.example.domain.FeeMessageTemplates
import com.example.domain.IdCardSubjectData
import com.example.domain.StudentInfoValidator
import com.example.domain.WhatsAppMessageType
import com.example.domain.WhatsAppTemplateRenderer
import com.example.domain.WhatsAppTemplateValues
import com.example.ui.feedback.FeedbackSanitizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Privacy & architecture boundary guards for TASK 1-KH extended student info (`studentInfo`)
 * and UDISE+ export:
 * - Zero leakage of `studentInfo`, full 12-digit Aadhaar, PEN, APAAR, bank account/IFSC, or caste/income
 *   into Parent `childSummaries`, WhatsApp messages, student ID cards, PDF generators, or Crashlytics/Audit logs.
 * - Zero logging (`android.util.Log` / `println`) of raw PII in student info & duplicate detection engines.
 */
class UdiseAndStudentInfoPrivacyTest {

    private fun resolveRepoRoot(): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").canonicalFile
        repeat(5) {
            val current = dir
            if (current != null && File(current, "app/src/main/java").isDirectory) {
                return current
            }
            dir = current?.parentFile
        }
        error("Could not locate repository root")
    }

    @Test
    fun noStudentInfoOrUdiseFieldsLeakIntoParentBridgeWhatsAppPdfOrCrashlyticsSources() {
        val repoRoot = resolveRepoRoot()
        val isolatedFiles = listOf(
            "app/src/main/java/com/example/domain/ChildSummaryEngine.kt",
            "app/src/main/java/com/example/data/cloud/ChildSummaryPublisher.kt",
            "app/src/main/java/com/example/domain/WhatsAppShareEngine.kt",
            "app/src/main/java/com/example/domain/IdCardModels.kt",
            "app/src/main/java/com/example/util/FeeAndStudentPdfGenerator.kt",
            "app/src/main/java/com/example/util/CrashReporter.kt"
        )
        val forbiddenTokens = listOf(
            "StudentInfoRecord",
            "StudentInfoCloudRepository",
            "studentInfo",
            "aadhaarLast4",
            "aadhaarOnFile",
            "bankAccountNumber",
            "bankIfsc",
            "apaarId",
            "socialCategory",
            "bplNumber"
        )
        isolatedFiles.forEach { rel ->
            val src = File(repoRoot, rel).readText()
            forbiddenTokens.forEach { token ->
                assertFalse(
                    "$rel must NEVER reference '$token'",
                    src.contains(token)
                )
            }
        }
    }

    @Test
    fun studentInfoAndDuplicateEnginesDoNotLogPiiOrConstructFullAadhaarField() {
        val repoRoot = resolveRepoRoot()
        val domainFiles = listOf(
            "app/src/main/java/com/example/domain/StudentInfoModels.kt",
            "app/src/main/java/com/example/domain/DuplicateStudentEngine.kt",
            "app/src/main/java/com/example/domain/UdiseExportEngine.kt",
            "app/src/main/java/com/example/data/cloud/StudentInfoCloudRepository.kt"
        )
        domainFiles.forEach { rel ->
            val src = File(repoRoot, rel).readText()
            assertFalse("$rel must not call android.util.Log", src.contains("android.util.Log"))
            assertFalse("$rel must not call println", src.contains("println("))
        }
        val infoModelsSrc = File(repoRoot, "app/src/main/java/com/example/domain/StudentInfoModels.kt").readText()
        assertFalse(
            "StudentInfoRecord must never declare a val aadhaar: or aadhaarNumber field",
            Regex("""val\s+aadhaar(?:Number|Full|No)?\s*:""").containsMatchIn(infoModelsSrc)
        )
    }

    @Test
    fun childSummaryContractExcludesEveryStudentInfoField() {
        val forbidden = StudentInfoValidator.ALL_FIELD_NAMES.toSet() + setOf(
            "identityIds", "categoryFacilities", "familyBank", "addressLocation", "previousAcademic"
        )
        val contractKeys = ChildSummaryContract.ALLOWED_TOP_LEVEL_KEYS +
            ChildSummaryContract.ALLOWED_ATTENDANCE_KEYS +
            ChildSummaryContract.ALLOWED_ATTENDANCE_DAY_KEYS +
            ChildSummaryContract.ALLOWED_FEES_KEYS +
            ChildSummaryContract.ALLOWED_RECEIPT_KEYS +
            ChildSummaryContract.ALLOWED_RESULT_KEYS +
            ChildSummaryContract.ALLOWED_NOTICE_KEYS +
            ChildSummaryContract.ALLOWED_DIARY_KEYS +
            ChildSummaryContract.ALLOWED_NEXT_EVENT_KEYS +
            ChildSummaryContract.ALLOWED_TRANSPORT_KEYS
        assertTrue(contractKeys.intersect(forbidden).isEmpty())
    }

    @Test
    fun idCardAndWhatsAppAndFeedbackSanitizerScrubSensitiveNumbers() {
        val student = StudentEntity(
            id = 1L,
            schoolId = 1L,
            session = "2026-2027",
            admNo = "ADM-101",
            name = "Aarav 2345 6789 0123",
            fatherName = "Rajesh PAN ABCDE1234F",
            motherName = "Sunita",
            dob = "2016-05-01",
            mobile = "9876543210",
            address = "12 Sector 4 Aadhaar 999988887777",
            className = "5",
            section = "A",
            rollNo = 1
        )
        val idCard = IdCardSubjectData.fromStudent(student, defaultSession = "2026-2027")
        assertFalse(idCard.fullName.contains("2345 6789 0123"))
        assertFalse(idCard.secondaryLineValue.contains("ABCDE1234F"))
        assertFalse(idCard.residentialAddress.contains("999988887777"))

        val rendered = WhatsAppTemplateRenderer.render(
            template = FeeMessageTemplates.DEFAULT_GENERAL_TEMPLATE,
            values = WhatsAppTemplateValues(
                student = "Aarav",
                guardian = "Rajesh",
                classSection = "5-A",
                date = "06 Dec 2026",
                school = "Sunrise School"
            ),
            isHindi = false
        )
        assertFalse(rendered.contains("Aadhaar", ignoreCase = true))
        assertFalse(rendered.contains("IFSC", ignoreCase = true))

        val sanitized = FeedbackSanitizer.sanitizeMessage("Invalid Aadhaar 1234-5678-9012 detected")
        assertFalse(sanitized.contains("1234"))
        assertTrue(sanitized.contains("XXXX-XXXX-9012"))

        assertEquals("7890", StudentInfoValidator.sanitizeAadhaarLast4("1234 5678 7890"))
    }
}
