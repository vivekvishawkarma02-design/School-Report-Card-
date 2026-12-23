package com.example

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.data.SchoolEntity
import com.example.data.cloud.CloudMember
import com.example.data.cloud.CloudOrganisation
import com.example.data.cloud.PromotionContinuityFlagValues
import com.example.data.cloud.PromotionContinuityFlags
import com.example.domain.CashBookReconciliationReport
import com.example.domain.FeeCashierBreakdownRow
import com.example.domain.FeeHandoverReport
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.OrgRole
import com.example.ui.CashBookReconciliationCard
import com.example.ui.FeeHandoverCard
import com.example.ui.ParentInviteSlipsDialog
import com.example.ui.SchoolUiState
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
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * M-REL-1 Part 4 — Hindi/English `strings.xml` key parity + accessibility/200% font-scale checks
 * for D4-A, D6-2, and D6-3 UI components.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class StringsParityAndAccessibilityTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun resolveRepoRoot(): File {
        var dir = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(6) {
            if (File(dir, "app/src/main/res/values/strings.xml").exists()) return dir
            dir = dir.parentFile ?: return@repeat
        }
        error("Could not locate repository root from ${System.getProperty("user.dir")}")
    }

    private fun parseStringKeys(xmlFile: File): Map<String, Boolean> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(xmlFile)
        val nodes = doc.getElementsByTagName("string")
        val map = linkedMapOf<String, Boolean>()
        for (i in 0 until nodes.length) {
            val attrs = nodes.item(i).attributes ?: continue
            val name = attrs.getNamedItem("name")?.nodeValue ?: continue
            val translatable = attrs.getNamedItem("translatable")?.nodeValue != "false"
            map[name] = translatable
        }
        return map
    }

    @After
    fun tearDown() {
        PromotionContinuityFlags.resetForTest()
    }

    @Test
    fun stringsXml_hindiAndEnglishHaveFullKeyParity() {
        val root = resolveRepoRoot()
        val hiKeys = parseStringKeys(File(root, "app/src/main/res/values/strings.xml"))
        val enKeys = parseStringKeys(File(root, "app/src/main/res/values-en/strings.xml"))

        val missingInEn = hiKeys.filter { (k, translatable) -> translatable && !enKeys.containsKey(k) }.keys
        val missingInHi = enKeys.keys.filter { !hiKeys.containsKey(it) }

        assertTrue("Keys missing in values-en/strings.xml: $missingInEn", missingInEn.isEmpty())
        assertTrue("Keys missing in values/strings.xml: $missingInHi", missingInHi.isEmpty())
        assertEquals(hiKeys.count { it.value }, enKeys.size)
    }

    @Test
    fun feeHandoverCard_at200PercentFont_rendersWithMinimumTouchTargets() {
        val report = FeeHandoverReport(
            schoolId = "sch_1",
            session = "2026-27",
            startDateIso = "2026-12-01",
            endDateIso = "2026-12-31",
            cashierUidFilter = null,
            activeReceipts = emptyList(),
            cancelledReceipts = emptyList(),
            headRows = emptyList(),
            modeRows = emptyList(),
            cashierRows = listOf(
                FeeCashierBreakdownRow("u1", "कैशियर राम कुमार शर्मा", 12, 100_000L, 50_000L, 150_000L)
            ),
            headTotalPaise = 150_000L,
            modeTotalPaise = 150_000L,
            cashierTotalPaise = 150_000L,
            cancelledTotalPaise = 0L,
            totalConcessionPaise = 0L,
            allocationMismatches = emptyList(),
            isReconciled = true,
            mismatchCount = 0
        )

        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale = 2.0f)) {
                SchoolAppTheme {
                    FeeHandoverCard(
                        report = report,
                        isHindi = true,
                        onExportPdf = {},
                        onExportStandardCsv = {},
                        onExportTallyCsv = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("fee_handover_reconciliation_card").assertExists()
        composeRule.onNodeWithTag("fee_handover_pdf_button").assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("fee_handover_csv_button").assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("fee_handover_tally_csv_button").assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun cashBookReconciliationCard_at200PercentFont_rendersWithoutCrash() {
        val report = CashBookReconciliationReport(
            schoolId = "sch_1",
            dateIso = "2026-12-20",
            yearMonth = "2026-12",
            openingCashPaise = 500_000L,
            cashInPaise = 1_200_000L,
            cashOutPaise = 300_000L,
            expectedClosingCashPaise = 1_400_000L,
            summaryClosingCashPaise = 1_400_000L,
            equationMatches = true,
            equationDiffPaise = 0L,
            activeDayReceiptsCashPaise = 1_200_000L,
            cashBookFeeCashInPaise = 1_200_000L,
            receiptsCashMatches = true,
            receiptsCashDiffPaise = 0L,
            canViewSalaryData = true,
            salaryPaidRecordsTotalPaise = 2_500_000L,
            cashBookSalaryOutflowPaise = 2_000_000L,
            salaryGapPaise = 500_000L,
            hasSalaryGapWarning = true,
            isDayClosed = true,
            dayClosedAtMs = 1_797_780_000_000L,
            dayClosedByName = "प्राचार्य",
            closedDayLateChanges = emptyList(),
            hasAnyWarning = true
        )

        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale = 2.0f)) {
                SchoolAppTheme {
                    CashBookReconciliationCard(report = report, isHindi = true)
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("cashbook_reconciliation_card").assertExists()
        composeRule.onNodeWithTag("cashbook_rc1_salary_gap_warning").assertExists()
    }

    @Test
    fun parentInviteSlipsDialog_at200PercentFont_rendersWithMinimumTouchTargets() {
        PromotionContinuityFlags.setForTest(PromotionContinuityFlagValues(inviteSlipsEnabled = true))
        val ownerMember = CloudMember(
            id = "owner_uid",
            uid = "owner_uid",
            name = "Owner",
            role = OrgRole.OWNER.name,
            status = MemberStatus.ACTIVE.wireValue,
            allSchools = true,
            permissions = MemberPermissions.presetFor(OrgRole.OWNER).toFirestoreMap()
        )
        val state = SchoolUiState(
            schools = listOf(SchoolEntity(id = 1L, name = "आदर्श पब्लिक स्कूल", address = "स्टेशन रोड")),
            activeOrg = CloudOrganisation(id = "org_1", name = "Demo Org", code = "samplelegacyschool001orgcode"),
            schoolDocIdByLongId = mapOf(1L to "sch_1"),
            currentMember = ownerMember,
            phase10HindiLabels = true
        )

        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale = 2.0f)) {
                SchoolAppTheme {
                    ParentInviteSlipsDialog(
                        uiState = state,
                        viewModel = null,
                        onDismiss = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("parent_invite_slips_dialog_content").assertExists()
        composeRule.onNodeWithTag("parent_invite_slips_confirm_btn").assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("parent_invite_slips_cancel_btn").assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun d4a_d62_d63_uiFiles_satisfyAccessibilityAndDialogHygiene() {
        val root = resolveRepoRoot()
        val uiFiles = listOf(
            "app/src/main/java/com/example/ui/FeeHandoverCard.kt",
            "app/src/main/java/com/example/ui/CashBookReconciliationCard.kt",
            "app/src/main/java/com/example/ui/PromotionAuxPreviewSection.kt",
            "app/src/main/java/com/example/ui/PromotionParentRepairCard.kt",
            "app/src/main/java/com/example/ui/ParentInviteSlipsDialog.kt"
        )
        for (rel in uiFiles) {
            val file = File(root, rel)
            assertTrue("Expected UI file $rel to exist", file.exists())
            val src = file.readText(Charsets.UTF_8)
            assertFalse("$rel must not use AlertDialog(", src.contains("AlertDialog("))
            if (src.contains("Icon(")) {
                assertTrue("$rel Icon() must specify contentDescription", src.contains("contentDescription ="))
            }
            if (rel.endsWith("PromotionAuxPreviewSection.kt")) {
                assertTrue(
                    "Checkbox in PromotionAuxPreviewSection must enforce minimumInteractiveComponentSize()",
                    src.contains("minimumInteractiveComponentSize()")
                )
            }
        }
    }
}
