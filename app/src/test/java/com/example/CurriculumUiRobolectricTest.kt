package com.example

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import com.example.data.SchoolEntity
import com.example.domain.ChapterStatus
import com.example.domain.CurriculumChapter
import com.example.domain.CurriculumPlanRecord
import com.example.domain.CurriculumProgressEngine
import com.example.domain.CurriculumThresholdSettings
import com.example.domain.TeacherProfile
import com.example.ui.CurriculumDashboardContent
import com.example.ui.CurriculumTeacherContent
import com.example.ui.TeacherCurriculumReminderHomeCard
import com.example.ui.theme.SchoolAppTheme
import com.example.util.CurriculumPdfExporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w320dp-h720dp-xhdpi")
class CurriculumUiRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun samplePlan(): CurriculumPlanRecord = CurriculumPlanRecord(
        id = "sch_1__2026-27__class_6__math",
        schoolId = "sch_1",
        session = "2026-27",
        className = "6",
        subjectName = "Mathematics",
        chapters = listOf(
            CurriculumChapter(
                id = "c1",
                order = 1,
                title = "Whole Numbers",
                topics = listOf("Place value", "Properties"),
                plannedStartDate = "2026-04-01",
                plannedEndDate = "2026-04-10",
                plannedPeriods = 8,
                status = ChapterStatus.COMPLETED,
                actualCompletedDate = "2026-04-09"
            ),
            CurriculumChapter(
                id = "c2",
                order = 2,
                title = "Fractions & Decimals",
                plannedStartDate = "2026-04-11",
                plannedEndDate = "2026-04-20",
                plannedPeriods = 10,
                status = ChapterStatus.IN_PROGRESS
            ),
            CurriculumChapter(
                id = "c3",
                order = 3,
                title = "Basic Geometry",
                plannedStartDate = "2026-04-21",
                plannedEndDate = "2026-04-27",
                plannedPeriods = 6,
                status = ChapterStatus.NOT_STARTED
            )
        )
    )

    @Test
    fun teacherEmptyStateAndLoadedAssignedSubjectsRenderAt320dpAnd130FontScale() {
        var openedPlanId: String? = null
        val plan = samplePlan()
        val progress = CurriculumProgressEngine.evaluatePlan(plan, todayIso = "2026-04-22")
        val reminders = CurriculumProgressEngine.computeTeacherReminders(listOf(plan), todayIso = "2026-04-22")

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(baseDensity.density, fontScale = 1.3f)) {
                SchoolAppTheme {
                    CurriculumTeacherContent(
                        planProgressList = listOf(progress),
                        reminders = reminders,
                        isHindi = false,
                        onOpenPlan = { openedPlanId = it.id },
                        onQuickTapChapter = { _, _ -> },
                        onSharePdf = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("curriculum_teacher_reminders_box").assertIsDisplayed()
        composeRule.onNodeWithText("Class 6 • Mathematics").assertIsDisplayed()
        composeRule.onNodeWithText("Open All Chapters").performClick()
        assertEquals(plan.id, openedPlanId)
    }

    @Test
    fun teacherEmptyStateRendersCalmMessage() {
        composeRule.setContent {
            SchoolAppTheme {
                CurriculumTeacherContent(
                    planProgressList = emptyList(),
                    reminders = com.example.domain.TeacherCurriculumReminders(),
                    isHindi = false,
                    onOpenPlan = {},
                    onQuickTapChapter = { _, _ -> },
                    onSharePdf = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("curriculum_teacher_empty_state").assertIsDisplayed()
        composeRule.onNodeWithText("No Syllabus Plans Assigned Yet").assertIsDisplayed()
    }

    @Test
    fun principalDashboardRendersKpiMostBehindAndFiltersAt320dp130FontScale() {
        val plan = samplePlan()
        val summary = CurriculumProgressEngine.buildDashboardSummary(
            plans = listOf(plan),
            schoolId = "sch_1",
            session = "2026-27",
            todayIso = "2026-04-25",
            teachers = listOf(TeacherProfile(id = "t1", name = "Priya Sharma", schoolIds = listOf("sch_1")))
        )
        var clickedThresholds = false

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(baseDensity.density, fontScale = 1.3f)) {
                SchoolAppTheme {
                    CurriculumDashboardContent(
                        summary = summary,
                        thresholds = CurriculumThresholdSettings(schoolId = "sch_1"),
                        classFilterOptions = listOf("6", "7"),
                        teachers = listOf(TeacherProfile(id = "t1", name = "Priya Sharma", schoolIds = listOf("sch_1"))),
                        selectedClassFilter = null,
                        selectedTeacherFilterId = null,
                        canManage = true,
                        isHindi = false,
                        onSelectClassFilter = {},
                        onSelectTeacherFilter = {},
                        onOpenPlan = {},
                        onOpenThresholds = { clickedThresholds = true },
                        onOpenCreatePlan = {},
                        onOpenCsvImport = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("curriculum_kpi_card").assertIsDisplayed()
        composeRule.onNodeWithTag("curriculum_most_behind_card").assertIsDisplayed()
        composeRule.onNodeWithTag("curriculum_thresholds_btn").performClick()
        assertTrue(clickedThresholds)
    }

    @Test
    fun teacherHomeReminderCardShowsCountsAndNavigates() {
        val plan = samplePlan()
        val reminders = CurriculumProgressEngine.computeTeacherReminders(listOf(plan), todayIso = "2026-04-22")
        var opened = false

        composeRule.setContent {
            SchoolAppTheme {
                TeacherCurriculumReminderHomeCard(
                    reminders = reminders,
                    isHindi = false,
                    onOpenCurriculum = { opened = true }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_teacher_curriculum_reminder_card").assertIsDisplayed()
        composeRule.onNodeWithTag("home_teacher_curriculum_open_btn").performClick()
        assertTrue(opened)
    }

    @Test
    fun curriculumPdfExporterCreatesValidA4RenderAndFilename() {
        val school = SchoolEntity(id = 1L, name = "Sunrise Public School")
        val plan = samplePlan()
        val progress = CurriculumProgressEngine.evaluatePlan(plan, todayIso = "2026-04-22")

        val fileName = CurriculumPdfExporter.buildFileName(school, plan)
        assertTrue("Filename must end with .pdf: $fileName", fileName.endsWith(".pdf"))
        assertTrue("Filename should identify syllabus export: $fileName", fileName.contains("_Syllabus_"))

        val bmp = CurriculumPdfExporter.renderPage1PreviewBitmap(
            school = school,
            plan = plan,
            progress = progress,
            todayIso = "2026-04-22"
        )
        assertEquals(CurriculumPdfExporter.PAGE_W, bmp.width)
        assertEquals(CurriculumPdfExporter.PAGE_H, bmp.height)
        var nonWhite = 0
        for (y in 0 until bmp.height step 4) {
            for (x in 0 until bmp.width step 4) {
                if (bmp.getPixel(x, y) != android.graphics.Color.WHITE) nonWhite++
            }
        }
        bmp.recycle()
        assertTrue("Rendered syllabus page should contain visible ink ($nonWhite px)", nonWhite > 200)
    }
}
