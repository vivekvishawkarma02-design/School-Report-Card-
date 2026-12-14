package com.example

import android.content.Context
import android.view.WindowManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.test.core.app.ApplicationProvider
import com.example.data.StudentEntity
import com.example.data.cloud.OfflinePrefsStore
import com.example.domain.BulkStudentImportEngine
import com.example.domain.ClassResultOverview
import com.example.domain.CsvFormulaSanitizer
import com.example.domain.FeeHeadType
import com.example.domain.FeeReportsAndQueueEngine
import com.example.domain.GatePassRecord
import com.example.domain.RemarksPtmAndGateEngine
import com.example.domain.ReportType
import com.example.domain.ResultAnalysisBundle
import com.example.domain.ResultAnalysisEngine
import com.example.domain.ResultAnalysisExamFilter
import com.example.domain.StudentDuesListRow
import com.example.util.PdfReportGenerator
import com.example.ui.SchoolUiState
import com.example.ui.SettingsCatalog
import com.example.ui.SettingsGroupId
import com.example.ui.SettingsSecurityAndCrashDiagnosticsCard
import com.example.ui.feedback.AppFeedbackHost
import com.example.ui.feedback.FeedbackController
import com.example.ui.feedback.LocalFeedbackController
import com.example.ui.theme.SchoolAppTheme
import com.example.util.AppLockController
import com.example.util.BiometricAuthResult
import com.example.util.DeviceCredentialCapability
import com.example.util.LockAuthenticator
import com.example.util.OperationType
import com.example.util.WhatsAppIntentLauncher
import com.example.util.friendlyFirestoreErrorTextOnly
import com.example.util.handleFirestoreError
import com.google.firebase.firestore.FirebaseFirestoreException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Random
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

private class FakeM16LockAuthenticator : LockAuthenticator {
    override fun checkCapability(): DeviceCredentialCapability = DeviceCredentialCapability.SECURE_READY
    override fun authenticate(
        activity: FragmentActivity?,
        preferDeviceCredentialOnly: Boolean,
        isHindi: Boolean,
        onResult: (BiometricAuthResult) -> Unit
    ) {
        onResult(BiometricAuthResult.Success)
    }
}

