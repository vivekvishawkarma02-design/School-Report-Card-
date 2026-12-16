package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.ui.DialogRegistry
import com.example.ui.DialogRegistryEntry
import com.example.ui.DialogRegistryFixtures
import com.example.ui.ModalRegistryKind
import com.example.ui.SchoolViewModel
import com.example.ui.design.DialogActionRowTransparentKey
import com.example.ui.design.DialogSingleSurfaceKey
import com.example.ui.design.ModalScrollInvariantGuard
import com.example.ui.theme.SchoolAppTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Exhaustive Robolectric render sweep for EVERY registered dialog and bottom sheet across
 * standard (360dp, 1.0x, English) and compact high-scale (320dp, 2.0x, Hindi) configurations.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w400dp-h800dp")
class UiDialogAllRenderM7Test {

    @get:Rule
    val composeRule = createComposeRule()

    private fun countVerticalScrollNodes(node: SemanticsNode): Int {
        var count = if (node.config.contains(SemanticsProperties.VerticalScrollAxisRange)) 1 else 0
        node.children.forEach { child ->
            count += countVerticalScrollNodes(child)
        }
        return count
    }
    private fun runRegistryPass(
        widthDp: Int,
        fontScale: Float,
        isHindi: Boolean,
        darkTheme: Boolean,
        entryRange: IntRange? = null
    ) {
        val vmCache = mutableMapOf<Boolean, SchoolViewModel>()
        val vmProvider: (Boolean) -> SchoolViewModel = { hi ->
            vmCache.getOrPut(hi) { DialogRegistryFixtures.buildTestViewModel(hi) }
        }
        val allEntries = DialogRegistry.entries(vmProvider)
        val batch = if (entryRange != null) allEntries.slice(entryRange) else allEntries

        var activeEntry by mutableStateOf<DialogRegistryEntry?>(null)

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(baseDensity.density, fontScale = fontScale)) {
                SchoolAppTheme(darkTheme = darkTheme, reduceMotion = true) {
                    Box(
                        modifier = Modifier
                            .width(widthDp.dp)
                            .fillMaxSize()
                    ) {
                        val current = activeEntry
                        if (current != null) {
                            key(current.id, widthDp, fontScale, isHindi) {
                                current.content(isHindi)
                            }
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()

        val surfaceTags = setOf(
            "glass_dialog_surface",
            "app_dialog_surface",
            "student_add_edit_dialog_surface",
            "quick_reward_opt_in_dialog_surface",
            "glass_sheet_surface",
            "app_bottom_sheet_surface",
            "app_bottom_sheet_root"
        )
        val titleTags = setOf(
            "glass_dialog_title",
            "app_dialog_title",
            "glass_sheet_title",
            "app_bottom_sheet_title",
            "student_add_edit_dialog_title",
            "quick_reward_opt_in_title"
        )
        val actionTags = setOf(
            "glass_dialog_action_row",
            "app_dialog_action_row",
            "register_dialog_action_row",
            "glass_sheet_action_row",
            "app_bottom_sheet_action_row",
            "quick_reward_dialog_action_row",
            "quick_reward_opt_in_watch_btn"
        )

        val failures = mutableListOf<String>()
        for (entry in batch) {
            ModalScrollInvariantGuard.resetForTest()
            activeEntry = entry
            composeRule.waitForIdle()

            if (ModalScrollInvariantGuard.violationCountForTest > 0) {
                failures += "${entry.id}: debug scroll guard triggered (${ModalScrollInvariantGuard.violationCountForTest})"
            }

            val allNodes = composeRule.onAllNodes(
                androidx.compose.ui.test.SemanticsMatcher("any") { true },
                useUnmergedTree = true
            ).fetchSemanticsNodes()

            if (entry.kind != ModalRegistryKind.FULL_SCREEN) {
                val surfaceNode = allNodes.firstOrNull {
                    it.config.getOrNull(SemanticsProperties.TestTag) in surfaceTags ||
                        it.config.getOrNull(DialogSingleSurfaceKey) == true
                }
                if (surfaceNode == null) {
                    failures += "${entry.id}: modal surface node missing"
                } else {
                    val b = surfaceNode.boundsInRoot
                    if (b.width <= 10f || b.height <= 10f) {
                        failures += "${entry.id}: modal surface collapsed ($b)"
                    }
                    val scrollCount = countVerticalScrollNodes(surfaceNode)
                    if (scrollCount > 1) {
                        failures += "${entry.id}: found $scrollCount nested vertical scrollers inside modal surface (expected <= 1)"
                    }
                }

                // Title check (either semantic title tag or expected substring)
                val titleNode = allNodes.firstOrNull {
                    it.config.getOrNull(SemanticsProperties.TestTag) in titleTags
                }
                val expectedTitle = if (isHindi) entry.expectedTitleHi else entry.expectedTitleEn
                val fallbackTitleNode = if (titleNode == null) {
                    allNodes.firstOrNull { n ->
                        n.config.getOrNull(SemanticsProperties.Text)
                            ?.any { it.text.contains(expectedTitle, ignoreCase = true) } == true
                    }
                } else null
                val resolvedTitle = titleNode ?: fallbackTitleNode
                if (resolvedTitle == null) {
                    failures += "${entry.id}: title missing (expected '$expectedTitle')"
                } else if (resolvedTitle.boundsInRoot.height <= 1f || resolvedTitle.boundsInRoot.width <= 1f) {
                    failures += "${entry.id}: title collapsed (${resolvedTitle.boundsInRoot})"
                }

                // Action row check for dialog types (sheets without footers naturally have no footer action row)
                if (entry.kind != ModalRegistryKind.BOTTOM_SHEET) {
                    val actionNode = allNodes.firstOrNull {
                        it.config.getOrNull(SemanticsProperties.TestTag) in actionTags ||
                            it.config.getOrNull(DialogActionRowTransparentKey) == true
                    }
                    if (actionNode == null) {
                        failures += "${entry.id}: action row missing"
                    } else if (actionNode.boundsInRoot.height <= 1f || actionNode.boundsInRoot.width <= 1f) {
                        failures += "${entry.id}: action row collapsed (${actionNode.boundsInRoot})"
                    }
                }
            }

            activeEntry = null
            composeRule.waitForIdle()
        }

        assertTrue(
            "Modal render failures (width=${widthDp}dp, fontScale=$fontScale, isHindi=$isHindi):\n${failures.joinToString("\n")}",
            failures.isEmpty()
        )
    }

    @Test
    fun renderAllRegisteredDialogsAndSheets_360dp_1x_english_batch1() {
        val total = DialogRegistry.entries { DialogRegistryFixtures.buildTestViewModel(it) }.size
        assertTrue("Expected > 100 dialogs & sheets registered, got $total", total >= 100)
        runRegistryPass(widthDp = 360, fontScale = 1.0f, isHindi = false, darkTheme = false, entryRange = 0 until (total / 2))
    }

    @Test
    fun renderAllRegisteredDialogsAndSheets_360dp_1x_english_batch2() {
        val total = DialogRegistry.entries { DialogRegistryFixtures.buildTestViewModel(it) }.size
        runRegistryPass(widthDp = 360, fontScale = 1.0f, isHindi = false, darkTheme = false, entryRange = (total / 2) until total)
    }

    @Test
    fun renderAllRegisteredDialogsAndSheets_320dp_2x_hindi_batch1() {
        val total = DialogRegistry.entries { DialogRegistryFixtures.buildTestViewModel(it) }.size
        runRegistryPass(widthDp = 320, fontScale = 2.0f, isHindi = true, darkTheme = true, entryRange = 0 until (total / 2))
    }

    @Test
    fun renderAllRegisteredDialogsAndSheets_320dp_2x_hindi_batch2() {
        val total = DialogRegistry.entries { DialogRegistryFixtures.buildTestViewModel(it) }.size
        runRegistryPass(widthDp = 320, fontScale = 2.0f, isHindi = true, darkTheme = true, entryRange = (total / 2) until total)
    }
}
