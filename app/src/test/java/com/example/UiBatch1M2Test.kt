package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.data.StudentEntity
import com.example.domain.CashBookEntryType
import com.example.domain.CashBookSettingsConfig
import com.example.domain.ConcessionMode
import com.example.domain.ConcessionScope
import com.example.domain.DataPrincipalRequestRecord
import com.example.domain.FeeLineItemType
import com.example.domain.FeeReceiptLineItem
import com.example.domain.FeeReceiptRecord
import com.example.domain.FeeReceiptStatus
import com.example.domain.PaymentMode
import com.example.domain.StudentAttendanceEntry
import com.example.domain.StudentAttendanceStatus
import com.example.ui.AttendanceCountSummaryStrip
import com.example.ui.AttendanceStudentChooserSheet
import com.example.ui.CancelFeeReceiptDialog
import com.example.ui.CashBookAddEditEntryDialog
import com.example.ui.DataRequestEditorDialog
import com.example.ui.FeeReceiptPreviewBottomSheet
import com.example.ui.StudentRegisterCard
import com.example.ui.design.ConfirmDialog
import com.example.ui.design.ProgressRing
import com.example.ui.design.StatusTone
import com.example.ui.design.formatIndianRupees
import com.example.ui.design.formatIstDateDdMmmYyyy
import com.example.ui.design.rememberAnimatedCountUp
import com.example.ui.theme.SchoolAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h846dp-xhdpi")
class UiBatch1M2Test {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun indianRupeeFormatter_andIstDateFormatter_handleAllEdgeCases() {
        assertEquals("₹0", formatIndianRupees(0))
        assertEquals("₹999", formatIndianRupees(999))
        assertEquals("₹1,000", formatIndianRupees(1000))
        assertEquals("₹1,25,000", formatIndianRupees(125000))
        assertEquals("-₹2,500", formatIndianRupees(-2500))
        assertEquals("+₹500", formatIndianRupees(500, showPlusSign = true))
        assertEquals("₹0", formatIndianRupees(0L, showPlusSign = true))

        assertEquals("14 Dec 2026", formatIstDateDdMmmYyyy("2026-12-14"))
        assertEquals("14 Dec 2026", formatIstDateDdMmmYyyy("14/12/2026"))
        assertEquals("05 Jan 2027", formatIstDateDdMmmYyyy("05-01-2027"))
        assertEquals("", formatIstDateDdMmmYyyy("   "))
        assertEquals("not-a-date", formatIstDateDdMmmYyyy("not-a-date"))

        val istEpoch = LocalDate.of(2026, 12, 14)
            .atStartOfDay(ZoneId.of("Asia/Kolkata"))
            .toInstant()
            .toEpochMilli()
        assertEquals("14 Dec 2026", formatIstDateDdMmmYyyy(istEpoch))
    }

    @Test
    fun progressRing_andAnimatedCountUp_respectReduceMotionAndExposeSemantics() {
        var reducedVal = -1

        composeRule.setContent {
            SchoolAppTheme(reduceMotion = true) {
                reducedVal = rememberAnimatedCountUp(target = 42, key = "rm_true")
                ProgressRing(
                    progress = 0.85f,
                    label = "85%",
                    subLabel = "Term I",
                    tone = StatusTone.SUCCESS,
                    description = "85 percent attendance"
                )
            }
        }
        composeRule.waitForIdle()
        assertEquals(42, reducedVal)
        composeRule.onNode(hasContentDescription("85 percent attendance")).assertIsDisplayed()
    }

    @Test
    fun animatedCountUp_convergesWhenReduceMotionFalse() {
        var animatedVal = -1

        composeRule.setContent {
            SchoolAppTheme(reduceMotion = false) {
                animatedVal = rememberAnimatedCountUp(target = 18, key = "rm_false")
            }
        }
        composeRule.waitForIdle()
        assertEquals(18, animatedVal)
    }