/**
 * TASK M16 Security & Hardening Verification Suite:
 * - A7: `FAILED_PRECONDITION` calm EN/HI error mapping without exposing raw console URLs
 * - B2: `FileProvider` cache boundary check, traversal filename sanitization, and stale file cleanup
 * - B4: Optional `FLAG_SECURE` screenshot protection toggle (default OFF) + Settings catalog & UI switch
 * - B5: XLSX ZIP-bomb & path-traversal rejection, CSV bounds, batch PDF ZIP filename sanitization,
 *       OWASP CSV formula injection neutralization, plus 450-iteration seeded fuzzing
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class M16SecurityAndHardeningTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private lateinit var context: Context
    private lateinit var prefsStore: OfflinePrefsStore

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        prefsStore = OfflinePrefsStore(context)
        prefsStore.clearAll()
    }

    private fun sampleStudent(
        name: String = "Aarav",
        className: String = "5",
        section: String = "A"
    ): StudentEntity = StudentEntity(
        id = 1L,
        schoolId = 1L,
        session = "2026-27",
        admNo = "ADM-101",
        name = name,
        fatherName = "Ramesh",
        motherName = "Sunita",
        dob = "2016-05-10",
        mobile = "9876543210",
        address = "Line 1",
        className = className,
        section = section,
        rollNo = 1
    )

    // -------------------------------------------------------------------------
    // A7: FAILED_PRECONDITION calm bilingual message + structured error handling
    // -------------------------------------------------------------------------

    @Test
    fun failedPrecondition_returnsCalmBilingualMessageWithoutRawConsoleUrl() {
        val rawUrl = "https://console.firebase.google.com/v1/r/project/demo/firestore/indexes?create_composite=abc"
        val err = FirebaseFirestoreException(
            "FAILED_PRECONDITION: The query requires an index. You can create it here: $rawUrl",
            FirebaseFirestoreException.Code.FAILED_PRECONDITION
        )

        val en = friendlyFirestoreErrorTextOnly(err, "Sync failed", isHindi = false)
        val hi = friendlyFirestoreErrorTextOnly(err, "सिंक असफल", isHindi = true)

        assertTrue(en.contains("Ref: IDX-01"))
        assertFalse("Raw Firebase Console URL must never be exposed to end users", en.contains("console.firebase"))
        assertFalse(en.contains("https://"))

        assertTrue(hi.contains("कोड: IDX-01"))
        assertFalse(hi.contains("console.firebase"))
        assertFalse(hi.contains("https://"))

        val json = handleFirestoreError(err, OperationType.LIST, "organisations/org_1/busSummaries")
        val normalizedJson = json.replace("\\/", "/")
        assertTrue(normalizedJson.contains("\"operationType\":\"list\""))
        assertTrue(normalizedJson.contains("organisations/org_1/busSummaries"))
    }

    // -------------------------------------------------------------------------
    // B2: FileProvider cache containment, filename sanitization, stale pruning
    // -------------------------------------------------------------------------

    @Test
    fun shareCacheContainment_rejectsPrefixCollisionAndCleansStaleFiles() {
        val evilSiblingDir = File(context.cacheDir, "reports_evil").apply { mkdirs() }
        val evilFile = File(evilSiblingDir, "leak.pdf").apply { writeText("secret") }
        val resolved = WhatsAppIntentLauncher.ensureFileInProviderCache(context, evilFile)

        // Must NOT return the file outside cache/reports; must copy inside cache/reports
        val canonReports = File(context.cacheDir, "reports").canonicalFile
        assertTrue(resolved.canonicalFile.path.startsWith(canonReports.path + File.separator))
        assertNotEquals(evilFile.canonicalFile.path, resolved.canonicalFile.path)

        // Filename sanitization blocks path traversal and unsafe characters
        assertEquals("evil_report.pdf", WhatsAppIntentLauncher.sanitizeShareFileName("../../foo/bar\\../evil_report.pdf"))
        assertEquals("shared_report", WhatsAppIntentLauncher.sanitizeShareFileName("../../../"))

        // Stale cache cleanup removes files > 24h old while keeping fresh ones
        val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
        val staleFile = File(reportsDir, "old_report.pdf").apply {
            writeText("old")
            setLastModified(1_000_000L)
        }
        val freshFile = File(reportsDir, "fresh_report.pdf").apply {
            writeText("fresh")
            setLastModified(1_800_000_000_000L)
        }
        val deleted = WhatsAppIntentLauncher.cleanupStaleShareCache(
            context = context,
            maxAgeMs = 24L * 60L * 60L * 1000L,
            nowMs = 1_800_000_050_000L
        )
        assertTrue(deleted >= 1)
        assertFalse(staleFile.exists())
        assertTrue(freshFile.exists())
    }

    // -------------------------------------------------------------------------
    // B4: Screenshot protection (FLAG_SECURE) optional toggle (default OFF)
    // -------------------------------------------------------------------------

    @Test
    fun screenshotProtection_defaultsOffAndAppliesFlagSecureWhenEnabled() {
        assertFalse(prefsStore.isScreenshotProtectionEnabled())
        assertFalse(OfflinePrefsStore.screenshotProtectionState.value)

        val window = composeRule.activity.window
        applyWindowSecureFlag(window, isLocked = false, screenshotProtectionEnabled = false)
        assertEquals(0, window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE)

        applyWindowSecureFlag(window, isLocked = false, screenshotProtectionEnabled = true)
        assertTrue((window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0)

        applyWindowSecureFlag(window, isLocked = true, screenshotProtectionEnabled = false)
        assertTrue((window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0)

        applyWindowSecureFlag(window, isLocked = false, screenshotProtectionEnabled = false)
        assertEquals(0, window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE)

        // SettingsCatalog searchability (EN & HI)
        val uiState = SchoolUiState()
        assertTrue(
            SettingsCatalog.searchEntries("screenshot", uiState)
                .any { it.id == "screenshot_protection_flag_secure" && it.group == SettingsGroupId.DATA_BACKUP_ACCOUNT }
        )
        assertTrue(
            SettingsCatalog.searchEntries("स्क्रीनशॉट", uiState)
                .any { it.id == "screenshot_protection_flag_secure" }
        )
    }

    @Test
    fun screenshotProtectionSwitch_togglesOnAndOffInSecurityCard() {
        val lockController = AppLockController(
            prefsStore = prefsStore,
            authenticator = FakeM16LockAuthenticator(),
            clockMs = { 10_000L }
        )
        val feedback = FeedbackController()

        composeRule.setContent {
            CompositionLocalProvider(
                LocalAppLockController provides lockController,
                LocalFeedbackController provides feedback
            ) {
                SchoolAppTheme {
                    AppFeedbackHost(controller = feedback) {
                        Box(modifier = Modifier.width(340.dp).fillMaxSize()) {
                            SettingsSecurityAndCrashDiagnosticsCard(
                                appLockController = lockController,
                                offlinePrefs = prefsStore,
                                fragmentActivity = null,
                                feedbackController = feedback,
                                isHindi = false
                            )
                        }
                    }
                }
            }
        }

        val switchNode = composeRule.onNodeWithTag("settings_screenshot_protection_switch")
        switchNode.assertIsDisplayed()
        switchNode.assertIsOff()

        switchNode.performClick()
        composeRule.waitForIdle()
        assertTrue(prefsStore.isScreenshotProtectionEnabled())
        switchNode.assertIsOn()

        // Must also toggle cleanly back OFF
        switchNode.performClick()
        composeRule.waitForIdle()
        assertFalse(prefsStore.isScreenshotProtectionEnabled())
        switchNode.assertIsOff()
    }

    // -------------------------------------------------------------------------
    // B5: Parser hardening, ZIP traversal/bomb limits & CSV formula injection
    // -------------------------------------------------------------------------

    @Test
    fun xlsxAndCsvParsers_rejectTraversalAndBombs() {
        // 1. Zip entry traversal
        val traversalZip = ByteArrayOutputStream().apply {
            ZipOutputStream(this).use { zos ->
                zos.putNextEntry(ZipEntry("../../etc/passwd"))
                zos.write("root:x:0:0".toByteArray())
                zos.closeEntry()
            }
        }.toByteArray()
        val traversalResult = BulkStudentImportEngine.parseXlsxStream(ByteArrayInputStream(traversalZip))
        assertTrue(traversalResult.isFailure)
        assertTrue(traversalResult.exceptionOrNull()?.message?.contains("Unsafe archive path") == true)

        // 2. Entry count ZIP bomb (> 256 entries)
        val manyEntriesZip = ByteArrayOutputStream().apply {
            ZipOutputStream(this).use { zos ->
                repeat(260) { idx ->
                    zos.putNextEntry(ZipEntry("entry_$idx.xml"))
                    zos.write("<x/>".toByteArray())
                    zos.closeEntry()
                }
            }
        }.toByteArray()
        val entriesResult = BulkStudentImportEngine.parseXlsxStream(ByteArrayInputStream(manyEntriesZip))
        assertTrue(entriesResult.isFailure)
        assertTrue(entriesResult.exceptionOrNull()?.message?.contains("too many entries") == true)

        // 3. Single entry byte bomb (> 5 MB uncompressed inside compressed sheet1.xml)
        val giantSheetZip = ByteArrayOutputStream().apply {
            ZipOutputStream(this).use { zos ->
                zos.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
                val chunk = ByteArray(64 * 1024) { 'A'.code.toByte() }
                repeat(85) { zos.write(chunk) } // 5.44 MB
                zos.closeEntry()
            }
        }.toByteArray()
        val giantResult = BulkStudentImportEngine.parseXlsxStream(ByteArrayInputStream(giantSheetZip))
        assertTrue(giantResult.isFailure)
        assertTrue(giantResult.exceptionOrNull()?.message?.contains("uncompressed size limit") == true)

        // 4. Oversized CSV text (> 5M chars)
        val oversizedCsv = "a".repeat(5_000_005)
        assertTrue(BulkStudentImportEngine.parseCsvText(oversizedCsv).isFailure)

        // 5. Batch ZIP entry name sanitizer neutralizes traversal
        val sneakyStudent = sampleStudent(
            name = "../../Alice\\Smith",
            className = "../5",
            section = "..\\B"
        )
        val safeZipEntry = PdfReportGenerator.buildBatchZipEntryName(sneakyStudent, ReportType.ANNUAL)
        assertFalse(safeZipEntry.contains(".."))
        assertFalse(safeZipEntry.contains("/"))
        assertFalse(safeZipEntry.contains("\\"))
        assertTrue(safeZipEntry.endsWith(".pdf"))
    }

    @Test
    fun csvExporters_neutralizeFormulaInjectionWhilePreservingNegativeNumbers() {
        assertEquals("'=CMD()", CsvFormulaSanitizer.escapeCell("=CMD()"))
        assertEquals("'+1+1", CsvFormulaSanitizer.escapeCell("+1+1"))
        assertEquals("'@SUM(A1:A2)", CsvFormulaSanitizer.escapeCell("@SUM(A1:A2)"))
        assertEquals("'-cmd", CsvFormulaSanitizer.escapeCell("-cmd"))
        assertEquals("'  =1+2", CsvFormulaSanitizer.escapeCell("  =1+2"))
        assertEquals("'\t=1", CsvFormulaSanitizer.escapeCell("\t=1"))
        assertEquals("\"'\\r=1\"".replace("\\r", "\r"), CsvFormulaSanitizer.escapeCell("\r=1"))

        // Pure negative numbers must remain unprefixed
        assertEquals("-500", CsvFormulaSanitizer.escapeCell("-500"))
        assertEquals("-12.75", CsvFormulaSanitizer.escapeCell("-12.75"))

        // Gate register CSV
        val gateCsv = RemarksPtmAndGateEngine.buildGateRegisterCsv(
            passes = listOf(
                GatePassRecord(
                    id = "gp_1",
                    passNumber = "GP-1",
                    schoolId = "sch_1",
                    session = "2026-27",
                    dateIso = "2026-05-01",
                    leaveTime = "12:00",
                    studentId = "stu_1",
                    studentAdmNo = "101",
                    studentName = "=HYPERLINK(\"http://evil.example\")",
                    className = "5",
                    section = "A",
                    rollNo = 1,
                    reason = "+cmd|' /C calc'!A0",
                    pickupPersonName = "@attacker",
                    pickupRelation = "Uncle",
                    pickupMobile = "9999999999",
                    approvedByUid = "u1",
                    approvedByName = "Principal",
                    createdByUid = "u1",
                    createdByName = "Staff"
                )
            ),
            schoolName = "=EVIL()"
        )
        assertTrue(gateCsv.contains("'=EVIL()"))
        assertTrue(gateCsv.contains("'=HYPERLINK("))
        assertTrue(gateCsv.contains("'+cmd|' /C calc'!A0"))
        assertTrue(gateCsv.contains("'@attacker"))

        // Fee dues CSV
        val duesCsv = FeeReportsAndQueueEngine.buildDuesListCsv(
            rows = listOf(
                StudentDuesListRow(
                    schoolDocId = "sch_1",
                    schoolName = "=IMPORTXML(\"http://x\")",
                    studentDocId = "stu_1",
                    student = sampleStudent(name = "+BadName"),
                    dueBreakdowns = emptyList(),
                    dueByHead = mapOf(FeeHeadType.TUITION to 500),
                    dueMonths = listOf("APR"),
                    totalDueAmount = 500
                )
            ),
            session = "2026-27"
        )
        assertTrue(duesCsv.contains("'=IMPORTXML"))
        assertTrue(duesCsv.contains("'+BadName"))

        // Result analysis CSV
        val emptyOverview = ClassResultOverview(
            totalStudents = 0, appearedCount = 0, passCount = 0, failCount = 0, pendingCount = 0,
            passPercent = 0.0, averagePercent = 0.0,
            highestStudentName = "", highestObtained = 0.0, highestMax = 0, highestPercent = 0.0,
            lowestStudentName = "", lowestObtained = 0.0, lowestMax = 0, lowestPercent = 0.0,
            gradeDistribution = emptyList()
        )
        val analysisCsv = ResultAnalysisEngine.buildAnalysisCsv(
            schoolName = "=2+5",
            session = "2026-27",
            bundle = ResultAnalysisBundle(
                examFilter = ResultAnalysisExamFilter.ALL,
                scopeLabel = "@evilScope",
                totalExpectedEntries = 0,
                enteredEntries = 0,
                missingEntries = 0,
                overview = emptyOverview,
                toppers = emptyList(),
                subjectRows = emptyList(),
                weakStudents = emptyList(),
                comparisonRows = emptyList(),
                missingRows = emptyList(),
                evaluatedStudents = emptyList()
            )
        )
        assertTrue(analysisCsv.contains("\"'=2+5\""))
        assertTrue(analysisCsv.contains("\"'@evilScope\""))
    }

    @Test
    fun seededFuzz450_csvSanitizerAndZipEntrySanitizersNeverCrashOrLeakUnsafeOutput() {
        val rng = Random(20260416L)
        val alphabet = listOf('=', '+', '-', '@', '\t', '\r', '\n', '"', ',', '/', '\\', '.', 'A', '0', '9', ' ', '_')
        val dangerousLeadRegex = Regex("""^[\s]*[=+@]|^[\t\r]""")

        repeat(450) { iter ->
            val len = 1 + rng.nextInt(32)
            val raw = buildString(len) {
                repeat(len) { append(alphabet[rng.nextInt(alphabet.size)]) }
            }

            // 1. CSV formula sanitizer never throws and never outputs unescaped leading formula
            val escaped = CsvFormulaSanitizer.escapeCell(raw)
            val unquoted = if (escaped.startsWith("\"") && escaped.endsWith("\"") && escaped.length >= 2) {
                escaped.substring(1, escaped.length - 1).replace("\"\"", "\"")
            } else {
                escaped
            }
            assertFalse(
                "Fuzz iter $iter leaked dangerous formula trigger: $raw -> $escaped",
                dangerousLeadRegex.containsMatchIn(unquoted)
            )

            // 2. Zip entry name builder never contains path traversal or separators
            val entryName = PdfReportGenerator.buildBatchZipEntryName(
                sampleStudent(name = raw, className = raw, section = raw),
                ReportType.ANNUAL
            )
            assertFalse(entryName.contains(".."))
            assertFalse(entryName.contains("/"))
            assertFalse(entryName.contains("\\"))

            // 3. Malformed / random ZIP stream never throws uncaught exception out of parseXlsxStream
            val bogusBytes = ByteArray(16 + (iter % 64))
            rng.nextBytes(bogusBytes)
            BulkStudentImportEngine.parseXlsxStream(ByteArrayInputStream(bogusBytes))
        }
    }
}
