package com.example

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.data.cloud.BusSummaryBusDiagnostics
import com.example.data.cloud.BusSummaryTriggerEvent
import com.example.domain.BuiltBusSummary
import com.example.domain.BusDriverLinkState
import com.example.domain.BusSummaryTrigger
import com.example.domain.DriverLinkCodeRecord
import com.example.domain.TransportRouteRecord
import com.example.domain.TransportStop
import com.example.ui.BusDriverLinkDialogContent
import com.example.ui.DriverLinkHealthCard
import com.example.ui.theme.SchoolAppTheme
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
class DriverLinkUiRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val nowMs = System.currentTimeMillis()

    private fun sampleRoute(active: Boolean = true): TransportRouteRecord = TransportRouteRecord(
        id = "bus_north_1",
        schoolId = "sch_1",
        routeName = "North Bus 1",
        vehicleNumber = "UP32 AB 1234",
        driverName = "Ramesh Kumar",
        driverPhone = "9876543210",
        stops = listOf(TransportStop("s1", "Station Chowk", "07:30", 600)),
        active = active
    )

    private fun sampleCode(code: String = "D7M2P9QX"): DriverLinkCodeRecord = DriverLinkCodeRecord(
        code = code,
        orgId = "org_1",
        schoolId = "sch_1",
        busKey = "bus_north_1",
        expiresAtMs = nowMs + 7 * 86_400_000L,
        usesLeft = 1,
        maxUses = 1,
        revoked = false,
        createdBy = "owner_1",
        createdAtMs = nowMs
    )

    @Test
    fun busDriverLinkDialog_320dp_130pctFont_rendersAndHandlesActions() {
        var createdCount = 0
        var copiedCode = ""
        var sharedCode = ""
        var revokedCode = ""
        var revokedDriverUid = ""
        var syncedCount = 0

        val linkState = BusDriverLinkState(
            busKey = "bus_north_1",
            schoolId = "sch_1",
            driverUids = listOf("driver_uid_secret_3456"),
            activeCodes = listOf(sampleCode()),
            summaryExists = true,
            summaryStatus = "ACTIVE",
            updatedAtMs = nowMs,
            publishedAtMs = nowMs,
            estimatedBytes = 1_450,
            truncated = false
        )
        val diag = BusSummaryBusDiagnostics(
            busKey = "bus_north_1",
            lastPublishedAtMs = nowMs,
            lastDocumentBytes = 1_450,
            lastTruncated = false,
            linkedDriverCount = 1,
            recentTriggers = listOf(
                BusSummaryTriggerEvent(
                    trigger = BusSummaryTrigger.ROUTE_OR_STOP_EDIT,
                    outcome = "WRITTEN",
                    timestampMs = nowMs,
                    documentBytes = 1_450,
                    truncated = false
                )
            )
        )

        composeRule.setContent {
            SchoolAppTheme {
                CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 1.3f)) {
                    Box(modifier = Modifier.width(320.dp)) {
                        BusDriverLinkDialogContent(
                            route = sampleRoute(),
                            schoolDisplayName = "Sunrise Public School",
                            linkState = linkState,
                            diagnostics = diag,
                            isLoading = false,
                            isHindi = false,
                            canManage = true,
                            onCreateCode = { createdCount++ },
                            onCopyToken = { copiedCode = it.code },
                            onShareToken = { sharedCode = it.code },
                            onRevokeCode = { revokedCode = it },
                            onRevokeDriver = { revokedDriverUid = it },
                            onSyncSummaryNow = { syncedCount++ },
                            onDismiss = {}
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag("driver_link_count_badge").assertIsDisplayed()
        composeRule.onNodeWithText("1/2", substring = true).assertIsDisplayed()
        // Full UID must NEVER appear in the UI — only last-4 tail mask "…3456"
        composeRule.onNodeWithTag("driver_linked_row_0").assertIsDisplayed()
        composeRule.onNodeWithText("…3456", substring = true).assertIsDisplayed()
        assertFalse(
            runCatching {
                composeRule.onNodeWithText("driver_uid_secret_3456", substring = true).fetchSemanticsNode()
            }.isSuccess
        )

        composeRule.onNodeWithTag("driver_active_code_card_0").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("driver_code_copy_btn_0").performScrollTo().performClick()
        assertEquals("D7M2P9QX", copiedCode)

        composeRule.onNodeWithTag("driver_code_share_btn_0").performScrollTo().performClick()
        assertEquals("D7M2P9QX", sharedCode)

        composeRule.onNodeWithTag("driver_create_code_button").performScrollTo().performClick()
        assertEquals(1, createdCount)

        composeRule.onNodeWithTag("driver_sync_summary_button").performScrollTo().performClick()
        assertEquals(1, syncedCount)

        // Revoke code via confirmation dialog
        composeRule.onNodeWithTag("driver_code_revoke_btn_0").performScrollTo().performClick()
        composeRule.onNodeWithText("Revoke").performClick()
        assertEquals("D7M2P9QX", revokedCode)

        // Revoke driver via confirmation dialog
        composeRule.onNodeWithTag("driver_revoke_btn_0").performScrollTo().performClick()
        composeRule.onNodeWithText("Revoke").performClick()
        assertEquals("driver_uid_secret_3456", revokedDriverUid)
    }

    @Test
    fun busDriverLinkDialog_hindi_disablesCreateWhenAtDriverCap() {
        val fullState = BusDriverLinkState(
            busKey = "bus_north_1",
            schoolId = "sch_1",
            driverUids = listOf("d_one_1111", "d_two_2222"),
            activeCodes = emptyList(),
            summaryExists = true
        )

        composeRule.setContent {
            SchoolAppTheme {
                CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 1.3f)) {
                    Box(modifier = Modifier.width(320.dp)) {
                        BusDriverLinkDialogContent(
                            route = sampleRoute(active = true),
                            schoolDisplayName = "सूर्योदय विद्यालय",
                            linkState = fullState,
                            diagnostics = null,
                            isLoading = false,
                            isHindi = true,
                            canManage = true,
                            onCreateCode = {},
                            onCopyToken = {},
                            onShareToken = {},
                            onRevokeCode = {},
                            onRevokeDriver = {},
                            onSyncSummaryNow = {},
                            onDismiss = {}
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag("driver_link_count_badge").assertIsDisplayed()
        composeRule.onNodeWithText("2/2", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("driver_create_code_button")
            .performScrollTo()
            .assertIsNotEnabled()
    }

    @Test
    fun driverLinkHealthCard_hindiAndEnglish_rendersDiagnosticsSafelyAt320dp() {
        var syncClicked = false
        val diag = BusSummaryBusDiagnostics(
            busKey = "bus_north_1",
            lastPublishedAtMs = nowMs,
            lastDocumentBytes = 2_048,
            lastTruncated = true,
            linkedDriverCount = 2,
            recentTriggers = listOf(
                BusSummaryTriggerEvent(BusSummaryTrigger.STUDENT_LEFT_OR_ARCHIVE, "WRITTEN", nowMs, 2_048, true),
                BusSummaryTriggerEvent(BusSummaryTrigger.VEHICLE_DOC_EDIT, "SKIPPED_UNCHANGED", nowMs - 5_000, 2_048, true)
            )
        )
        val est = BuiltBusSummary(
            busKey = "bus_north_1",
            orgId = "org_1",
            schoolId = "sch_1",
            status = "ACTIVE",
            summaryHash = "0123456789abcdef0123456789abcdef",
            truncated = true,
            estimatedBytes = 2_048,
            routeCount = 1,
            stopCount = 1,
            studentCount = 4,
            payload = emptyMap()
        )

        composeRule.setContent {
            SchoolAppTheme {
                CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 1.3f)) {
                    Box(
                        modifier = Modifier
                            .width(320.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        DriverLinkHealthCard(
                            routes = listOf(sampleRoute()),
                            selectedRouteId = "bus_north_1",
                            onSelectRoute = {},
                            linkState = BusDriverLinkState(
                                busKey = "bus_north_1",
                                driverUids = listOf("d1", "d2"),
                                summaryExists = true,
                                publishedAtMs = nowMs,
                                estimatedBytes = 2_048,
                                truncated = true
                            ),
                            diagnostics = diag,
                            estimatedSnapshot = est,
                            isHindi = true,
                            onSyncSelectedBus = { syncClicked = true }
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag("driver_link_health_card").assertIsDisplayed()
        composeRule.onNodeWithText("ड्राइवर-लिंक जाँच").assertIsDisplayed()
        composeRule.onNodeWithTag("driver_link_health_size").assertIsDisplayed()
        composeRule.onNodeWithText("दस्तावेज़ आकार: 2.0 KB", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("driver_link_health_truncated").assertIsDisplayed()
        composeRule.onNodeWithText("हाँ", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("driver_link_health_driver_count").assertIsDisplayed()
        composeRule.onNodeWithText("2/2", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("driver_link_health_triggers").assertIsDisplayed()
        composeRule.onNodeWithTag("driver_link_health_sync_btn").performScrollTo().performClick()
        assertTrue(syncClicked)
    }
}