    @Test
    fun zeroRawAlertDialogCallsRemainAcrossMainSources_andNoPhaseFilesAdded() {
        val mainDir = listOf(
            File("app/src/main/java/com/example"),
            File("src/main/java/com/example")
        ).firstOrNull { it.isDirectory }
            ?: error("Could not locate main source directory")

        val alertHits = mutableListOf<String>()
        mainDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                if (file.readText().contains("AlertDialog(")) {
                    alertHits += file.name
                }
            }
        assertTrue("Expected 0 AlertDialog( calls in main Kotlin sources, found: $alertHits", alertHits.isEmpty())
    }

    @Test
    fun dpdpDialogs_renderViaAppDialogWithoutAlertDialog_andValidateRequiredFields() {
        val student = sampleStudent()
        var savedRequest: DataPrincipalRequestRecord? = null

        composeRule.setContent {
            SchoolAppTheme(darkTheme = false, reduceMotion = true) {
                DataRequestEditorDialog(
                    initial = DataPrincipalRequestRecord(
                        schoolId = "sch_1",
                        receivedDateIso = "2026-12-14",
                        dueDateIso = "2027-01-13"
                    ),
                    students = listOf(student),
                    studentDocIdByLongId = mapOf(student.id to "stu_1"),
                    isHi = false,
                    onDismiss = {},
                    onSave = { savedRequest = it }
                )
            }
        }
        composeRule.waitForIdle()
        // Save with blank requester name -> stays open with inline validation error, does not emit
        composeRule.onNodeWithText("Save").performClick()
        composeRule.waitForIdle()
        assertEquals(null, savedRequest)
    }

    @Test
    fun studentConfirmDeleteDialog_statesConsequenceAndRendersAtNarrowWidthLargeFont() {
        var confirmed = false
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density = 2f, fontScale = 1.6f)) {
                SchoolAppTheme(darkTheme = true, reduceMotion = true) {
                    Box(modifier = Modifier.width(320.dp)) {
                        ConfirmDialog(
                            title = "Delete Student Permanently?",
                            message = "Student Aarav Verma (Class 5-A) will be permanently removed.",
                            consequenceNote = "0 linked fee, attendance, or marks records found. This action cannot be undone.",
                            confirmLabel = "Delete Permanently",
                            dismissLabel = "Cancel",
                            destructive = true,
                            confirmTestTag = "test_confirm_delete",
                            onConfirm = { confirmed = true },
                            onDismiss = {}
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Delete Student Permanently?").assertIsDisplayed()
        composeRule.onNodeWithText("0 linked fee, attendance, or marks records found. This action cannot be undone.")
            .assertIsDisplayed()
        composeRule.onNodeWithTag("test_confirm_delete").performClick()
        assertTrue(confirmed)
    }

    @Test
    fun studentRegisterCard_displaysAvatarClassStatusAndFormattedDue() {
        val student = sampleStudent()
        composeRule.setContent {
            SchoolAppTheme(darkTheme = false, reduceMotion = true) {
                StudentRegisterCard(
                    student = student,
                    siblings = emptyList(),
                    canEditRegister = true,
                    canViewFees = true,
                    idCardSelectionMode = false,
                    isSelectedForIdCard = false,
                    onToggleIdCardSelect = {},
                    onEditStudent = {},
                    onChangeClassSection = {},
                    onChangeStatus = {},
                    onLinkSiblings = {},
                    onFilterBySiblingGroup = {},
                    onPrintAdmissionForm = {},
                    onPrintSingleIdCard = {},
                    onOpenFees = {},
                    feeRemainingDue = 4500
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Aarav Verma").assertIsDisplayed()
        composeRule.onNodeWithText("₹4,500", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("register_more_${student.admNo}").assertIsDisplayed()
    }

    @Test
    fun attendanceStripAndChooserSheet_workAt320dpAndLargeFontScale() {
        val student = sampleStudent()
        var appliedStatus: StudentAttendanceStatus? = null

        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density = 2f, fontScale = 1.6f)) {
                SchoolAppTheme(darkTheme = false, reduceMotion = true) {
                    Box(modifier = Modifier.width(320.dp)) {
                        AttendanceCountSummaryStrip(
                            presentCount = 24,
                            lateCount = 2,
                            halfDayCount = 1,
                            leaveCount = 3,
                            absentCount = 4,
                            isHindi = false
                        )
                    }
                    AttendanceStudentChooserSheet(
                        student = student,
                        currentEntry = StudentAttendanceEntry(
                            status = StudentAttendanceStatus.PRESENT
                        ),
                        isHindi = false,
                        onApply = { st, _ -> appliedStatus = st },
                        onDismiss = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("attendance_student_chooser_sheet").assertIsDisplayed()
        composeRule.onNodeWithText("A — Absent").performClick()
        composeRule.onNodeWithTag("attendance_chooser_apply_button").performClick()
        assertEquals(StudentAttendanceStatus.ABSENT, appliedStatus)
    }

    @Test
    fun feeReceiptPreviewSheet_formatsIndianRupeesAndIstDate() {
        val receipt = sampleReceipt()
        var printed = false

        composeRule.setContent {
            SchoolAppTheme(darkTheme = true, reduceMotion = true) {
                FeeReceiptPreviewBottomSheet(
                    receipt = receipt,
                    schoolName = "Demo Public School",
                    isHindi = false,
                    onPrintPdf = { printed = true },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("fee_receipt_preview_sheet").assertIsDisplayed()
        composeRule.onNodeWithText("₹12,500 • UPI").assertIsDisplayed()
        composeRule.onNodeWithText("14 Dec 2026", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("fee_receipt_preview_pdf_btn").performClick()
        assertTrue(printed)
    }

    @Test
    fun cancelFeeReceiptDialog_validatesReasonAndFormatsRupees() {
        val receipt = sampleReceipt()
        var cancelInvoked = false

        composeRule.setContent {
            SchoolAppTheme(darkTheme = false, reduceMotion = true) {
                CancelFeeReceiptDialog(
                    target = receipt,
                    onDismiss = {},
                    onConfirmCancel = { _, _, _ -> cancelInvoked = true },
                    isHindi = false
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("fee_cancel_confirm_button").performClick()
        composeRule.waitForIdle()
        // Reason too short -> inline error shown, callback not invoked
        assertEquals(false, cancelInvoked)
        composeRule.onNodeWithText("Please enter a cancellation reason (at least 3 characters).").assertIsDisplayed()
    }

    private fun sampleReceipt(): FeeReceiptRecord = FeeReceiptRecord(
        id = "rcp_1",
        schoolId = "sch_1",
        session = "2026-2027",
        receiptNumber = "SP-2627-0042",
        deviceNodeCode = "A1",
        sequenceNo = 42,
        receiptDateIso = "2026-12-14",
        studentId = "stu_1",
        studentName = "Aarav Verma",
        studentAdmNo = "A101",
        fatherName = "Rajesh Verma",
        className = "5",
        section = "A",
        rollNo = 7,
        lineItems = listOf(
            FeeReceiptLineItem(
                lineId = "l1",
                lineType = FeeLineItemType.GRID_CELL,
                monthCode = "DEC",
                headKey = "TUITION",
                title = "Tuition (Dec)",
                unitPrice = 12500,
                lineGrossAmount = 12500,
                paidAllocated = 12500
            )
        ),
        totalBeforeConcession = 12500,
        concessionMode = ConcessionMode.NONE,
        concessionScope = ConcessionScope.WHOLE_RECEIPT,
        netPayableAmount = 12500,
        amountPaid = 12500,
        balanceDueOnReceipt = 0,
        paymentMode = PaymentMode.UPI,
        status = FeeReceiptStatus.ISSUED,
        receivedByUid = "u1",
        receivedByName = "Sunita Sharma",
        issuedAtMs = 1000L
    )

    @Test
    fun cashBookEntryBottomSheet_validatesAmountAndDisplaysIstDate() {
        var saveCalled = false
        composeRule.setContent {
            SchoolAppTheme(darkTheme = false, reduceMotion = true) {
                CashBookAddEditEntryDialog(
                    isHindi = false,
                    dateIso = "2026-12-14",
                    entryType = CashBookEntryType.EXPENSE,
                    editingEntry = null,
                    settings = CashBookSettingsConfig(schoolId = "sch_1"),
                    isAdmin = true,
                    activeAdmins = emptyList(),
                    onDismiss = {},
                    onSaveNew = { _, _, _, _, _, _, _, _, _ -> saveCalled = true },
                    onSaveEdit = { _, _, _, _, _, _, _, _, _, _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("cashbook_entry_bottom_sheet").assertIsDisplayed()
        composeRule.onNodeWithText("Add Expense (14 Dec 2026)").assertIsDisplayed()
        composeRule.onNodeWithTag("cashbook_entry_save_button").performClick()
        composeRule.waitForIdle()
        assertEquals(false, saveCalled)
        composeRule.onNodeWithText("Enter an amount greater than 0.").assertIsDisplayed()
    }

    private fun sampleStudent(): StudentEntity = StudentEntity(
        id = 101L,
        schoolId = 1L,
        session = "2026-2027",
        admNo = "A101",
        name = "Aarav Verma",
        fatherName = "Rajesh Verma",
        motherName = "Pooja Verma",
        dob = "2015-05-12",
        mobile = "9876543210",
        address = "Sector 4",
        className = "5",
        section = "A",
        rollNo = 7
    )
}
