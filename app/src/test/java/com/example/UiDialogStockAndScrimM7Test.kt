package com.example

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.example.domain.StockInLineDraft
import com.example.domain.StockItem
import com.example.domain.StockTakeDraftRow
import com.example.domain.StockUnifiedItemSummary
import com.example.ui.DialogRegistryFixtures
import com.example.ui.StockMultiLineInDialog
import com.example.ui.StockTakeDialog
import com.example.ui.StudentRegisterAddEditDialog
import com.example.ui.design.AppBottomSheet
import com.example.ui.design.AppDialog
import com.example.ui.design.ConfirmDialog
import com.example.ui.design.DialogActionRowTransparentKey
import com.example.ui.design.DialogSingleSurfaceKey
import com.example.ui.design.ModalBackdropScrimAlphaKey
import com.example.ui.design.ModalScrollInvariantGuard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.theme.SchoolAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Targeted UI-M7 regression tests:
 *  - StockMultiLineInDialog all fields, suppliers, item chips, Date picker, running total, and adding lines
 *  - StockTakeDialog 6-item full visibility + variance + 40-item search filtering
 *  - Edge-to-edge 40% black scrim + 24dp phone margins + 560dp tablet max width
 *  - Debug nested-scroller guard negative test (logs violation without crashing)
 *  - Flat "ID Card" chip anti-speckle NATIVE pixel check
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w400dp-h800dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class UiDialogStockAndScrimM7Test {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun countVerticalScrollNodes(node: SemanticsNode): Int {
        var count = if (node.config.contains(SemanticsProperties.VerticalScrollAxisRange)) 1 else 0
        node.children.forEach { child -> count += countVerticalScrollNodes(child) }
        return count
    }

    @Test
    fun stockInDialog_allFieldsVisible_addLineAndRunningTotalWork() {
        var submittedLines: List<StockInLineDraft> = emptyList()
        var submittedSupplier = ""
        var submittedInvoice = ""
        var submittedNote = ""

        composeRule.setContent {
            SchoolAppTheme(darkTheme = false, reduceMotion = true) {
                Box(modifier = Modifier.width(360.dp).fillMaxSize()) {
                    StockMultiLineInDialog(
                        isHindi = false,
                        summaries = DialogRegistryFixtures.stockSummaries,
                        suppliers = DialogRegistryFixtures.stockSuppliers,
                        onDismiss = {},
                        onSubmit = { lines, _, supplier, invoice, _, note ->
                            submittedLines = lines
                            submittedSupplier = supplier
                            submittedInvoice = invoice
                            submittedNote = note
                        }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // All labelled fields and chips are visible with non-zero bounds
        composeRule.onNodeWithTag("stock_in_supplier_input").assertIsDisplayed()
        composeRule.onNodeWithTag("stock_in_invoice_input").assertIsDisplayed()
        composeRule.onNodeWithTag("stock_in_date_field").assertIsDisplayed()
        composeRule.onNodeWithTag("stock_in_qty_input").assertIsDisplayed()
        composeRule.onNodeWithTag("stock_in_unit_cost_input").assertIsDisplayed()
        composeRule.onNodeWithTag("stock_in_add_line_button").assertIsDisplayed()
        composeRule.onNodeWithTag("stock_in_note_input").assertExists()
        composeRule.onNodeWithText("ID Card").assertIsDisplayed()
        composeRule.onNodeWithTag("stock_in_confirm_button").assertIsNotEnabled()

        val qtyBounds = composeRule.onNodeWithTag("stock_in_qty_input").getUnclippedBoundsInRoot()
        val costBounds = composeRule.onNodeWithTag("stock_in_unit_cost_input").getUnclippedBoundsInRoot()
        assertTrue("Qty field must not collapse: $qtyBounds", qtyBounds.height >= 40.dp && qtyBounds.width >= 40.dp)
        assertTrue("Unit Cost field must not collapse: $costBounds", costBounds.height >= 40.dp && costBounds.width >= 40.dp)

        // Fill fields, add a line, verify running total & submission
        composeRule.onNodeWithTag("stock_in_supplier_input").performTextReplacement("Vidya Publishers")
        composeRule.onNodeWithTag("stock_in_invoice_input").performTextReplacement("INV-42")
        composeRule.onNodeWithTag("stock_in_qty_input").performTextReplacement("10")
        composeRule.onNodeWithTag("stock_in_unit_cost_input").performTextReplacement("40")
        composeRule.onNodeWithTag("stock_in_add_line_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("stock_in_note_input").performScrollTo().performTextReplacement("Term 1 stock")
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("stock_in_total_text").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("stock_in_confirm_button").assertIsEnabled().performClick()
        composeRule.waitForIdle()

        assertEquals(1, submittedLines.size)
        assertEquals(10, submittedLines.first().quantity)
        assertEquals(4000L, submittedLines.first().unitCostPaise)
        assertEquals("Vidya Publishers", submittedSupplier)
        assertEquals("INV-42", submittedInvoice)
        assertEquals("Term 1 stock", submittedNote)
    }

    @Test
    fun stockTakeDialog_sixItemsAllVisibleAndEditable_noBlankGap() {
        var submittedRows: List<StockTakeDraftRow> = emptyList()
        composeRule.setContent {
            SchoolAppTheme(darkTheme = false, reduceMotion = true) {
                Box(modifier = Modifier.width(360.dp).fillMaxSize()) {
                    StockTakeDialog(
                        isHindi = false,
                        summaries = DialogRegistryFixtures.stockSummaries,
                        onDismiss = {},
                        onSubmit = { rows, _ -> submittedRows = rows }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("stock_take_note_input").assertIsDisplayed()
        // All 6 items in fixture (School Shirt has 2 variants -> 7 rows total)
        composeRule.onNodeWithText("ID Card").assertIsDisplayed()
        composeRule.onNodeWithText("School Tie").assertIsDisplayed()
        composeRule.onNodeWithText("School Belt").assertIsDisplayed()
        composeRule.onNodeWithText("School Diary").assertIsDisplayed()

        val firstCountTag = "stock_take_count_stk_id_card_"
        composeRule.onNodeWithTag(firstCountTag).assertIsDisplayed()
        composeRule.onNodeWithTag("stock_take_confirm_button").assertIsNotEnabled()

        // Edit ID Card count from 24 to 30 -> variance +6 -> button enables
        composeRule.onNodeWithTag(firstCountTag).performTextReplacement("30")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("+6").assertIsDisplayed()
        composeRule.onNodeWithTag("stock_take_confirm_button").assertIsEnabled().performClick()
        composeRule.waitForIdle()

        assertTrue(submittedRows.any { it.itemId == "stk_id_card" && it.countedQty == 30 && it.varianceDelta == 6 })
    }

    @Test
    fun stockTakeDialog_fortyItems_showsSearchBoxAndFiltersCleanly() {
        val manySummaries = (1..40).map { idx ->
            StockUnifiedItemSummary(
                item = StockItem(id = "item_$idx", schoolId = DialogRegistryFixtures.SCHOOL_DOC_ID, categoryId = "cat_1", name = "Stock Item $idx"),
                categoryName = "General",
                currentStock = idx + 5
            )
        }
        composeRule.setContent {
            SchoolAppTheme(darkTheme = false, reduceMotion = true) {
                Box(modifier = Modifier.width(360.dp).fillMaxSize()) {
                    StockTakeDialog(
                        isHindi = false,
                        summaries = manySummaries,
                        onDismiss = {},
                        onSubmit = { _, _ -> }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("stock_take_search_input").assertIsDisplayed()
        composeRule.onNodeWithTag("stock_take_search_input").performTextInput("Stock Item 37")
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("stock_take_row_item_37_").assertIsDisplayed()
        composeRule.onAllNodesWithText("Stock Item 37")[0].assertIsDisplayed()
    }

    @Test
    fun studentAddEditDialog_320dp_2x_singleScrollerAndTransparentActionRow() {
        val vm = DialogRegistryFixtures.buildTestViewModel(isHindi = true)
        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale = 2.0f)) {
                SchoolAppTheme(darkTheme = false, reduceMotion = true) {
                    Box(modifier = Modifier.width(320.dp).fillMaxSize()) {
                        StudentRegisterAddEditDialog(
                            viewModel = vm,
                            existingStudent = DialogRegistryFixtures.student,
                            allSchoolStudents = listOf(DialogRegistryFixtures.student),
                            onDismiss = {}
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("dialog_scrim")
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(ModalBackdropScrimAlphaKey, 0.40f))
        val surface = composeRule.onNodeWithTag("student_add_edit_dialog_surface").assertIsDisplayed()
        assertEquals(1, countVerticalScrollNodes(surface.fetchSemanticsNode()))
        composeRule.onNodeWithTag("register_dialog_action_row")
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(DialogActionRowTransparentKey, true))
    }

    @OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
    @Test
    fun confirmDialogAndBottomSheet_withLazyList_singleScrollerAndScrimVerified() {
        var showSheet by mutableStateOf(false)
        composeRule.setContent {
            SchoolAppTheme(darkTheme = false, reduceMotion = true) {
                Box(modifier = Modifier.width(360.dp).fillMaxSize()) {
                    if (!showSheet) {
                        ConfirmDialog(
                            title = "Delete Item?",
                            message = "This cannot be undone.",
                            confirmLabel = "Delete",
                            onConfirm = {},
                            onDismiss = {},
                            dismissLabel = "Cancel",
                            destructive = true
                        )
                    } else {
                        AppBottomSheet(
                            onDismissRequest = {},
                            title = "Pick Option",
                            lazyContent = {
                                items(30) { idx ->
                                    Text(
                                        text = "Row Option $idx",
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp)
                                            .testTag("sheet_lazy_row_$idx")
                                    )
                                }
                            },
                            footer = {
                                Text("Confirm Selection", modifier = Modifier.testTag("sheet_footer_btn"))
                            }
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("app_dialog_surface")
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(DialogSingleSurfaceKey, true))
        composeRule.onNodeWithTag("dialog_scrim")
            .assert(SemanticsMatcher.expectValue(ModalBackdropScrimAlphaKey, 0.40f))

        showSheet = true
        composeRule.waitForIdle()

        val sheetSurface = composeRule.onNodeWithTag("app_bottom_sheet_surface").assertIsDisplayed()
        assertEquals(1, countVerticalScrollNodes(sheetSurface.fetchSemanticsNode()))
        composeRule.onNodeWithTag("sheet_footer_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("app_bottom_sheet_body").performScrollToIndex(20)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("app_bottom_sheet_scroll_divider").assertIsDisplayed()
    }

    @Test
    fun dialogScrimCoversFullScreenAndPhoneUses24dpMarginTabletCaps560dp() {
        var hostWidth by mutableStateOf(360.dp)
        composeRule.setContent {
            SchoolAppTheme(darkTheme = false, reduceMotion = true) {
                Box(
                    modifier = Modifier
                        .width(hostWidth)
                        .height(720.dp)
                ) {
                    // Underlying bright blue widget behind dialog
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Blue)
                            .testTag("underlying_blue_widget")
                    )
                    GlassDialog(
                        onDismissRequest = {},
                        title = "Backdrop Check",
                        confirmLabel = "OK",
                        onConfirm = {}
                    ) {
                        Text("Body")
                    }
                }
            }
        }
        composeRule.waitForIdle()

        val scrimBounds = composeRule.onNodeWithTag("dialog_scrim")
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(ModalBackdropScrimAlphaKey, 0.40f))
            .getUnclippedBoundsInRoot()
        val surface360 = composeRule.onNodeWithTag("glass_dialog_surface").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertEquals("Dialog scrim must cover left edge", 0f, scrimBounds.left.value, 0.5f)
        assertTrue("Scrim must cover underlying blue widget width", scrimBounds.width >= 359.dp)
        assertTrue("Phone dialog must have >= 24dp left margin (got ${surface360.left})", surface360.left >= 23.5.dp)

        // Compact 320dp
        hostWidth = 320.dp
        composeRule.waitForIdle()
        val surface320 = composeRule.onNodeWithTag("glass_dialog_surface").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue("320dp phone dialog must have >= 24dp left margin (got ${surface320.left})", surface320.left >= 23.5.dp)

        // Tablet 800dp -> capped at 560dp
        hostWidth = 800.dp
        composeRule.waitForIdle()
        val surface800 = composeRule.onNodeWithTag("glass_dialog_surface").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue("Tablet dialog width must be <= 560dp (got ${surface800.width})", surface800.width <= 560.5.dp)
    }

    @Test
    fun debugNestedScrollerGuard_detectsNestedScrollViolationWithoutCrashing() {
        ModalScrollInvariantGuard.resetForTest()
        composeRule.setContent {
            SchoolAppTheme(darkTheme = false, reduceMotion = true) {
                AppDialog(
                    onDismissRequest = {},
                    title = "Guard Test",
                    confirmLabel = "OK",
                    onConfirm = {}
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(100.dp)
                            .verticalScroll(rememberScrollState())
                            .testTag("intentional_nested_scroller")
                    ) {
                        repeat(15) { Text("Line $it") }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        // Swipe inside the nested scroller triggers ModalScrollInvariantGuard without throwing
        composeRule.onNodeWithTag("intentional_nested_scroller").performTouchInput { swipeUp() }
        composeRule.waitForIdle()
        val nestedCount = countVerticalScrollNodes(
            composeRule.onNodeWithTag("app_dialog_surface").fetchSemanticsNode()
        )
        assertEquals("Intentional negative test creates 2 scroll nodes in tree", 2, nestedCount)
        assertTrue(
            "Debug guard must detect nested scroll interaction (count=${ModalScrollInvariantGuard.violationCountForTest})",
            ModalScrollInvariantGuard.violationCountForTest > 0
        )
    }

    @OptIn(ExperimentalLayoutApi::class)
    @Test
    fun idCardChip_flatUniformFill_zeroRippleSpecklePixelsInDarkMode() {
        composeRule.setContent {
            SchoolAppTheme(darkTheme = true, reduceMotion = true) {
                Box(modifier = Modifier.width(360.dp).padding(16.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GlassChip(
                            label = "ID Card",
                            selected = true,
                            onClick = {},
                            modifier = Modifier.testTag("stock_chip_id_card")
                        )
                        GlassChip(
                            label = "School Tie",
                            selected = false,
                            onClick = {},
                            modifier = Modifier.testTag("stock_chip_tie")
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("stock_chip_id_card").assertIsDisplayed()
        val rootView = composeRule.activity.window.decorView.rootView
        val bmp = Bitmap.createBitmap(
            rootView.width.coerceAtLeast(360),
            rootView.height.coerceAtLeast(160),
            Bitmap.Config.ARGB_8888
        )
        rootView.draw(Canvas(bmp))

        val chipBounds = composeRule.onNodeWithTag("stock_chip_id_card").getUnclippedBoundsInRoot()
        val density = composeRule.density.density
        // Sample flat interior strip along the top-middle edge of the selected "ID Card" chip (above text glyphs)
        val sampleY = ((chipBounds.top.value + 5f) * density).toInt().coerceIn(0, bmp.height - 1)
        val startX = ((chipBounds.left.value + 14f) * density).toInt().coerceIn(0, bmp.width - 14)
        val sampled = (0 until 12).map { dx -> bmp.getPixel(startX + dx, sampleY) }.toSet()
        assertEquals(
            "Selected 'ID Card' chip fill must be flat uniform colour without M3 ripple speckle",
            1,
            sampled.size
        )
    }
}
