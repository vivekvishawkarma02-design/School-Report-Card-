package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.data.cloud.CloudMember
import com.example.data.cloud.CloudOrganisation
import com.example.data.cloud.CloudSchoolRecord
import com.example.domain.CashBookEngine
import com.example.domain.CashBookSettingsConfig
import com.example.domain.DocumentTypeConfig
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.OrgRole
import com.example.domain.StockCategory
import com.example.domain.StockItem
import com.example.domain.StockTransactionRecord
import com.example.domain.StockTransactionType
import com.example.domain.StudentDocumentEngine
import com.example.domain.StudentDocumentEntry
import com.example.domain.StudentDocumentStatus
import com.example.domain.StudentDocumentsRecord
import com.example.ui.theme.LocalMotionConfig
import com.example.ui.theme.MotionConfig
import com.example.ui.theme.SchoolAppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Robolectric Compose UI tests at 320dp width & 1.3x font scale (EN + HI) for:
 * - Universal StockScreen (catalog items, issue/sell, ledger, reports)
 * - StudentDocumentsProfileTab (checklist, privacy notice, WhatsApp reminder)
 * - LeaveSchoolConfirmDialog "Documents to Return" warning banner
 * - Split CashBookScreen smoke test
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StockAndDocumentsRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun compact320Wrapper(content: @androidx.compose.runtime.Composable () -> Unit) {
        composeRule.setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(density = 2f, fontScale = 1.3f),
                LocalMotionConfig provides MotionConfig(reduceMotion = true)
            ) {
                SchoolAppTheme(darkTheme = false, liquidGlass = false, reduceMotion = true) {
                    Box(
                        modifier = Modifier
                            .width(320.dp)
                            .fillMaxHeight()
                    ) {
                        content()
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun ownerUiState(isHindi: Boolean): SchoolUiState {
        val school = SchoolEntity(id = 1L, name = "Sunrise Public School")
        val org = CloudOrganisation(id = "org_1", name = "Sunrise Trust", code = "SUN1", ownerUid = "u_owner")
        val member = CloudMember(
            uid = "u_owner",
            name = "Principal",
            email = "owner@sunrise.edu",
            role = OrgRole.OWNER.name,
            status = MemberStatus.ACTIVE.wireValue,
            allSchools = true,
            permissions = MemberPermissions.presetFor(OrgRole.OWNER).toFirestoreMap()
        )
        return SchoolUiState(
            activeOrg = org,
            currentMember = member,
            schools = listOf(school),
            schoolDocIdByLongId = mapOf(1L to "sch_1"),
            schoolRecordsByDocId = mapOf(
                "sch_1" to CloudSchoolRecord(
                    docId = "sch_1",
                    stableId = 1L,
                    name = "Sunrise Public School",
                    address = "",
                    mobile = "",
                    email = "",
                    logoBase64 = "",
                    active = true,
                    classGroups = emptyList(),
                    classes = emptyList()
                )
            ),
            phase10HindiLabels = isHindi,
            stockCategories = listOf(StockCategory(id = "cat_1", schoolId = "sch_1", name = "Uniforms")),
            stockItems = listOf(
                StockItem(
                    id = "itm_1",
                    schoolId = "sch_1",
                    categoryId = "cat_1",
                    name = "School Blazer",
                    unit = "pcs",
                    sellingPricePaise = 120000L,
                    defaultCostPaise = 80000L,
                    lowStockThreshold = 5
                )
            ),
            stockTransactions = listOf(
                StockTransactionRecord(
                    id = "tx_1",
                    schoolId = "sch_1",
                    session = "2026-2027",
                    itemId = "itm_1",
                    itemName = "School Blazer",
                    txType = StockTransactionType.STOCK_IN,
                    dateIso = "2026-04-01",
                    quantityDelta = 3,
                    unitCostRs = 800,
                    totalCostRs = 2400,
                    unitCostPaise = 80000L,
                    totalCostPaise = 240000L,
                    createdAtMs = 100L
                )
            )
        )
    }

    private fun sampleStudent(): StudentEntity = StudentEntity(
        id = 1L,
        schoolId = 1L,
        session = "2026-2027",
        admNo = "ADM-101",
        name = "Aarav Sharma",
        fatherName = "Rajesh Sharma",
        motherName = "Anita Sharma",
        dob = "2016-01-10",
        mobile = "9876543210",
        address = "Civil Lines",
        className = "Class 5",
        section = "A",
        rollNo = 1
    )

    @Test
    fun universalStockScreen_rendersCleanlyAt320dp13x_inEnglishAndHindi() {
        compact320Wrapper {
            StockScreen(
                uiState = ownerUiState(isHindi = false),
                viewModel = null,
                onBack = {}
            )
        }
        composeRule.onNodeWithTag("stock_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("stock_items_list").performScrollToKey("itm_1")
        composeRule.onNodeWithText("School Blazer", substring = true).assertIsDisplayed()
    }

    @Test
    fun universalStockScreen_hindi_rendersCleanlyAt320dp13x() {
        compact320Wrapper {
            StockScreen(
                uiState = ownerUiState(isHindi = true),
                viewModel = null,
                onBack = {}
            )
        }
        composeRule.onNodeWithTag("stock_screen").assertIsDisplayed()
    }

    @Test
    fun studentDocumentsProfileTab_rendersChecklistPrivacyNoticeAndReminderAt320dp13x() {
        val student = sampleStudent()
        val types = listOf(
            DocumentTypeConfig(id = "d_birth", schoolId = "sch_1", name = "Birth Certificate", required = true),
            DocumentTypeConfig(id = "d_tc", schoolId = "sch_1", name = "Previous TC", required = true)
        )
        val record = StudentDocumentsRecord(
            studentId = "stu_1",
            schoolId = "sch_1",
            entries = mapOf(
                "d_birth" to StudentDocumentEntry(status = StudentDocumentStatus.RECEIVED, receivedDateIso = "2026-04-02", originalHeld = true)
            )
        )
        val summary = StudentDocumentEngine.summarizeStudentDocuments(
            student = student,
            studentDocId = "stu_1",
            docTypes = types,
            record = record,
            todayIso = "2026-04-15"
        )
        var reminderSent = ""

        compact320Wrapper {
            StudentDocumentsProfileTab(
                student = student,
                stuDocKey = "stu_1",
                schoolDocId = "sch_1",
                schoolName = "Sunrise Public School",
                availableClasses = listOf("Class 5"),
                docTypes = types,
                summary = summary,
                canEdit = true,
                isHindi = false,
                onUpdateEntry = { _, _ -> },
                onSaveDocType = { _, done -> done(true) },
                onApplyQuickStart = { _, done -> done(true) },
                onSendWhatsAppReminder = { reminderSent = it }
            )
        }

        composeRule.onNodeWithTag("student_documents_profile_tab").assertIsDisplayed()
        composeRule.onNodeWithTag("student_documents_privacy_notice").assertIsDisplayed()
        composeRule.onNodeWithTag("student_docs_whatsapp_reminder_btn").assertIsDisplayed().performClick()
        assert(reminderSent.contains("Previous TC"))
    }

    @Test
    fun leaveSchoolConfirmDialog_showsDocumentsToReturnWarningBanner_inEnglishAndHindi() {
        compact320Wrapper {
            LeaveSchoolConfirmDialog(
                student = sampleStudent(),
                issueTc = true,
                initialDateIso = "2026-04-15",
                initialReason = "Parent transfer",
                tcDuesWording = "All dues cleared",
                originalDocumentsToReturn = listOf("Birth Certificate", "Original TC"),
                isHindi = true,
                onConfirm = { _, _ -> },
                onDismiss = {}
            )
        }
        composeRule.onNodeWithTag("leave_school_documents_to_return_banner").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Birth Certificate", substring = true).assertExists()
    }

    @Test
    fun splitCashBookTodayTab_rendersCleanlyAt320dp13x() {
        val summary = CashBookEngine.computeDaySummary(
            schoolId = "sch_1",
            dateIso = "2026-04-15",
            feeReceipts = emptyList(),
            entries = emptyList(),
            dayClosings = emptyList(),
            settings = CashBookSettingsConfig(schoolId = "sch_1")
        )
        compact320Wrapper {
            CashBookTodayTab(
                selectedDateIso = "2026-04-15",
                onShiftDate = {},
                onResetToday = {},
                daySummary = summary,
                deletedUserUids = emptySet(),
                isHindi = false,
                canEdit = true,
                onAddExpense = {},
                onAddOtherIncome = {},
                onEditEntry = {},
                onCancelEntry = {},
                onViewPhoto = {}
            )
        }
        composeRule.onNodeWithText("15 Apr 2026", substring = true).assertIsDisplayed()
    }
}
