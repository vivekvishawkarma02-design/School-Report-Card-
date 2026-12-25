package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.data.cloud.CloudMember
import com.example.data.cloud.CloudOrganisation
import com.example.data.cloud.ParentAdoptionFlagValues
import com.example.data.cloud.ParentAdoptionFlags
import com.example.data.cloud.PromotionContinuityFlagValues
import com.example.data.cloud.PromotionContinuityFlags
import com.example.domain.ChildParentLinkState
import com.example.domain.MemberAccessProfile
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.OrgRole
import com.example.domain.ParentAdoptionHubPlanner
import com.example.domain.ParentAdoptionLinkStatus
import com.example.domain.ParentLinkCodeRecord
import com.example.ui.NavSection
import com.example.ui.SchoolUiState
import com.example.ui.SectionHomePage
import com.example.ui.theme.SchoolAppTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ParentAdoptionHubTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val nowMs = 1_700_000_000_000L

    private fun ownerProfile() = MemberAccessProfile(
        uid = "owner_1",
        role = OrgRole.OWNER,
        status = MemberStatus.ACTIVE,
        allSchools = true,
        allowedSchoolIds = emptyList(),
        permissions = MemberPermissions.presetFor(OrgRole.OWNER)
    )

    private fun unauthorizedProfile() = MemberAccessProfile(
        uid = "driver_1",
        role = OrgRole.DRIVER,
        status = MemberStatus.ACTIVE,
        allSchools = false,
        allowedSchoolIds = listOf("sch_1"),
        permissions = MemberPermissions.presetFor(OrgRole.DRIVER)
    )

    private fun student(
        id: Long,
        name: String,
        className: String,
        section: String = "A",
        session: String = "2026-27"
    ) = StudentEntity(
        id = id,
        schoolId = 1L,
        session = session,
        admNo = "ADM-$id",
        name = name,
        fatherName = "Parent $id",
        motherName = "Mother $id",
        dob = "2016-01-01",
        mobile = "900000000$id",
        address = "Demo Lane",
        className = className,
        section = section,
        rollNo = id.toInt()
    )

    private fun linkedState(childKey: String, guardianCount: Int = 1) = ChildParentLinkState(
        childKey = childKey,
        guardianUids = (1..guardianCount).map { "g_${childKey}_$it" },
        summaryExists = true
    )

    private fun unlinkedState(childKey: String, withUsableCode: Boolean = false) = ChildParentLinkState(
        childKey = childKey,
        guardianUids = emptyList(),
        summaryExists = true,
        activeCodes = if (withUsableCode) {
            listOf(
                ParentLinkCodeRecord(
                    code = "ABCD2345",
                    orgId = "org_1",
                    schoolId = "sch_1",
                    childKey = childKey,
                    expiresAtMs = nowMs + 86_400_000L,
                    usesLeft = 2,
                    maxUses = 2,
                    revoked = false,
                    createdBy = "owner_1",
                    createdAtMs = nowMs - 1_000L
                )
            )
        } else {
            emptyList()
        }
    )

    @After
    fun tearDown() {
        ParentAdoptionFlags.resetForTest()
        PromotionContinuityFlags.resetForTest()
    }

    @Test
    fun computeSummary_zeroStudents_returnsZeroPercentAndEmptyBreakdown() {
        val summary = ParentAdoptionHubPlanner.computeSummary(
            allSchoolStudents = emptyList(),
            studentDocIdByLongId = emptyMap(),
            certificates = emptyList(),
            childLinkStatesByKey = emptyMap(),
            schoolDocId = "sch_1",
            activeSession = "2026-27",
            nowMs = nowMs
        )
        assertEquals(0, summary.totalStudents)
        assertEquals(0, summary.linkedCount)
        assertEquals(0, summary.unlinkedCount)
        assertEquals(0, summary.unverifiedCount)
        assertEquals(0, summary.unsyncedCount)
        assertEquals(0, summary.adoptionPercent)
        assertTrue(summary.byClassSection.isEmpty())
        assertTrue(summary.rows.isEmpty())
    }

    @Test
    fun computeSummary_allLinked_returns100Percent() {
        val students = listOf(student(1, "Aarav", "5"), student(2, "Diya", "5"))
        val docIds = mapOf(1L to "s1", 2L to "s2")
        val links = mapOf("s1" to linkedState("s1", 2), "s2" to linkedState("s2", 1))
        val summary = ParentAdoptionHubPlanner.computeSummary(
            allSchoolStudents = students,
            studentDocIdByLongId = docIds,
            certificates = emptyList(),
            childLinkStatesByKey = links,
            schoolDocId = "sch_1",
            activeSession = "2026-27",
            nowMs = nowMs
        )
        assertEquals(2, summary.totalStudents)
        assertEquals(2, summary.linkedCount)
        assertEquals(0, summary.unlinkedCount)
        assertEquals(100, summary.adoptionPercent)
        assertEquals(2, summary.rows.first { it.childKey == "s1" }.guardianCount)
    }

    @Test
    fun computeSummary_allUnlinked_returns0PercentAndFiltersCleanly() {
        val students = listOf(student(1, "Aarav", "5"), student(2, "Diya", "6", "B"))
        val docIds = mapOf(1L to "s1", 2L to "s2")
        val links = mapOf(
            "s1" to unlinkedState("s1", withUsableCode = true),
            "s2" to unlinkedState("s2", withUsableCode = false)
        )
        val summary = ParentAdoptionHubPlanner.computeSummary(
            allSchoolStudents = students,
            studentDocIdByLongId = docIds,
            certificates = emptyList(),
            childLinkStatesByKey = links,
            schoolDocId = "sch_1",
            activeSession = "2026-27",
            nowMs = nowMs
        )
        assertEquals(2, summary.totalStudents)
        assertEquals(0, summary.linkedCount)
        assertEquals(2, summary.unlinkedCount)
        assertEquals(0, summary.adoptionPercent)
        assertTrue(summary.rows.first { it.childKey == "s1" }.hasUsableCode)
        assertFalse(summary.rows.first { it.childKey == "s2" }.hasUsableCode)

        val filtered = ParentAdoptionHubPlanner.filterRows(summary.rows, onlyUnlinked = true, selectedClassSection = "6-B")
        assertEquals(1, filtered.size)
        assertEquals("s2", filtered.first().childKey)
    }

    @Test
    fun computeSummary_mixedStatuses_classBreakdownAndRoundingAreAccurate() {
        val students = listOf(
            student(1, "Aarav", "5", "A"),
            student(2, "Diya", "5", "A"),
            student(3, "Kabir", "5", "A"),
            student(4, "Meera", "6", "B"),
            student(5, "Rohan", "6", "B"),
            student(6, "OldSession", "6", "B", session = "2025-26")
        )
        val docIds = mapOf(1L to "s1", 2L to "s2", 3L to "s3", 4L to "s4", 6L to "s6")
        val links = mapOf(
            "s1" to linkedState("s1"),
            "s2" to linkedState("s2"),
            "s3" to unlinkedState("s3")
            // s4 intentionally absent -> UNVERIFIED; student 5 has no docId -> UNSYNCED
        )
        val summary = ParentAdoptionHubPlanner.computeSummary(
            allSchoolStudents = students,
            studentDocIdByLongId = docIds,
            certificates = emptyList(),
            childLinkStatesByKey = links,
            schoolDocId = "sch_1",
            activeSession = "2026-27",
            nowMs = nowMs
        )
        assertEquals(5, summary.totalStudents)
        assertEquals(2, summary.linkedCount)
        assertEquals(1, summary.unlinkedCount)
        assertEquals(1, summary.unverifiedCount)
        assertEquals(1, summary.unsyncedCount)
        assertEquals(40, summary.adoptionPercent)

        assertEquals(listOf("5-A", "6-B"), summary.byClassSection.map { it.classSection })
        val c5a = summary.byClassSection[0]
        assertEquals(3, c5a.totalStudents)
        assertEquals(2, c5a.linkedCount)
        assertEquals(1, c5a.unlinkedCount)
        assertEquals(67, c5a.adoptionPercent)

        val c6b = summary.byClassSection[1]
        assertEquals(2, c6b.totalStudents)
        assertEquals(0, c6b.linkedCount)
        assertEquals(1, c6b.unverifiedCount)
        assertEquals(1, c6b.unsyncedCount)
        assertEquals(0, c6b.adoptionPercent)

        assertEquals(listOf("s3"), ParentAdoptionHubPlanner.filterRows(summary.rows, onlyUnlinked = true).map { it.childKey })
        assertEquals(listOf("s4"), ParentAdoptionHubPlanner.selectKeysToVerify(summary.rows))
    }

    @Test
    fun shouldShowEntry_enforcesFlagAndExistingPermissionCheck() {
        assertFalse(ParentAdoptionHubPlanner.shouldShowEntry(false, ownerProfile(), "sch_1"))
        assertFalse(ParentAdoptionHubPlanner.shouldShowEntry(true, unauthorizedProfile(), "sch_1"))
        assertFalse(ParentAdoptionHubPlanner.shouldShowEntry(true, null, "sch_1"))
        assertTrue(ParentAdoptionHubPlanner.shouldShowEntry(true, ownerProfile(), "sch_1"))
    }

    @Test
    fun sectionHomePage_flagOff_hidesParentAdoptionHubEntry() {
        ParentAdoptionFlags.setForTest(ParentAdoptionFlagValues(hubEnabled = false))
        val uiState = SchoolUiState(
            isInitialized = true,
            schools = listOf(SchoolEntity(id = 1L, name = "Demo Public School")),
            activeOrg = CloudOrganisation(id = "org_1", name = "Demo Trust", code = "DEMO2026"),
            currentMember = CloudMember(
                id = "m1",
                uid = "owner_1",
                name = "Owner Name",
                role = OrgRole.OWNER.name,
                status = MemberStatus.ACTIVE.wireValue,
                allSchools = true,
                permissions = MemberPermissions.presetFor(OrgRole.OWNER).toFirestoreMap()
            )
        )
        composeRule.setContent {
            SchoolAppTheme(darkTheme = false, liquidGlass = false) {
                SectionHomePage(
                    section = NavSection.MANAGE,
                    uiState = uiState,
                    onNavigateToRoute = {}
                )
            }
        }
        assertEquals(
            0,
            composeRule.onAllNodesWithTag("manage_parent_adoption_hub_button").fetchSemanticsNodes().size
        )
    }

    @Test
    fun sectionHomePage_flagOn_opensHubDialogCleanlyAtFontScale2() {
        ParentAdoptionFlags.setForTest(ParentAdoptionFlagValues(hubEnabled = true))
        PromotionContinuityFlags.setForTest(PromotionContinuityFlagValues(inviteSlipsEnabled = false))
        val uiState = SchoolUiState(
            isInitialized = true,
            schools = listOf(SchoolEntity(id = 1L, name = "Demo Public School")),
            allStudents = listOf(student(1, "Aarav Sharma", "5", "A")),
            studentDocIdByLongId = mapOf(1L to "s1"),
            activeOrg = CloudOrganisation(id = "org_1", name = "Demo Trust", code = "DEMO2026"),
            currentMember = CloudMember(
                id = "m1",
                uid = "owner_1",
                name = "Owner Name",
                role = OrgRole.OWNER.name,
                status = MemberStatus.ACTIVE.wireValue,
                allSchools = true,
                permissions = MemberPermissions.presetFor(OrgRole.OWNER).toFirestoreMap()
            )
        )
        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale = 2.0f)) {
                SchoolAppTheme(darkTheme = false, liquidGlass = false) {
                    Box(modifier = Modifier.fillMaxSize().width(360.dp)) {
                        SectionHomePage(
                            section = NavSection.MANAGE,
                            uiState = uiState,
                            onNavigateToRoute = {}
                        )
                    }
                }
            }
        }
        composeRule.onNodeWithTag("section_list_manage")
            .performScrollToKey("manage_parent_adoption_hub")
        composeRule.onNodeWithTag("manage_parent_adoption_hub_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("parent_adoption_dialog_content").assertIsDisplayed()
        composeRule.onNodeWithTag("parent_adoption_kpi_total").assertIsDisplayed()
        composeRule.onNodeWithTag("parent_adoption_slips_disabled_note").performScrollTo().assertIsDisplayed()
        assertEquals(
            0,
            composeRule.onAllNodesWithTag("parent_adoption_open_slips_button").fetchSemanticsNodes().size
        )
    }

    @Test
    fun sectionHomePage_flagOn_driverRoleCannotSeeHubEntry() {
        ParentAdoptionFlags.setForTest(ParentAdoptionFlagValues(hubEnabled = true))
        val uiState = SchoolUiState(
            isInitialized = true,
            schools = listOf(SchoolEntity(id = 1L, name = "Demo Public School")),
            activeOrg = CloudOrganisation(id = "org_1", name = "Demo Trust", code = "DEMO2026"),
            currentMember = CloudMember(
                id = "m2",
                uid = "driver_1",
                name = "Driver Name",
                role = OrgRole.DRIVER.name,
                status = MemberStatus.ACTIVE.wireValue,
                allSchools = false,
                permissions = MemberPermissions.presetFor(OrgRole.DRIVER).toFirestoreMap()
            )
        )
        composeRule.setContent {
            SchoolAppTheme(darkTheme = false, liquidGlass = false) {
                SectionHomePage(
                    section = NavSection.MANAGE,
                    uiState = uiState,
                    onNavigateToRoute = {}
                )
            }
        }
        assertEquals(
            0,
            composeRule.onAllNodesWithTag("manage_parent_adoption_hub_button").fetchSemanticsNodes().size
        )
    }
}
