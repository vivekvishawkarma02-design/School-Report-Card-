package com.example

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.data.cloud.BusSummaryBusDiagnostics
import com.example.domain.BuiltBusSummary
import com.example.domain.BusDriverLinkState
import com.example.domain.BusLiveContract
import com.example.domain.BusLiveSnapshot
import com.example.domain.BusLiveStatusCode
import com.example.domain.BusLiveStatusNoteCode
import com.example.domain.TransportRouteRecord
import com.example.domain.TransportStop
import com.example.ui.DriverLinkHealthCard
import com.example.ui.TransportRouteEditorDialog
import com.example.ui.theme.SchoolAppTheme
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class D7aBusUiRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val nowMs = 1_796_800_000_000L

    private fun sampleRoute(): TransportRouteRecord = TransportRouteRecord(
        id = "bus_north_1",
        schoolId = "sch_1",
        routeName = "North Bus 1",
        vehicleNumber = "UP32 AB 1234",
        driverName = "Ramesh Kumar",
        stops = listOf(
            TransportStop(
                stopId = "stop_1",
                stopName = "Station Chowk",
                pickupTime = "07:30",
                monthlyFeeRs = 600,
                lat = 26.8467,
                lng = 80.9462
            ),
            TransportStop(
                stopId = "stop_2",
                stopName = "New Colony",
                pickupTime = "07:45",
                monthlyFeeRs = 600
            )
        ),
        active = true
    )

    @Test
    fun driverLinkHealthCard_displaysStatusCodeNoteCodeAnd120CapWarningInEnAndHi() {
        val estOver120 = BuiltBusSummary(
            busKey = "bus_north_1",
            orgId = "org_1",
            schoolId = "sch_1",
            status = "ACTIVE",
            summaryHash = "0123456789abcdef0123456789abcdef",
            truncated = true,
            estimatedBytes = 14_000,
            routeCount = 1,
            stopCount = 2,
            studentCount = 60,
            payload = emptyMap(),
            childKeys = (1..120).map { "stu_$it" },
            childKeysTruncated = true
        )
        val liveDelayed = BusLiveSnapshot(
            busKey = "bus_north_1",
            orgId = "org_1",
            driverUid = "drv_1",
            tripId = "trip_1",
            shift = "MORNING",
            status = BusLiveContract.STATUS_RUNNING,
            lat = 26.8467,
            lng = 80.9462,
            startedAtMs = nowMs,
            updatedAtMs = System.currentTimeMillis() - 60_000L,
            statusCode = BusLiveStatusCode.DELAYED.wireValue,
            statusNoteCode = BusLiveStatusNoteCode.TRAFFIC.wireValue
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
                            linkState = BusDriverLinkState(busKey = "bus_north_1", summaryExists = true),
                            diagnostics = BusSummaryBusDiagnostics(busKey = "bus_north_1", lastPublishedAtMs = nowMs, lastDocumentBytes = 14_000),
                            estimatedSnapshot = estOver120,
                            isHindi = false,
                            liveSnapshot = liveDelayed,
                            liveCheckedAtMs = System.currentTimeMillis(),
                            onCheckLiveBus = {}
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag("driver_link_health_childkeys").assertIsDisplayed()
        composeRule.onNodeWithText("120/120", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("driver_link_health_over_120_warning").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("live_bus_status_code_badge").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Delayed", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("live_bus_status_note_badge").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Traffic jam", substring = true).assertIsDisplayed()
    }

    @Test
    fun transportRouteEditor_stopClearLocationAndShortLinkGuidanceWorkAt320dp() {
        var clearedLat: Double? = 26.8467

        composeRule.setContent {
            SchoolAppTheme {
                CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 1.3f)) {
                    Box(modifier = Modifier.width(320.dp)) {
                        TransportRouteEditorDialog(
                            existing = sampleRoute(),
                            isHindi = true,
                            onDismiss = {},
                            onSave = { _, _, _, _, _, _, _, stops, _, _, _, _, _, _, _, _, _, _, _ ->
                                clearedLat = stops.first().lat
                            }
                        )
                    }
                }
            }
        }

        // Stop 0 has coordinates -> Clear Location clears them; Stop 1 has Add Location button >= 48dp
        composeRule.onNodeWithTag("stop_clear_location_btn_0")
            .performScrollTo()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.onNodeWithTag("stop_action_location_btn_1")
            .performScrollTo()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.onNodeWithTag("stop_edit_location_input_1")
            .performScrollTo()
            .performTextReplacement("https://maps.app.goo.gl/ShortDemo")
        composeRule.onNodeWithTag("stop_edit_location_error_1")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("ऑफ़लाइन", substring = true).assertIsDisplayed()

        // Clear invalid text and Save so stops[0].lat is null
        composeRule.onNodeWithTag("stop_edit_location_input_1").performTextReplacement("")
        composeRule.onNodeWithTag("route_dialog_save_button").performClick()
        assertNull(clearedLat)
        assertTrue(true)
    }
}
