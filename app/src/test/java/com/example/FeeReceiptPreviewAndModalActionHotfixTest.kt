package com.example

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.example.domain.ConcessionMode
import com.example.domain.ConcessionScope
import com.example.domain.FeeLineItemType
import com.example.domain.FeeReceiptLineItem
import com.example.domain.FeeReceiptRecord
import com.example.domain.FeeReceiptStatus
import com.example.domain.PaymentMode
import com.example.ui.FeeReceiptPreviewBottomSheet
import com.example.ui.design.AppBottomSheet
import com.example.ui.design.ConfirmDialog
import com.example.ui.designsystem.GlassDialog
import com.example.ui.theme.SchoolAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FeeReceiptPreviewAndModalActionHotfixTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleReceipt(
        status: FeeReceiptStatus = FeeReceiptStatus.ISSUED,
        receiptNo: String = "RCP-2026-0042"
    ): FeeReceiptRecord = FeeReceiptRecord(
        id = "rcp_doc_42",
        schoolId = "school_1",
        session = "2026-27",
        receiptNumber = receiptNo,
        deviceNodeCode = "D1",
        sequenceNo = 42,
        receiptDateIso = "2026-12-15",
        studentId = "stu_101",
        studentName = "Aarav Sharma",
        studentAdmNo = "ADM-101",
        fatherName = "Rajesh Sharma",
        className = "Class 5",
        section = "A",
        rollNo = 7,
        lineItems = listOf(
            FeeReceiptLineItem(
                lineId = "line_tuition_apr",
                lineType = FeeLineItemType.GRID_CELL,
                monthCode = "APR",
                headKey = "TUITION",
                title = "Tuition Fee",
                unitPrice = 1500,
                lineGrossAmount = 1500
            )
        ),
        totalBeforeConcession = 1500,
        concessionMode = ConcessionMode.NONE,
        concessionScope = ConcessionScope.WHOLE_RECEIPT,
        concessionAmount = 0,
        netPayableAmount = 1500,
        amountPaid = 1500,
        balanceDueOnReceipt = 0,
        paymentMode = PaymentMode.CASH,
        status = status,
        receivedByUid = "uid_owner",
        receivedByName = "Principal",
        issuedAtMs = 1765770000000L,
        cancelReason = if (status == FeeReceiptStatus.CANCELLED) "Wrong month selected" else ""
    )

    @Test
    fun feeReceiptPreviewSheet_english_normalReceipt_printsOnceThenDismissesWithoutNpe() {
        val receipt = sampleReceipt(status = FeeReceiptStatus.ISSUED)
        var previewReceiptTarget by mutableStateOf<FeeReceiptRecord?>(receipt)
        val generated = mutableListOf<FeeReceiptRecord>()
        val events = mutableListOf<String>()

        composeRule.setContent {
            SchoolAppTheme(darkTheme = false, reduceMotion = true) {
                val target = previewReceiptTarget
                if (target != null) {
                    FeeReceiptPreviewBottomSheet(
                        receipt = target,
                        schoolName = "Sunrise Public School",
                        isHindi = false,
                        onPrintPdf = {
                            events += "PRINT"
                            generated += target
                        },
                        onDismiss = {
                            events += "DISMISS"
                            previewReceiptTarget = null
                        }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("fee_receipt_preview_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("fee_receipt_preview_pdf_btn").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        assertEquals(listOf(receipt), generated)
        assertEquals(listOf("PRINT", "DISMISS"), events)
        assertNull("Preview receipt state must be cleared after click", previewReceiptTarget)
        assertEquals(0, composeRule.onAllNodesWithTag("fee_receipt_preview_sheet").fetchSemanticsNodes().size)
    }

    @Test
    fun feeReceiptPreviewSheet_hindi_normalReceipt_printsOnceThenDismissesWithoutNpe() {
        val receipt = sampleReceipt(status = FeeReceiptStatus.ISSUED, receiptNo = "RCP-2026-0099")
        var previewReceiptTarget by mutableStateOf<FeeReceiptRecord?>(receipt)
        val generated = mutableListOf<FeeReceiptRecord>()

        composeRule.setContent {
            SchoolAppTheme(darkTheme = false, reduceMotion = true) {
                val target = previewReceiptTarget
                if (target != null) {
                    FeeReceiptPreviewBottomSheet(
                        receipt = target,
                        schoolName = "सूर्योदय पब्लिक स्कूल",
                        isHindi = true,
                        onPrintPdf = { generated += target },
                        onDismiss = { previewReceiptTarget = null }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("fee_receipt_preview_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("fee_receipt_preview_pdf_btn").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        assertEquals(listOf(receipt), generated)
        assertNull(previewReceiptTarget)
        assertEquals(0, composeRule.onAllNodesWithTag("fee_receipt_preview_sheet").fetchSemanticsNodes().size)
    }

    @Test
    fun feeReceiptPreviewSheet_hindiAndEnglish_cancelledReceipt_printsOnceThenDismissesWithoutNpe() {
        val cancelledReceipt = sampleReceipt(
            status = FeeReceiptStatus.CANCELLED,
            receiptNo = "RCP-2026-0100"
        )
        var previewReceiptTarget by mutableStateOf<FeeReceiptRecord?>(cancelledReceipt)
        var isHindi by mutableStateOf(true)
        val generated = mutableListOf<FeeReceiptRecord>()

        composeRule.setContent {
            SchoolAppTheme(darkTheme = false, reduceMotion = true) {
                val target = previewReceiptTarget
                if (target != null) {
                    FeeReceiptPreviewBottomSheet(
                        receipt = target,
                        schoolName = "Sunrise Public School",
                        isHindi = isHindi,
                        onPrintPdf = { generated += target },
                        onDismiss = { previewReceiptTarget = null }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Print cancelled receipt in Hindi
        composeRule.onNodeWithTag("fee_receipt_preview_pdf_btn").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(1, generated.size)
        assertEquals(cancelledReceipt, generated.first())
        assertNull(previewReceiptTarget)

        // Re-open cancelled receipt in English and print again
        isHindi = false
        previewReceiptTarget = cancelledReceipt
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("fee_receipt_preview_pdf_btn").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(2, generated.size)
        assertEquals(cancelledReceipt, generated[1])
        assertNull(previewReceiptTarget)
    }

    @Test
    fun feeReceiptPreviewSheet_actionFirstOrder_protectsCallerReadingMutableState() {
        val receipt = sampleReceipt(status = FeeReceiptStatus.ISSUED, receiptNo = "RCP-2026-0101")
        var previewReceiptTarget by mutableStateOf<FeeReceiptRecord?>(receipt)
        val generated = mutableListOf<FeeReceiptRecord>()

        composeRule.setContent {
            SchoolAppTheme(darkTheme = false, reduceMotion = true) {
                if (previewReceiptTarget != null) {
                    FeeReceiptPreviewBottomSheet(
                        receipt = previewReceiptTarget!!,
                        schoolName = "Sunrise Public School",
                        isHindi = false,
                        // Even if a caller reads mutable state here, sheet calls onPrintPdf() BEFORE onDismiss().
                        onPrintPdf = { generated += previewReceiptTarget!! },
                        onDismiss = { previewReceiptTarget = null }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("fee_receipt_preview_pdf_btn").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        assertEquals(listOf(receipt), generated)
        assertNull(previewReceiptTarget)
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    fun sharedModalHelpers_defaultOrderInvokesActionBeforeDismiss_andSupportsExplicitDismissFirst() {
        val events = mutableListOf<String>()
        var showSheet by mutableStateOf(true)
        var showConfirm by mutableStateOf(false)
        var showGlassDismissFirst by mutableStateOf(false)

        composeRule.setContent {
            SchoolAppTheme(darkTheme = false, reduceMotion = true) {
                if (showSheet) {
                    AppBottomSheet(
                        onDismissRequest = {
                            events += "SHEET_DISMISS"
                            showSheet = false
                        },
                        title = "Sheet",
                        primaryLabel = "Save",
                        onPrimaryClick = { events += "SHEET_PRIMARY" },
                        primaryTestTag = "test_sheet_primary",
                        dismissOnPrimary = true
                    ) {
                        Text("Body")
                    }
                }
                if (showConfirm) {
                    ConfirmDialog(
                        title = "Confirm",
                        message = "Proceed?",
                        confirmLabel = "Yes",
                        onConfirm = { events += "CONFIRM_ACTION" },
                        onDismiss = {
                            events += "CONFIRM_DISMISS"
                            showConfirm = false
                        },
                        confirmTestTag = "test_confirm_btn",
                        dismissOnConfirm = true
                    )
                }
                if (showGlassDismissFirst) {
                    GlassDialog(
                        onDismissRequest = {
                            events += "GLASS_DISMISS"
                            showGlassDismissFirst = false
                        },
                        title = "Glass",
                        confirmLabel = "Go",
                        onConfirm = { events += "GLASS_ACTION" },
                        confirmTestTag = "test_glass_btn",
                        dismissOnConfirm = true,
                        dismissBeforeAction = true
                    ) {
                        Text("Body")
                    }
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("test_sheet_primary").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("SHEET_PRIMARY", "SHEET_DISMISS"), events)

        events.clear()
        showConfirm = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("test_confirm_btn").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("CONFIRM_ACTION", "CONFIRM_DISMISS"), events)

        events.clear()
        showGlassDismissFirst = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("test_glass_btn").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("GLASS_DISMISS", "GLASS_ACTION"), events)
    }

    @Test
    fun staticGuard_noMutableTargetDoubleBangInsideModalActionLambdas() {
        val uiRoot = listOf(
            File("src/main/java/com/example/ui"),
            File("app/src/main/java/com/example/ui")
        ).firstOrNull { it.isDirectory }
            ?: error("Could not locate app/src/main/java/com/example/ui")

        val modalActionStartRegex = Regex(
            """\b(onClick|onPrimaryClick|onSecondaryClick|onPrintPdf|onConfirm|onConfirmPay|onConfirmSent|onSave|onApply)\s*=\s*\{"""
        )
        val dangerousDoubleBangRegex = Regex(
            """\b[a-zA-Z0-9_]*(Target|Record|Advance|Plan|Prompt|Selected|Pending|CategoryId)!!"""
        )

        val violations = mutableListOf<String>()
        uiRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                val lines = file.readLines()
                var inActionLambda = false
                var braceDepth = 0
                lines.forEachIndexed { idx, line ->
                    val stripped = line.substringBefore("//")
                    if (!inActionLambda && modalActionStartRegex.containsMatchIn(stripped)) {
                        inActionLambda = true
                        braceDepth = 0
                    }
                    if (inActionLambda) {
                        if (dangerousDoubleBangRegex.containsMatchIn(stripped)) {
                            violations += "${file.name}:${idx + 1}: ${line.trim()}"
                        }
                        braceDepth += stripped.count { it == '{' } - stripped.count { it == '}' }
                        if (braceDepth <= 0) {
                            inActionLambda = false
                            braceDepth = 0
                        }
                    }
                }
            }

        assertTrue(
            "Found dangerous mutable-state !! dereference inside modal/action lambda:\n${violations.joinToString("\n")}",
            violations.isEmpty()
        )
    }
}
