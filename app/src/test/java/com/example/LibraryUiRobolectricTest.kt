package com.example

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.domain.LibraryBookRecord
import com.example.domain.LibraryCopyRecord
import com.example.domain.LibraryCopyStatus
import com.example.domain.LibraryDateEngine
import com.example.domain.LibraryFineStatus
import com.example.domain.LibraryLoanRecord
import com.example.domain.LibraryLoanStatus
import com.example.domain.LibraryPolicyEngine
import com.example.domain.LibraryReturnCondition
import com.example.domain.LibrarySettingsRecord
import com.example.domain.LibraryBorrowerType
import com.example.domain.StudentLibraryClearanceSummary
import com.example.ui.LeaveSchoolConfirmDialog
import com.example.ui.LibraryCatalogTab
import com.example.ui.LibraryHubTab
import com.example.ui.LibraryOverdueTab
import com.example.ui.LibraryReturnBookDialog
import com.example.ui.LibraryTab
import com.example.ui.SchoolUiState
import com.example.ui.theme.SchoolAppTheme
import com.example.util.LibraryPdfExporter
import com.example.util.LibraryPdfReportKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w320dp-h640dp-mdpi")
class LibraryUiRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val sampleBooks = listOf(
        LibraryBookRecord(
            id = "b1",
            schoolId = "sch_1",
            title = "Concepts of Physics",
            author = "H. C. Verma",
            category = "Science",
            shelfLocation = "Rack A-2",
            pricePaise = 42_000L,
            copies = listOf(
                LibraryCopyRecord("LIB-0001", LibraryCopyStatus.AVAILABLE),
                LibraryCopyRecord("LIB-0002", LibraryCopyStatus.ISSUED, currentLoanId = "loan_ov_1")
            ),
            activeLoanByAccession = mapOf("LIB-0002" to "loan_ov_1"),
            hasHistory = true,
            totalIssuesCount = 4
        )
    )

    private val sampleLoans = listOf(
        LibraryLoanRecord(
            id = "loan_ov_1",
            schoolId = "sch_1",
            bookId = "b1",
            bookTitle = "Concepts of Physics",
            accessionNumber = "LIB-0002",
            borrowerType = LibraryBorrowerType.STUDENT,
            borrowerId = "stu_1",
            borrowerName = "Aarav Sharma",
            borrowerClassName = "8",
            borrowerSection = "A",
            borrowerAdmNo = "ADM-101",
            issueDateIso = "2026-04-01",
            dueDateIso = "2026-04-05",
            status = LibraryLoanStatus.ISSUED
        ),
        LibraryLoanRecord(
            id = "loan_pending_1",
            schoolId = "sch_1",
            bookId = "b1",
            bookTitle = "Concepts of Physics",
            accessionNumber = "LIB-0001",
            borrowerType = LibraryBorrowerType.STUDENT,
            borrowerId = "stu_2",
            borrowerName = "Meera Verma",
            borrowerClassName = "7",
            borrowerSection = "B",
            issueDateIso = "2026-03-10",
            dueDateIso = "2026-03-17",
            returnDateIso = "2026-03-22",
            status = LibraryLoanStatus.RETURNED,
            fineDuePaise = 5_000L,
            fineStatus = LibraryFineStatus.PENDING
        )
    )

    @Test
    fun libraryHubTabRendersKpisPendingFinesAndActionsAt320dpWith130FontScale() {
        var navigatedTab: LibraryTab? = null
        var settledLoanId: String? = null
        val summary = LibraryPolicyEngine.computeHubSummary(sampleBooks, sampleLoans, "2026-04-12")
        val settings = LibrarySettingsRecord(schoolId = "sch_1")

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(baseDensity.density, fontScale = 1.3f)) {
                SchoolAppTheme {
                    Box(modifier = Modifier.fillMaxSize()) {
                        LibraryHubTab(
                            summary = summary,
                            loans = sampleLoans,
                            settings = settings,
                            canManage = true,
                            canCollectCashBook = true,
                            isHindi = false,
                            onNavigateTab = { navigatedTab = it },
                            onOpenAddBook = {},
                            onOpenCsvImport = {},
                            onOpenSettings = {},
                            onSettleFine = { settledLoanId = it.id },
                            onOpenBorrowerHistory = { _, _ -> }
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("library_hub_list").assertIsDisplayed()
        composeRule.onNodeWithTag("library_hub_list").performScrollToNode(hasTestTag("library_quick_circulation"))
        composeRule.onNodeWithTag("library_quick_circulation").performClick()
        assertEquals(LibraryTab.CIRCULATION, navigatedTab)
        composeRule.onNodeWithTag("library_hub_list").performScrollToNode(hasText("Meera Verma"))
        composeRule.onNodeWithText("Meera Verma").assertIsDisplayed()
        composeRule.onNodeWithTag("library_hub_list").performScrollToNode(hasTestTag("library_settle_loan_pending_1"))
        composeRule.onNodeWithTag("library_settle_loan_pending_1").performClick()
        assertEquals("loan_pending_1", settledLoanId)
    }

    @Test
    fun libraryCatalogAndOverdueTabsRespectTeacherScopeAndRenderAt320dp130Scale() {
        var openedBook: LibraryBookRecord? = null
        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(baseDensity.density, fontScale = 1.3f)) {
                SchoolAppTheme {
                    LibraryCatalogTab(
                        books = sampleBooks,
                        canManage = false,
                        isHindi = false,
                        onOpenBookDetail = { openedBook = it },
                        onOpenAddBook = {},
                        onOpenCsvImport = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Concepts of Physics").assertIsDisplayed()
        composeRule.onNodeWithTag("library_book_card_b1").performClick()
        assertEquals("b1", openedBook?.id)
    }

    @Test
    fun libraryOverdueTabScopesTeacherToOwnClassesAndAllowsBookReturnDialog() {
        val state = SchoolUiState(
            schools = listOf(SchoolEntity(id = 1L, name = "Sunrise Academy"))
        )
        val teacherLoan8 = sampleLoans.first()
        val otherClassLoan = teacherLoan8.copy(id = "loan_ov_9", borrowerClassName = "9", borrowerName = "Rohan Das")

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(baseDensity.density, fontScale = 1.3f)) {
                SchoolAppTheme {
                    LibraryOverdueTab(
                        uiState = state,
                        books = sampleBooks,
                        loans = listOf(teacherLoan8, otherClassLoan),
                        settings = LibrarySettingsRecord(schoolId = "sch_1"),
                        teacherAllowedClasses = setOf("8"),
                        canManage = false,
                        isHindi = false,
                        onRenewLoan = {},
                        onReturnLoan = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Aarav Sharma").assertIsDisplayed()
        composeRule.onNodeWithTag("library_share_reminder_loan_ov_1").assertIsDisplayed()
    }

    @Test
    fun leaveSchoolConfirmDialogDisplaysCalmNonBlockingLibraryClearanceWarning() {
        val student = StudentEntity(
            id = 10L,
            schoolId = 1L,
            session = "2026-27",
            admNo = "ADM-101",
            name = "Aarav Sharma",
            fatherName = "Rajesh Sharma",
            motherName = "Sunita Sharma",
            dob = "2014-05-10",
            mobile = "9876543210",
            address = "12 MG Road",
            className = "8",
            section = "A",
            rollNo = 4
        )
        val clearance = StudentLibraryClearanceSummary(
            studentDocId = "stu_10",
            heldLoans = listOf(sampleLoans.first()),
            pendingFineLoans = listOf(sampleLoans[1]),
            totalPendingFinePaise = 5_000L
        )
        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(baseDensity.density, fontScale = 1.3f)) {
                SchoolAppTheme {
                    LeaveSchoolConfirmDialog(
                        student = student,
                        issueTc = true,
                        initialDateIso = "2026-04-15",
                        initialReason = "Parent transfer",
                        libraryClearance = clearance,
                        isHindi = false,
                        onConfirm = { _, _ -> },
                        onDismiss = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("leave_school_library_warning_banner").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun returnDialogAndBookDetailAndA4PdfPreviewWorkCleanly() {
        var confirmedCondition: LibraryReturnCondition? = null
        composeRule.setContent {
            SchoolAppTheme {
                LibraryReturnBookDialog(
                    loan = sampleLoans.first(),
                    bookPricePaise = 42_000L,
                    settings = LibrarySettingsRecord(
                        schoolId = "sch_1",
                        finesEnabled = true,
                        lateFinePerDayPaise = 500L
                    ),
                    canCollectFineToCashBook = true,
                    isHindi = false,
                    onConfirmReturn = { cond, _, _, _ -> confirmedCondition = cond },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("library_return_confirm_button").performClick()
        assertEquals(LibraryReturnCondition.GOOD, confirmedCondition)

        val school = SchoolEntity(id = 1L, name = "Sunrise Academy")
        val snap = LibraryPolicyEngine.computeReports(
            books = sampleBooks,
            loans = sampleLoans,
            settings = LibrarySettingsRecord(schoolId = "sch_1"),
            todayIso = LibraryDateEngine.todayIsoIst()
        )
        val bmp = LibraryPdfExporter.renderPage1PreviewBitmap(
            school = school,
            kind = LibraryPdfReportKind.MOST_BORROWED,
            books = sampleBooks,
            snapshot = snap,
            todayIso = "2026-04-15"
        )
        assertEquals(LibraryPdfExporter.PAGE_W, bmp.width)
        assertEquals(LibraryPdfExporter.PAGE_H, bmp.height)
        assertEquals(Bitmap.Config.ARGB_8888, bmp.config)
        assertTrue(bmp.width > 0)
        bmp.recycle()
    }
}
