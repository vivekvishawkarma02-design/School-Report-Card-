package com.example

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.ReportCardRepository
import com.example.data.SchoolEntity
import com.example.data.SchoolTemplateSource
import com.example.data.StudentEntity
import com.example.data.cloud.OfflinePrefsStore
import com.example.data.cloud.OrgCloudRepository
import com.example.domain.DefaultSchoolTemplate
import com.example.domain.DefaultSubjects
import com.example.domain.K12Template
import com.example.domain.OrgPlanDocument
import com.example.domain.OrgPlanStatusSnapshot
import com.example.domain.OrgSubscription
import com.example.domain.OrgSubscriptionStatus
import com.example.domain.PendingPurchaseVerification
import com.example.domain.ResultAnalysisEngine
import com.example.domain.ResultAnalysisExamFilter
import com.example.domain.ResultAnalysisScopedData
import com.example.domain.SchoolPlanState
import com.example.domain.SchoolPlanTier
import com.example.ui.SchoolFormDialog
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.UniversalSchoolHeader
import com.example.ui.theme.SchoolAppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MainLaunchK12TabletAndCacheTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun makeStudent(id: Long, className: String, section: String = "A", rollNo: Int = 1) =
        StudentEntity(
            id = id,
            schoolId = 1L,
            session = "2026-2027",
            admNo = "ADM$id",
            name = "Student $id",
            fatherName = "Father $id",
            motherName = "Mother $id",
            dob = "2010-01-01",
            mobile = "9000000000",
            address = "Line $id",
            className = className,
            section = section,
            rollNo = rollNo
        )

    @Test
    fun resultAnalysis_sortsK12AndRomanClassesRightAfter8th() {
        val mixedStudents = listOf(
            makeStudent(1L, "12th"),
            makeStudent(2L, "UnknownClass"),
            makeStudent(3L, "9th"),
            makeStudent(4L, "8th"),
            makeStudent(5L, "XI"),
            makeStudent(6L, "Nursery"),
            makeStudent(7L, "X"),
            makeStudent(8L, "10th"),
            makeStudent(9L, "IX"),
            makeStudent(10L, "XII"),
            makeStudent(11L, "11th")
        )
        val scoped = ResultAnalysisScopedData(
            allowedClasses = mixedStudents.map { it.className }.distinct(),
            allowedSectionsByClass = emptyMap(),
            subjectsByClassSection = emptyMap(),
            scopedStudents = mixedStudents,
            scopedMarks = emptyList(),
            isTeacherRestricted = false
        )
        val bundle = ResultAnalysisEngine.computeBundle(
            scopedData = scoped,
            schoolDocId = "sch_1",
            selectedClass = null,
            selectedSection = null,
            examFilter = ResultAnalysisExamFilter.ALL,
            classOrder = emptyList()
        )
        val orderedClasses = bundle.evaluatedStudents.map { it.student.className }
        // Exact order: Nursery < 8th < (9th, IX) < (X, 10th) < (XI, 11th) < (12th, XII) < UnknownClass
        assertEquals("Nursery", orderedClasses.first())
        assertEquals("8th", orderedClasses[1])
        assertEquals(setOf("9th", "IX"), orderedClasses.subList(2, 4).toSet())
        assertEquals(setOf("10th", "X"), orderedClasses.subList(4, 6).toSet())
        assertEquals(setOf("11th", "XI"), orderedClasses.subList(6, 8).toSet())
        assertEquals(setOf("12th", "XII"), orderedClasses.subList(8, 10).toSet())
        assertEquals("UnknownClass", orderedClasses.last())
    }

    @Test
    fun k12Template_keepsDefaultNurseryTo8thUntouched_andAdds9thTo12th() {
        assertEquals(3, DefaultSchoolTemplate.groups.size)
        assertEquals(
            listOf("Nursery", "LKG", "UKG", "1st", "2nd", "3rd", "4th", "5th", "6th", "7th", "8th"),
            DefaultSchoolTemplate.allDefaultClasses
        )

        assertEquals(2, K12Template.groups.size)
        assertEquals(listOf("9th", "10th", "11th", "12th"), K12Template.allK12Classes)
        assertEquals(
            DefaultSchoolTemplate.allDefaultClasses + listOf("9th", "10th", "11th", "12th"),
            K12Template.allNurseryTo12Classes
        )
        assertTrue(DefaultSubjects.forTemplateKey(K12Template.KEY_SECONDARY).isNotEmpty())
        assertTrue(DefaultSubjects.forTemplateKey(K12Template.KEY_SENIOR_SECONDARY).isNotEmpty())
        assertEquals(K12Template.KEY_SECONDARY, K12Template.inferK12GroupKeyForClass("IX"))
        assertEquals(K12Template.KEY_SENIOR_SECONDARY, K12Template.inferK12GroupKeyForClass("XII"))
        assertNull(K12Template.inferK12GroupKeyForClass("8th"))

        val (defaultGroups, defaultClasses) = OrgCloudRepository.buildDefaultTemplateStructures()
        assertEquals(3, defaultGroups.size)
        assertEquals(11, defaultClasses.size)

        val (k12Groups, k12Classes) = OrgCloudRepository.buildK12TemplateStructures()
        assertEquals(5, k12Groups.size)
        assertEquals(15, k12Classes.size)
        assertEquals(
            DefaultSchoolTemplate.allDefaultClasses + listOf("9th", "10th", "11th", "12th"),
            k12Classes.sortedBy { it.sortOrder }.map { it.name }
        )
    }

    @Test
    fun repositoryCreateSchool_withK12Template_seeds5GroupsAnd15Classes() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db.reportCardDao()
            val repo = ReportCardRepository(dao)
            val createdId = repo.createSchool(
                name = "K12 Senior Academy",
                address = "Main Road",
                mobile = "9876543210",
                email = "info@k12.example",
                logoBase64 = "",
                active = true,
                templateSource = SchoolTemplateSource.K12Template
            ).getOrThrow()

            val groups = dao.getClassGroupsForSchool(createdId)
            val classes = dao.getClassesForSchool(createdId).sortedBy { it.sortOrder }
            assertEquals(5, groups.size)
            assertEquals(15, classes.size)
            assertEquals(
                listOf("Nursery", "LKG", "UKG", "1st", "2nd", "3rd", "4th", "5th", "6th", "7th", "8th", "9th", "10th", "11th", "12th"),
                classes.map { it.name }
            )
            assertTrue(groups.any { it.templateKey == K12Template.KEY_SECONDARY })
            assertTrue(groups.any { it.templateKey == K12Template.KEY_SENIOR_SECONDARY })
        } finally {
            db.close()
        }
    }

    @Test
    fun clearOrgTransientCaches_clearsOnlyTargetOrg_andPreservesBillingQueue() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = OfflinePrefsStore(context)
        prefs.clearAll()

        prefs.setCachedOrgSubscription(
            "org_a",
            OrgSubscription(
                status = OrgSubscriptionStatus.ACTIVE,
                plan = "monthly",
                expiresAtMs = 9999999L
            )
        )
        prefs.setCachedOrgPlanDocument(
            "org_a",
            OrgPlanDocument(
                planId = SchoolPlanTier.VIKAS.id,
                state = SchoolPlanState.ACTIVE_PAID,
                activeChildCount = 120
            )
        )
        prefs.setDismissedLapsedNoticeMarker("org_a", 123456L)
        prefs.setLastActiveOrgIdAnyUser("org_a")

        prefs.setCachedOrgSubscription(
            "org_b",
            OrgSubscription(
                status = OrgSubscriptionStatus.ACTIVE,
                plan = "yearly",
                expiresAtMs = 8888888L
            )
        )
        prefs.setDismissedLapsedNoticeMarker("org_b", 654321L)

        prefs.savePendingPurchaseVerification(
            PendingPurchaseVerification(
                orgId = "org_a",
                purchaseToken = "tok_123",
                productId = "plan_product",
                basePlanId = "monthly",
                queuedAtMs = 111L
            )
        )

        prefs.clearOrgTransientCaches("org_a")

        assertFalse(prefs.hasCachedOrgSubscription("org_a"))
        assertNull(prefs.getCachedOrgPlanDocument("org_a"))
        assertEquals(0L, prefs.getDismissedLapsedNoticeMarker("org_a"))
        assertNull(prefs.getLastActiveOrgIdAnyUser())

        // Other org untouched
        assertTrue(prefs.hasCachedOrgSubscription("org_b"))
        assertEquals(654321L, prefs.getDismissedLapsedNoticeMarker("org_b"))

        // Pending Play Billing verification queue untouched
        assertEquals(1, prefs.loadPendingPurchaseVerifications("org_a").size)
        assertEquals("tok_123", prefs.loadPendingPurchaseVerifications("org_a").first().purchaseToken)
    }

    @Test
    fun clearAllTablesIfPresent_doesNotCreateDbWhenMissing_andClearsWhenPresent() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.deleteDatabase(AppDatabase.DB_NAME)
        val dbFile = context.getDatabasePath(AppDatabase.DB_NAME)
        assertFalse(dbFile.exists())

        val clearedWhenMissing = AppDatabase.clearAllTablesIfPresent(context)
        assertFalse(clearedWhenMissing)
        assertFalse("Must never create DB file when absent", dbFile.exists())

        val db = AppDatabase.getInstance(context)
        val dao = db.reportCardDao()
        dao.insertSchool(SchoolEntity(name = "Existing School"))
        assertTrue(dbFile.exists())
        assertEquals(1, dao.getAllSchools().size)

        val clearedWhenPresent = withContext(Dispatchers.IO) {
            AppDatabase.clearAllTablesIfPresent(context)
        }
        assertTrue(clearedWhenPresent)
        assertEquals(0, dao.getAllSchools().size)
    }

    @Test
    fun adaptiveLayoutRules_tabletAndFontScaleThresholds() {
        assertFalse(AdaptiveLayoutRules.isTabletWidth(599.dp))
        assertTrue(AdaptiveLayoutRules.isTabletWidth(600.dp))
        assertFalse(AdaptiveLayoutRules.isExpandedWidth(839.dp))
        assertTrue(AdaptiveLayoutRules.isExpandedWidth(840.dp))
        assertEquals(1, AdaptiveLayoutRules.maxColumnsForWidth(412.dp, 1.0f))
        assertEquals(2, AdaptiveLayoutRules.maxColumnsForWidth(600.dp, 1.0f))
        assertEquals(1, AdaptiveLayoutRules.maxColumnsForWidth(800.dp, 1.8f))
    }

    @Test
    fun universalSchoolHeader_at320dpAndFontScale2_stacksPlanChipWithoutClipping() {
        composeRule.setContent {
            SchoolAppTheme {
                CompositionLocalProvider(
                    LocalDensity provides Density(density = 2f, fontScale = 2.0f)
                ) {
                    Box(modifier = Modifier.width(320.dp)) {
                        UniversalSchoolHeader(
                            schoolName = "Shri Saraswati Vidya Mandir Senior Secondary School",
                            schoolLogoBase64 = "",
                            activeSchoolId = 1L,
                            switchableSchools = listOf(SchoolEntity(id = 1L, name = "Shri Saraswati Vidya Mandir")),
                            subtitle = "Fri, 25 Dec • 2026-2027",
                            isHindi = false,
                            onSelectSchool = {},
                            planStatus = OrgPlanStatusSnapshot(
                                currentPlan = SchoolPlanTier.AARAMBH,
                                state = SchoolPlanState.TRIAL_7D
                            ),
                            isOwner = true,
                            onOpenSubscriptionScreen = {}
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag("universal_header_plan_chip_stacked_row").assertIsDisplayed()
        val chipBounds = composeRule.onNodeWithTag("home_plan_chip").getUnclippedBoundsInRoot()
        assertTrue(
            "Plan chip must keep >= 48dp accessible height, was ${chipBounds.height}",
            chipBounds.height >= 47.5.dp
        )
    }

    @Test
    fun schoolFormDialog_allowsSelectingK12Template() {
        var capturedSource: SchoolTemplateSource? = null
        composeRule.setContent {
            SchoolAppTheme {
                SchoolFormDialog(
                    existing = null,
                    existingSchools = emptyList(),
                    onSaveNew = { _, _, _, _, _, _, source, done ->
                        capturedSource = source
                        done(true, null)
                    },
                    onSaveEdit = { _, done -> done(true, null) },
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("school_template_default_option").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("school_template_k12_option").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("school_name_input").performScrollTo().performTextInput("Sunrise K12 School")
        composeRule.onNodeWithTag("save_school_button").performClick()
        assertEquals(SchoolTemplateSource.K12Template, capturedSource)
    }
}
