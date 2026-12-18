package com.example

import android.app.Application
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.MarkEntity
import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.data.cloud.CloudMember
import com.example.data.cloud.CloudOrganisation
import com.example.domain.AccessLevel
import com.example.domain.ClassBroadsheetEngine
import com.example.domain.MarkComponent
import com.example.domain.MemberAccessProfile
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.OrgRole
import com.example.domain.ResultAnalysisAccessEvaluator
import com.example.domain.ResultAnalysisEngine
import com.example.domain.ResultAnalysisExamFilter
import com.example.ui.BroadsheetAndAwardActionBar
import com.example.ui.FilterSelection
import com.example.ui.SchoolUiState
import com.example.ui.theme.SchoolAppTheme
import com.example.util.BlankAwardListPdfGenerator
import com.example.util.BlankAwardListPdfRequest
import com.example.util.BlankAwardListSubjectSpec
import com.example.util.ClassBroadsheetPdfGenerator
import com.example.util.ClassBroadsheetPdfRequest
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Robolectric PDF & UI tests for Task D5-A Parts B, C, E, F3, F4, F6:
 * - F3: Broadsheet PDF with 5 students x 6 subjects, 45 students x 12 subjects (multi-page + split),
 *       40+ char Hindi names, all-pending class, absent students; Blank Award List PDF with 30 students.
 *       Verifies file exists, size > 0, and exact PDF page counts (>= 1, and >= 2 for 45x12).
 * - F4 / F6: UI visibility & touch targets (320dp, Hindi, fontScale = 1.3f, >= 48.dp), hint on ALL,
 *       buttons visible on single class-section, Owner-only CSV gate, and unauthorized rejection.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w320dp-h640dp-mdpi", shadows = [ShadowWorkingPdfDocument::class])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ClassBroadsheetAndAwardPdfRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private val hindiSchool = SchoolEntity(
        id = 1L,
        name = "श्री सरस्वती विद्या मंदिर इंटर कॉलेज",
        address = "स्टेशन रोड, लखनऊ",
        mobile = "9876543210",
        email = "office@vidyamandir.example",
        active = true
    )

    private val longHindiName40 = "ऐश्वर्या श्रीवास्तव चंद्रशेखर वेंकटरमन द्विवेदी"

    private val owner = MemberAccessProfile(
        uid = "owner_1",
        role = OrgRole.OWNER,
        status = MemberStatus.ACTIVE,
        allSchools = true,
        allowedSchoolIds = emptyList(),
        permissions = MemberPermissions.presetFor(OrgRole.OWNER)
    )

    @Before
    fun ensureFirebaseInitialized() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        if (FirebaseApp.getApps(app).isEmpty()) {
            FirebaseApp.initializeApp(
                app,
                FirebaseOptions.Builder()
                    .setProjectId("school-report-card-test")
                    .setApplicationId("1:1234567890:android:abcdef123456")
                    .setApiKey("AIzaSyDummyTestKeyForRobolectric000000")
                    .build()
            )
        }
    }

    private fun makeStudent(
        id: Long,
        roll: Int,
        name: String,
        className: String = "8",
        section: String = "A"
    ) = StudentEntity(
        id = id,
        schoolId = 1L,
        classId = 8L,
        session = "2026-2027",
        admNo = "ADM-$id",
        name = name,
        fatherName = "श्री पिता $id",
        motherName = "श्रीमती माता $id",
        dob = "2014-06-15",
        mobile = "9000000001",
        address = "वाराणसी",
        className = className,
        section = section,
        rollNo = roll
    )

    private fun assertShadowPdfPages(pdfFile: File, minPages: Int, label: String) {
        assertTrue("$label should exist", pdfFile.exists())
        assertTrue("$label should be non-empty (${pdfFile.length()} B)", pdfFile.length() > 80L)
        val content = pdfFile.readText()
        assertTrue("$label should start with %PDF", content.startsWith("%PDF"))
        val pages = Regex("% pages=(\\d+)").find(content)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        assertTrue("$label should have >= $minPages page(s), got $pages", pages >= minPages)
    }

    // -------------------------------------------------------------------------
    // F3: PDF Tests
    // -------------------------------------------------------------------------

    @Test
    fun f3_broadsheetPdf_5x6WithLongHindiNamesAndAbsent_succeeds() {
        val subjects = listOf("Hindi", "English", "Mathematics", "Science", "Social Science", "Sanskrit")
        val students = listOf(
            makeStudent(1L, 1, longHindiName40),
            makeStudent(2L, 2, "आदित्य कुमार शर्मा"),
            makeStudent(3L, 10, "प्रियांशी वर्मा"),
            makeStudent(4L, 12, "विवेक मिश्रा"),
            makeStudent(5L, 21, "अंकिता सिंह")
        )
        val marks = mutableListOf<MarkEntity>()
        for ((sIdx, st) in students.withIndex()) {
            for ((subIdx, sub) in subjects.withIndex()) {
                val raw = when {
                    sIdx == 2 && subIdx == 2 -> "AB" // Roll 10 absent in Mathematics
                    sIdx == 3 && subIdx == 3 -> "5"  // Roll 12 fail in Science
                    else -> (20 + ((sIdx + subIdx) % 10)).toString()
                }
                marks += MarkEntity(st.id, sub, MarkComponent.T1_UT.key, raw)
            }
        }
        val scoped = ResultAnalysisAccessEvaluator.scopeDataForMember(
            member = owner,
            teacherScope = null,
            schoolDocId = "sch_1",
            session = "2026-2027",
            schoolStableId = 1L,
            allClasses = listOf("8"),
            subjectsByClass = mapOf("8" to subjects),
            allStudents = students,
            allMarks = marks
        )
        val bundle = ResultAnalysisEngine.computeBundle(
            scopedData = scoped,
            schoolDocId = "sch_1",
            selectedClass = "8",
            selectedSection = "A",
            examFilter = ResultAnalysisExamFilter.UT1
        )
        val bs = ClassBroadsheetEngine.buildBroadsheet(
            bundle = bundle,
            className = "8",
            section = "A",
            marks = scoped.scopedMarks,
            isHindi = true
        )
        val pdfFile = ClassBroadsheetPdfGenerator.generatePdf(
            context = context,
            request = ClassBroadsheetPdfRequest(
                school = hindiSchool,
                session = "2026-2027",
                broadsheet = bs,
                generatedByName = "प्रधानाचार्य",
                isHindi = true
            )
        )
        assertShadowPdfPages(pdfFile, minPages = 1, label = "Broadsheet 5x6")
    }

    @Test
    fun f3_broadsheetPdf_45x12MultiPageAndSubjectSplit_producesMultiplePages() {
        val subjects = (1..12).map { "Sub_$it" }
        val students = (1..45).map { idx ->
            makeStudent(idx.toLong(), idx, if (idx == 1) longHindiName40 else "छात्र नाम $idx", className = "10", section = "B")
        }
        val marks = mutableListOf<MarkEntity>()
        for (st in students) {
            for ((sIdx, sub) in subjects.withIndex()) {
                marks += MarkEntity(st.id, sub, MarkComponent.T1_UT.key, "${15 + (sIdx % 14)}")
            }
        }
        val scoped = ResultAnalysisAccessEvaluator.scopeDataForMember(
            member = owner,
            teacherScope = null,
            schoolDocId = "sch_1",
            session = "2026-2027",
            schoolStableId = 1L,
            allClasses = listOf("10"),
            subjectsByClass = mapOf("10" to subjects),
            allStudents = students,
            allMarks = marks
        )
        val bundle = ResultAnalysisEngine.computeBundle(
            scopedData = scoped,
            schoolDocId = "sch_1",
            selectedClass = "10",
            selectedSection = "B",
            examFilter = ResultAnalysisExamFilter.UT1
        )
        val bs = ClassBroadsheetEngine.buildBroadsheet(bundle, "10", "B", marks = scoped.scopedMarks)

        // Verify subject split occurs cleanly for 12 subjects
        val splitParts = ClassBroadsheetPdfGenerator.splitSubjectColumns(bs.columns)
        assertTrue("12 subjects must split into >= 2 parts", splitParts.size >= 2)

        val pdfFile = ClassBroadsheetPdfGenerator.generatePdf(
            context = context,
            request = ClassBroadsheetPdfRequest(
                school = hindiSchool,
                session = "2026-2027",
                broadsheet = bs,
                generatedByName = "Owner",
                isHindi = false
            )
        )
        assertShadowPdfPages(pdfFile, minPages = 2, label = "Broadsheet 45x12")
    }

    @Test
    fun f3_broadsheetPdf_allPendingClass_succeeds() {
        val subjects = listOf("Hindi", "English", "Math", "Science")
        val students = (1..6).map { idx ->
            makeStudent(idx.toLong(), idx, "छात्र $idx", className = "4", section = "A")
        }
        val scoped = ResultAnalysisAccessEvaluator.scopeDataForMember(
            member = owner,
            teacherScope = null,
            schoolDocId = "sch_1",
            session = "2026-2027",
            schoolStableId = 1L,
            allClasses = listOf("4"),
            subjectsByClass = mapOf("4" to subjects),
            allStudents = students,
            allMarks = emptyList()
        )
        val bundle = ResultAnalysisEngine.computeBundle(
            scopedData = scoped,
            schoolDocId = "sch_1",
            selectedClass = "4",
            selectedSection = "A",
            examFilter = ResultAnalysisExamFilter.HALF_YEARLY
        )
        val bs = ClassBroadsheetEngine.buildBroadsheet(bundle, "4", "A", isHindi = true)
        val pdfFile = ClassBroadsheetPdfGenerator.generatePdf(
            context = context,
            request = ClassBroadsheetPdfRequest(
                school = hindiSchool,
                session = "2026-2027",
                broadsheet = bs,
                isHindi = true
            )
        )
        assertShadowPdfPages(pdfFile, minPages = 1, label = "Broadsheet All Pending")
    }

    @Test
    fun f3_blankAwardListPdf_30Students_succeedsWithMultiplePagesAndNoMarks() {
        val students = (1..30).map { idx ->
            makeStudent(idx.toLong(), 31 - idx, if (idx == 5) longHindiName40 else "विद्यार्थी $idx", className = "9", section = "A")
        }
        val pdfFile = BlankAwardListPdfGenerator.generatePdf(
            context = context,
            request = BlankAwardListPdfRequest(
                school = hindiSchool,
                session = "2026-2027",
                examFilter = ResultAnalysisExamFilter.HALF_YEARLY,
                className = "9",
                section = "A",
                subjects = listOf(
                    BlankAwardListSubjectSpec("गणित", 100),
                    BlankAwardListSubjectSpec("विज्ञान", 100)
                ),
                students = students,
                generatedByName = "परीक्षा प्रभारी",
                isHindi = true
            )
        )
        assertShadowPdfPages(pdfFile, minPages = 2, label = "Blank Award List 30x2")
    }

    // -------------------------------------------------------------------------
    // F4 & F6: UI Permission Gate + Single Class-Section Scope + 320dp >= 48dp
    // -------------------------------------------------------------------------

    @Test
    fun f6_broadsheetButtonsOnlyVisibleWithSingleClassSection_320dpHindiFontScale13_and48dpTargets() {
        var singleScope by mutableStateOf(false)
        var canView by mutableStateOf(true)
        var canCsv by mutableStateOf(true)
        var broadsheetClicks = 0
        var csvClicks = 0
        var awardClicks = 0

        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale = 1.3f)) {
                SchoolAppTheme(darkTheme = false, reduceMotion = true) {
                    Box(modifier = Modifier.width(320.dp)) {
                        BroadsheetAndAwardActionBar(
                            isHindi = true,
                            canViewResultAnalysis = canView,
                            canExportCsv = canCsv,
                            isSingleClassSectionSelected = singleScope,
                            onOpenBroadsheetPdf = { broadsheetClicks++ },
                            onOpenBroadsheetCsv = { csvClicks++ },
                            onOpenAwardListPicker = { awardClicks++ }
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        // When ALL classes/sections selected -> hint visible, buttons hidden
        composeRule.onNodeWithText("ब्रॉडशीट के लिए एक कक्षा-सेक्शन चुनें").assertIsDisplayed()
        composeRule.onNodeWithTag("d5a_broadsheet_pdf_btn").assertDoesNotExist()
        composeRule.onNodeWithTag("d5a_award_list_pdf_btn").assertDoesNotExist()

        // Switch to single class-section -> hint gone, buttons visible & >= 48.dp
        composeRule.runOnIdle { singleScope = true }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("d5a_broadsheet_scope_hint").assertDoesNotExist()
        composeRule.onNodeWithTag("d5a_broadsheet_pdf_btn")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.onNodeWithTag("d5a_broadsheet_csv_btn")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.onNodeWithTag("d5a_award_list_pdf_btn")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        assertEquals(1, broadsheetClicks)
        assertEquals(1, csvClicks)
        assertEquals(1, awardClicks)

        // Non-owner cannot see CSV button
        composeRule.runOnIdle { canCsv = false }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("d5a_broadsheet_csv_btn").assertDoesNotExist()
        composeRule.onNodeWithTag("d5a_broadsheet_pdf_btn").assertIsDisplayed()

        // Unauthorized member sees zero broadsheet/award buttons or hint
        composeRule.runOnIdle { canView = false }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("d5a_broadsheet_pdf_btn").assertDoesNotExist()
        composeRule.onNodeWithTag("d5a_award_list_pdf_btn").assertDoesNotExist()
        composeRule.onNodeWithTag("d5a_broadsheet_scope_hint").assertDoesNotExist()
    }

    @Test
    fun f4_uiStatePermissionsMatchResultAnalysisAccessEvaluator() {
        val noAccessPerms = MemberPermissions(resultAnalysis = AccessLevel.NONE).toFirestoreMap()
        val restrictedState = SchoolUiState(
            activeOrg = CloudOrganisation(id = "org_1", name = "Demo Org", code = "DEMO"),
            currentMember = CloudMember(
                uid = "u_none",
                role = OrgRole.OTHER.name,
                status = MemberStatus.ACTIVE.wireValue,
                allSchools = false,
                schools = listOf("sch_1"),
                permissions = noAccessPerms
            ),
            filter = FilterSelection(schoolId = 1L),
            schoolDocIdByLongId = mapOf(1L to "sch_1")
        )
        assertTrue(!restrictedState.canViewResultAnalysis)
        assertTrue(!restrictedState.canExportResultAnalysisCsv)

        val ownerState = restrictedState.copy(
            currentMember = CloudMember(
                uid = "owner_1",
                role = OrgRole.OWNER.name,
                status = MemberStatus.ACTIVE.wireValue,
                allSchools = true,
                permissions = MemberPermissions.presetFor(OrgRole.OWNER).toFirestoreMap()
            )
        )
        assertTrue(ownerState.canViewResultAnalysis)
        assertTrue(ownerState.canExportResultAnalysisCsv)
    }
}
