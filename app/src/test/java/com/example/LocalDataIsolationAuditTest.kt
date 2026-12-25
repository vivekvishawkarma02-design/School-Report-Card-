package com.example

import android.content.Context
import android.util.LruCache
import androidx.fragment.app.FragmentActivity
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.LegacyBackupPayload
import com.example.data.LegacyBackupStudent
import com.example.data.LegacyBackupSubject
import com.example.data.LegacyImportTarget
import com.example.data.MarkEntity
import com.example.data.ReportCardRepository
import com.example.data.SchoolSettingsEntity
import com.example.data.cloud.ChildSummaryBatchWriter
import com.example.data.cloud.ChildSummaryPublisher
import com.example.data.cloud.ExistingSummaryMeta
import com.example.data.cloud.OfflinePrefsStore
import com.example.data.cloud.SummaryWriteOp
import com.example.domain.AuthMethod
import com.example.domain.BuiltChildSummary
import com.example.domain.ChildSummaryTrigger
import com.example.domain.HomeShortcutId
import com.example.domain.MarkComponent
import com.example.domain.PendingPurchaseVerification
import com.example.ui.SharedPrefsHomePrefsStore
import com.example.util.AppLockController
import com.example.util.BiometricAuthResult
import com.example.util.DeviceCredentialCapability
import com.example.util.ImageUtils
import com.example.util.LockAuthenticator
import com.example.util.MaskedErrorLog
import com.example.util.WhatsAppIntentLauncher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * LOCAL-ISO-1 local-data isolation audit tests.
 *
 * - Normal tests verify existing isolation mechanisms AND factually document current baseline
 *   behavior without failing CI.
 * - Real-leak reproduction tests are gated behind env var `RUN_KNOWN_ISSUES=1` (NOT `@Ignore`),
 *   so the default suite stays green while `RUN_KNOWN_ISSUES=1` fails on each unfixed real leak.
 * - Strictly fake synthetic data only (no real emails, phone numbers, org codes, or secrets).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LocalDataIsolationAuditTest {

    private lateinit var context: Context
    private lateinit var offlinePrefs: OfflinePrefsStore
    private lateinit var homePrefs: SharedPrefsHomePrefsStore
    private var testDb: AppDatabase? = null

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        offlinePrefs = OfflinePrefsStore(context)
        homePrefs = SharedPrefsHomePrefsStore(context)
        clearAllTestArtifacts()
    }

    @After
    fun tearDown() {
        testDb?.close()
        testDb = null
        clearAllTestArtifacts()
    }

    private fun clearAllTestArtifacts() {
        context.getSharedPreferences("school_report_offline_sync_prefs", Context.MODE_PRIVATE)
            .edit().clear().commit()
        context.getSharedPreferences(SharedPrefsHomePrefsStore.PREFS_NAME, Context.MODE_PRIVATE)
            .edit().clear().commit()
        MaskedErrorLog.clear(context)
        MaskedErrorLog.resetInMemoryCacheForTest()
        ImageUtils.clearLogoCache()
        context.deleteDatabase(AppDatabase.DB_NAME)
        listOf(
            "reports",
            "backups",
            "timetables",
            "phase7_reports",
            "phase8_attendance_pdfs",
            "phase9_fee_pdfs",
            "phase9_register_pdfs",
            "phase10_pdfs",
            "phase11_pdfs",
            "marksheet_register",
            "timetable_pdfs",
            "exports",
            "shared_pdfs"
        ).forEach { sub ->
            File(context.cacheDir, sub).deleteRecursively()
        }
    }

    private fun createAndAttachRoomDb(): ReportCardRepository {
        val db = Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            AppDatabase.DB_NAME
        ).allowMainThreadQueries().build()
        testDb = db
        return ReportCardRepository(
            daoProvider = { db.reportCardDao() },
            hasLocalDatabaseProvider = { context.getDatabasePath(AppDatabase.DB_NAME).exists() }
        )
    }

    private fun buildFakeLegacyPayload(
        schoolName: String = "Fake Alpha School",
        studentName: String = "Fake Student One",
        admNo: String = "FAKE-001"
    ): LegacyBackupPayload {
        return LegacyBackupPayload(
            settings = SchoolSettingsEntity(
                id = 1,
                currentSession = "2026-2027",
                sessionsCsv = "2026-2027",
                passPercent = 33
            ),
            suggestedSchools = emptyList(),
            subjects = listOf(LegacyBackupSubject(legacyGroupId = 2, name = "Math", sortOrder = 0)),
            students = listOf(
                LegacyBackupStudent(
                    oldId = 101L,
                    session = "2026-2027",
                    admNo = admNo,
                    name = studentName,
                    fatherName = "Fake Parent",
                    motherName = "Fake Mother",
                    dob = "2015-01-01",
                    mobile = "0000000000",
                    address = "Fake Lane 1",
                    photoBase64 = "",
                    className = "1st",
                    section = "A",
                    rollNo = 1,
                    isSample = false
                )
            ),
            marks = listOf(
                MarkEntity(
                    studentId = 101L,
                    subjectName = "Math",
                    componentKey = MarkComponent.T1_UT.key,
                    rawValue = "25"
                )
            ),
            coScholastic = emptyList(),
            termInfos = emptyList()
        )
    }

    private fun fakeAlwaysSuccessAuthenticator(): LockAuthenticator = object : LockAuthenticator {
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

    private fun requireKnownIssuesRun() {
        assumeTrue(
            "Known-issue real-leak test is gated behind RUN_KNOWN_ISSUES=1",
            System.getenv("RUN_KNOWN_ISSUES") == "1"
        )
    }

    /**
     * Simulates the exact non-Firebase local cleanup performed by
     * `GoogleAuthHelper.signOutAndClearLocalCache` (`AuthManager.kt:572-574`).
     */
    private fun simulateNonFirebaseSignOutCleanup() {
        ChildSummaryPublisher.clearSessionCaches()
        MaskedErrorLog.clear(context)
        OfflinePrefsStore(context).clearAll()
    }

    // =========================================================================
    // 1. VERIFIED EXISTING ISOLATION & BASELINE BEHAVIOR TESTS (ALWAYS RUN)
    // =========================================================================

    @Test
    fun offlinePrefs_clearAll_removesUserAndOrgKeys_andPreservesOnlyDeviceKeys() {
        val rawPrefs = context.getSharedPreferences("school_report_offline_sync_prefs", Context.MODE_PRIVATE)

        // Device-level keys that OfflinePrefsStore.clearAll() intentionally preserves
        val installMs = offlinePrefs.getOrInitFirstInstallMs(1_700_000_000_000L)
        offlinePrefs.setLastKnownServerOffsetMs(offsetMs = 0L, wallNowMs = 1_700_000_500_000L, elapsedRealtimeMs = 10L)
        offlinePrefs.setCrashReportingEnabled(true)

        // User/org/session keys that must be cleared
        offlinePrefs.setLastSelectedOrgId("uid_alpha", "org_alpha")
        offlinePrefs.setLastSelectedSchoolDocId("uid_alpha", "org_alpha", "sch_alpha")
        offlinePrefs.setLastSelectedSession("uid_alpha", "org_alpha", "2026-2027")
        offlinePrefs.setLastSelectedTopRoute("uid_alpha", "org_alpha", "students")
        offlinePrefs.setLastSignInMethod("uid_alpha", AuthMethod.GOOGLE)
        offlinePrefs.setDismissedLapsedNoticeMarker("org_alpha", 123456L)
        offlinePrefs.savePendingPurchaseVerification(
            PendingPurchaseVerification(orgId = "org_alpha", purchaseToken = "fake_token_1")
        )
        offlinePrefs.setHindiLabelsEnabled(false)
        offlinePrefs.setAppLockEnabled(true)
        offlinePrefs.setScreenshotProtectionEnabled(true)

        offlinePrefs.clearAll()

        // Immediately after clearAll(), only the 3 preserved device keys remain
        assertEquals(installMs, rawPrefs.getLong("p16a_first_install_ms", 0L))
        assertEquals(1_700_000_500_000L, rawPrefs.getLong("l1b_last_known_server_now_ms", 0L))
        assertTrue(rawPrefs.getBoolean("q1b_crash_reporting_enabled", false))
        assertEquals(
            setOf("p16a_first_install_ms", "l1b_last_known_server_now_ms", "q1b_crash_reporting_enabled"),
            rawPrefs.all.keys
        )

        assertNull(offlinePrefs.getLastSelectedOrgId("uid_alpha"))
        assertNull(offlinePrefs.getLastSelectedSchoolDocId("uid_alpha", "org_alpha"))
        assertNull(offlinePrefs.getLastSelectedSession("uid_alpha", "org_alpha"))
        assertNull(offlinePrefs.getLastSelectedTopRoute("uid_alpha", "org_alpha"))
        assertNull(offlinePrefs.getLastSignInMethod("uid_alpha"))
        assertEquals(0L, offlinePrefs.getDismissedLapsedNoticeMarker("org_alpha"))
        assertTrue(offlinePrefs.loadPendingPurchaseVerifications().isEmpty())
        assertTrue(offlinePrefs.getHindiLabelsEnabled(true))
        assertFalse(offlinePrefs.isAppLockEnabled())
        assertFalse(OfflinePrefsStore.screenshotProtectionState.value)
    }

    @Test
    fun maskedErrorLog_clear_clearsMemoryAndPrefs() {
        MaskedErrorLog.init(context)
        MaskedErrorLog.record(
            throwable = IllegalStateException("Fake failure for audit"),
            area = "audit_test",
            context = context
        )
        assertTrue(MaskedErrorLog.readEntries(context).isNotEmpty())

        MaskedErrorLog.clear(context)
        assertTrue(MaskedErrorLog.readEntries(context).isEmpty())

        MaskedErrorLog.resetInMemoryCacheForTest()
        assertTrue(MaskedErrorLog.readEntries(context).isEmpty())
    }

    @Test
    fun homeLocalPrefs_shortcutsAndRecentStudents_areUidScoped() {
        homePrefs.savePinnedShortcuts("uid_alpha", "owner", listOf(HomeShortcutId.TAKE_ATTENDANCE, HomeShortcutId.COLLECT_FEE))
        homePrefs.recordRecentStudentId("uid_alpha", "sch_shared", "stu_alpha_1")

        // Different UID cannot read User A's shortcuts or recent student doc IDs
        assertNull(homePrefs.loadPinnedShortcuts("uid_beta", "owner"))
        assertTrue(homePrefs.loadRecentStudentIds("uid_beta", "sch_shared").isEmpty())

        // User A's own keys still exist
        assertEquals(listOf("stu_alpha_1"), homePrefs.loadRecentStudentIds("uid_alpha", "sch_shared"))
    }

    @Test
    fun appLockController_signOutFromLockScreen_disablesAndUnlocks() {
        val controller = AppLockController(
            prefsStore = offlinePrefs,
            authenticator = fakeAlwaysSuccessAuthenticator()
        )
        var enabledResult = false
        controller.requestEnableAppLock(activity = null) { enabled, _, _ ->
            enabledResult = enabled
        }
        assertTrue(enabledResult)
        assertTrue(controller.uiState.value.isEnabled)

        var signOutInvoked = false
        controller.onSignOutFromLockScreen {
            signOutInvoked = true
        }
        assertTrue(signOutInvoked)
        assertFalse(controller.uiState.value.isEnabled)
        assertFalse(controller.uiState.value.isLocked)
        assertFalse(offlinePrefs.isAppLockEnabled())
    }

    @Test
    fun whatsappCleanupStaleShareCache_deletesOnlyOldFilesInThreeLegacyDirs() {
        val nowMs = 1_700_000_000_000L
        val oldMs = nowMs - (25L * 60L * 60L * 1000L)
        val freshMs = nowMs - (1L * 60L * 60L * 1000L)

        val oldReport = File(File(context.cacheDir, "reports").apply { mkdirs() }, "fake_old_report.pdf").apply {
            writeText("fake")
            setLastModified(oldMs)
        }
        val freshReport = File(File(context.cacheDir, "reports").apply { mkdirs() }, "fake_fresh_report.pdf").apply {
            writeText("fake")
            setLastModified(freshMs)
        }
        val oldFeePdf = File(File(context.cacheDir, "phase9_fee_pdfs").apply { mkdirs() }, "fake_old_fee.pdf").apply {
            writeText("fake")
            setLastModified(oldMs)
        }

        val deleted = WhatsAppIntentLauncher.cleanupStaleShareCache(
            context = context,
            maxAgeMs = 24L * 60L * 60L * 1000L,
            nowMs = nowMs
        )

        assertEquals(1, deleted)
        assertFalse(oldReport.exists())
        assertTrue(freshReport.exists())
        // Documents current gap: phase9_fee_pdfs is outside cleanupStaleShareCache's 3-dir allow-list
        assertTrue(oldFeePdf.exists())
    }

    @Test
    fun roomDb_legacyImportBaseline_survivesSignOutCleanup_provingUnscopedPersistence() = runBlocking {
        val repo = createAndAttachRoomDb()
        val payload = buildFakeLegacyPayload()
        val importRes = repo.importLegacyBackup(
            legacy = payload,
            target = LegacyImportTarget.CreateNewSchool(
                name = "Fake Alpha School",
                address = "Fake Address",
                mobile = "0000000000",
                email = "",
                logoBase64 = ""
            )
        )
        assertTrue(importRes.isSuccess)

        simulateNonFirebaseSignOutCleanup()

        // Factual baseline check: Room DB file & rows remain intact after sign-out cleanup
        assertTrue(repo.hasLocalDatabaseFile())
        val snapshotAfterSignOut = repo.getFullBackupSnapshot()
        assertEquals(1, snapshotAfterSignOut.schools.size)
        assertEquals("Fake Alpha School", snapshotAfterSignOut.schools.first().name)
        assertEquals(1, snapshotAfterSignOut.students.size)
        assertEquals("Fake Student One", snapshotAfterSignOut.students.first().name)
        assertEquals(1, snapshotAfterSignOut.marks.size)
    }

    // =========================================================================
    // 2. GATED REAL-LEAK REPRODUCTION TESTS (RUN WITH RUN_KNOWN_ISSUES=1)
    // =========================================================================

    @Test
    fun knownIssue_roomDb_userADataMustNotSurviveSignOutForUserB() = runBlocking {
        requireKnownIssuesRun()
        val repo = createAndAttachRoomDb()
        val importRes = repo.importLegacyBackup(
            legacy = buildFakeLegacyPayload(
                schoolName = "Fake Alpha Public School",
                studentName = "Fake Student Alpha",
                admNo = "FAKE-A-01"
            ),
            target = LegacyImportTarget.CreateNewSchool(
                name = "Fake Alpha Public School",
                address = "Fake Road",
                mobile = "0000000000",
                email = "",
                logoBase64 = ""
            )
        )
        assertTrue(importRes.isSuccess)

        simulateNonFirebaseSignOutCleanup()

        // What User B's OrgSessionViewModel.inspectLocalPhoneData() reads on the same phone
        val snapshotSeenByUserB = repo.getFullBackupSnapshot()
        assertTrue(
            "User A's Room rows (${snapshotSeenByUserB.schools.size} school, " +
                "${snapshotSeenByUserB.students.size} student) survived sign-out and are exposed to User B",
            snapshotSeenByUserB.schools.isEmpty() && snapshotSeenByUserB.students.isEmpty()
        )
    }

    @Test
    fun knownIssue_homeLocalPrefs_onboardingChecklistAndRecentIdsMustBeClearedOnSignOut() {
        requireKnownIssuesRun()
        homePrefs.recordRecentStudentId("uid_alpha", "sch_alpha", "stu_alpha_99")
        homePrefs.setOnboardingChecklistDismissed("org_alpha", "sch_alpha", true)

        simulateNonFirebaseSignOutCleanup()

        assertTrue(
            "Recent student IDs stayed on disk in school_report_home_prefs after sign-out",
            homePrefs.loadRecentStudentIds("uid_alpha", "sch_alpha").isEmpty()
        )
        assertFalse(
            "onboardingChecklistDismissed is not uid-scoped and survived sign-out",
            homePrefs.isOnboardingChecklistDismissed("org_alpha", "sch_alpha")
        )
    }

    @Test
    fun knownIssue_childSummaryPublisher_clearSessionCachesMustClearRetryQueue() = runBlocking {
        requireKnownIssuesRun()
        val failingWriter = object : ChildSummaryBatchWriter {
            override suspend fun readExistingMeta(orgId: String, childKey: String): ExistingSummaryMeta =
                ExistingSummaryMeta(exists = false)

            override suspend fun commitBatch(orgId: String, items: List<SummaryWriteOp>) {
                throw IllegalStateException("Simulated offline failure")
            }
        }
        val publisherScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val publisher = ChildSummaryPublisher(
                writer = failingWriter,
                scope = publisherScope,
                debounceMs = 60_000L,
                retryDelayMs = 60_000L
            )
            val summary = BuiltChildSummary(
                childKey = "fake_child_key_1",
                orgId = "org_alpha",
                schoolId = "sch_alpha",
                status = "ACTIVE",
                readOnlyUntilMs = 0L,
                summaryHash = "fake_hash_1",
                truncated = false,
                estimatedBytes = 64,
                payload = mapOf("status" to "ACTIVE")
            )
            val res = publisher.publishImmediate(
                orgId = "org_alpha",
                summary = summary,
                forceWrite = true,
                trigger = ChildSummaryTrigger.GUARDIAN_LINK
            )
            assertTrue(res.isFailure)
            assertEquals(1, publisher.pendingRetryCount())

            ChildSummaryPublisher.clearSessionCaches()

            assertEquals(
                "ChildSummaryPublisher.clearSessionCaches() left org_alpha's retryQueue item queued",
                0,
                publisher.pendingRetryCount()
            )
        } finally {
            publisherScope.cancel()
        }
    }

    @Test
    fun knownIssue_appLockController_settingsSignOutMustResetInMemoryState() {
        requireKnownIssuesRun()
        val controller = AppLockController(
            prefsStore = offlinePrefs,
            authenticator = fakeAlwaysSuccessAuthenticator()
        )
        controller.requestEnableAppLock(activity = null) { _, _, _ -> }
        assertTrue(controller.uiState.value.isEnabled)

        // Settings sign-out calls performSignOut() -> OfflinePrefsStore.clearAll(), NOT onSignOutFromLockScreen()
        simulateNonFirebaseSignOutCleanup()
        assertFalse(offlinePrefs.isAppLockEnabled())

        assertFalse(
            "AppLockController in-memory uiState.isEnabled stayed true after Settings sign-out cleared prefs",
            controller.uiState.value.isEnabled
        )
    }

    @Test
    fun knownIssue_imageUtils_decodedLogoCacheMustBeClearedOnSignOut() {
        requireKnownIssuesRun()
        // Minimal valid 1x1 transparent PNG
        val tinyPngBase64 =
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII="
        val bitmap = ImageUtils.resolveSchoolLogoBitmap(tinyPngBase64, maxDimPx = 64)
        // Only assert eviction if Robolectric decoded the bitmap
        assumeTrue("Robolectric BitmapFactory returned null for test PNG", bitmap != null)

        simulateNonFirebaseSignOutCleanup()

        val cacheField = ImageUtils::class.java.getDeclaredField("decodedLogoCache")
        cacheField.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        val cache = cacheField.get(ImageUtils) as LruCache<String, *>
        assertEquals(
            "ImageUtils.decodedLogoCache was not cleared on sign-out",
            0,
            cache.size()
        )
    }
}
