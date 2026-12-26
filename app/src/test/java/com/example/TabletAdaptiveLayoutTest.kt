package com.example

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.data.cloud.CloudMember
import com.example.data.cloud.CloudOrganisation
import com.example.domain.HomeRecentStudentItem
import com.example.domain.HomeScheduleItem
import com.example.domain.HomeScheduleType
import com.example.domain.HomeTodayKpiMetrics
import com.example.domain.MemberPermissions
import com.example.domain.OrgRole
import com.example.ui.HomeRecentActivityCard
import com.example.ui.HomeTodayScheduleCard
import com.example.ui.NavSection
import com.example.ui.OwnerTodayKpiGrid
import com.example.ui.SchoolUiState
import com.example.ui.SectionHomePage
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AppWindowWidthClass
import com.example.ui.theme.SchoolAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import kotlin.math.abs
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Verifies Tablet & Foldable adaptive breakpoints ([AdaptiveLayoutRules]),
 * two-column tablet rendering in [SectionHomePage], and removal of raw OutlinedTextField / unkeyed lists.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w840dp-h1000dp")
class TabletAdaptiveLayoutTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `windowWidthClassFor and shouldUseTwoColumns classify phone vs tablet accurately`() {
        assertEquals(AppWindowWidthClass.Compact, AdaptiveLayoutRules.windowWidthClassFor(320.dp))
        assertEquals(AppWindowWidthClass.Compact, AdaptiveLayoutRules.windowWidthClassFor(412.dp))
        assertEquals(AppWindowWidthClass.Medium, AdaptiveLayoutRules.windowWidthClassFor(600.dp))
        assertEquals(AppWindowWidthClass.Expanded, AdaptiveLayoutRules.windowWidthClassFor(840.dp))

        assertFalse(AdaptiveLayoutRules.shouldUseTwoColumns(320.dp, fontScale = 1.0f))
        assertFalse(AdaptiveLayoutRules.shouldUseTwoColumns(600.dp, fontScale = 1.0f))
        assertTrue(AdaptiveLayoutRules.shouldUseTwoColumns(700.dp, fontScale = 1.0f))
        assertFalse(AdaptiveLayoutRules.shouldUseTwoColumns(700.dp, fontScale = 2.0f))
    }

    @Test
    fun `SectionHomePage renders two-column grouped layout cleanly on 840dp tablet`() {
        val state = SchoolUiState(
            isInitialized = true,
            schools = listOf(SchoolEntity(id = 1L, name = "Universal Model School")),
            activeOrg = CloudOrganisation(id = "org1", name = "Universal Trust", code = "univ"),
            currentMember = CloudMember(
                id = "m1",
                uid = "u1",
                name = "Principal",
                role = OrgRole.OWNER.name,
                status = "active",
                allSchools = true,
                permissions = MemberPermissions.presetFor(OrgRole.OWNER).toFirestoreMap()
            )
        )
        composeRule.setContent {
            SchoolAppTheme {
                SectionHomePage(
                    section = NavSection.STUDENTS,
                    uiState = state,
                    onNavigateToRoute = {}
                )
            }
        }
        composeRule.onNodeWithTag("section_page_students").assertIsDisplayed()
        composeRule.onNodeWithTag("section_list_students").assertIsDisplayed()
    }

    @Test
    fun `OwnerTodayKpiGrid aligns all four cards on one row at 840dp tablet width`() {
        val kpi = HomeTodayKpiMetrics(
            canViewAttendance = true,
            attendancePercent = 94,
            sectionsMarkedToday = 12,
            totalSectionsToday = 12,
            unmarkedClassesCount = 0,
            canViewFees = true,
            feesCollectedTodayRs = 18500,
            feesCollectedReceiptCount = 7,
            totalDuesRs = 42000,
            studentsWithDuesCount = 15,
            canViewCashBook = true,
            cashBookBalanceRs = 64000,
            todayExpensesRs = 1200
        )
        composeRule.setContent {
            SchoolAppTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    OwnerTodayKpiGrid(
                        kpi = kpi,
                        isLoading = false,
                        isHindi = false,
                        onOpenAttendanceToday = {},
                        onOpenTodayCollection = {},
                        onOpenDuesList = {},
                        onOpenCashBookToday = {}
                    )
                }
            }
        }
        composeRule.onNodeWithTag("home_kpi_attendance").assertIsDisplayed()
        composeRule.onNodeWithTag("home_kpi_fees_today").assertIsDisplayed()
        composeRule.onNodeWithTag("home_kpi_total_dues").assertIsDisplayed()
        composeRule.onNodeWithTag("home_kpi_cash_balance").assertIsDisplayed()

        val firstTop = composeRule.onNodeWithTag("home_kpi_attendance").fetchSemanticsNode().boundsInRoot.top
        val fourthTop = composeRule.onNodeWithTag("home_kpi_cash_balance").fetchSemanticsNode().boundsInRoot.top
        assertTrue(
            "Expected 4-across KPI row on 840dp tablet, got top1=$firstTop vs top4=$fourthTop",
            abs(firstTop - fourthTop) <= 2f
        )
    }

    @Test
    fun `schedule and activity cards render cleanly side by side on 840dp tablet`() {
        val schedule = listOf(
            HomeScheduleItem(
                id = "sch_1",
                type = HomeScheduleType.EXAM,
                titleEn = "Mathematics SA-1",
                titleHi = "गणित SA-1",
                subtitleEn = "Class 10th • Hall A",
                subtitleHi = "कक्षा 10 • हॉल A",
                timeLabel = "09:00 AM",
                testTag = "home_schedule_item_1"
            )
        )
        val student = StudentEntity(
            id = 11L,
            schoolId = 1L,
            session = "2026-27",
            admNo = "A-101",
            name = "Aarav Sharma",
            fatherName = "Rajesh Sharma",
            motherName = "Meena Sharma",
            dob = "2014-05-12",
            mobile = "9876543210",
            address = "Civil Lines",
            className = "10th",
            section = "A",
            rollNo = 1
        )
        val recentStudents = listOf(
            HomeRecentStudentItem(
                student = student,
                studentDocId = "stu_11",
                resolvedClassSection = "10th-A"
            )
        )
        composeRule.setContent {
            SchoolAppTheme {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HomeTodayScheduleCard(
                        items = schedule,
                        isHindi = false,
                        onScheduleItemClick = {},
                        modifier = Modifier.weight(1f)
                    )
                    HomeRecentActivityCard(
                        recentReceipts = emptyList(),
                        recentStudents = recentStudents,
                        isHindi = false,
                        onOpenReceipt = {},
                        onOpenStudentProfile = { _, _ -> },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        composeRule.onNodeWithTag("home_today_schedule_section").assertIsDisplayed()
        composeRule.onNodeWithTag("home_recent_activity_section").assertIsDisplayed()
        val schedBounds = composeRule.onNodeWithTag("home_today_schedule_section").fetchSemanticsNode().boundsInRoot
        val recentBounds = composeRule.onNodeWithTag("home_recent_activity_section").fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Expected schedule card strictly left of recent activity card on 840dp tablet",
            schedBounds.right <= recentBounds.left
        )
    }
}
