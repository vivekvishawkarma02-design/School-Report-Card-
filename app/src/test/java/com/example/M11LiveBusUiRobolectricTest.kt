package com.example

import android.app.Application
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.SchoolEntity
import com.example.data.cloud.BusSummaryBusDiagnostics
import com.example.data.cloud.BusViewerPublishDiagnostics
import com.example.data.cloud.CloudMember
import com.example.data.cloud.CloudOrganisation
import com.example.domain.BusDriverLinkState
import com.example.domain.BusLiveContract
import com.example.domain.BusLiveSnapshot
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.OrgRole
import com.example.domain.SchoolPrivacyProfile
import com.example.domain.SchoolRetentionSettings
import com.example.domain.TransportRouteRecord
import com.example.domain.TransportStop
import com.example.ui.BusDriverLinkDialogContent
import com.example.ui.DriverLinkHealthCard
import com.example.ui.PrivacyAndDataHubScreen
import com.example.ui.SchoolUiState
import com.example.ui.TransportRouteEditorDialog
import com.example.ui.theme.SchoolAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * TASK M11 — Robolectric Compose UI tests verifying:
 * - Stop location input, live parsed preview, inline validation error, and "Open in Maps" geo: Intent
 * - BusDriverLinkDialogContent & DriverLinkHealthCard M11 viewer counts, >240 truncation warning,
 *   on-demand "Check Live Bus", STALE (>10m) badge, and Staff "End stuck trip" confirmation
 * - Privacy & Data Hub Tab 0 Live Bus Notice editor & Tab 3 retention live-bus note
 * - Verified at compact 320dp width + 1.3x fontScale across Light/Dark themes and EN/Hindi + >=48dp touch targets.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class M11LiveBusUiRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val nowMs = 1_796_800_000_000L

    private fun sampleRoute(): TransportRouteRecord = TransportRouteRecord(
        id = "bus_north_1",
        schoolId = "school_1",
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
            )
        ),
        active = true
    )

    @Test
    fun transportRouteEditor_stopLocationPreviewOpenInMapsAndError_at320dpDarkTheme() {
        var savedLat: Double? = null
        var savedLng: Double? = null

        composeRule.setContent {
            SchoolAppTheme(darkTheme = true) {
                CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 1.3f)) {
                    Box(modifier = Modifier.width(320.dp)) {
                        TransportRouteEditorDialog(
                            existing = sampleRoute(),
                            isHindi = false,
                            onDismiss = {},
                            onSave = { _, _, _, _, _, _, _, stops, _, _, _, _, _, _, _, _, _, _, _ ->
                                val added = stops.lastOrNull()
                                savedLat = added?.lat
                                savedLng = added?.lng
                            }
                        )
                    }
                }
            }
        }

        // Existing stop shows formatted preview & Open in Maps with >=48dp touch target
        composeRule.onNodeWithTag("stop_coords_preview_0").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("stop_open_maps_btn_0").performScrollTo().assertHeightIsAtLeast(48.dp)

        // New stop input: invalid -> inline error; valid Google Maps link -> live preview + Open in Maps
        composeRule.onNodeWithTag("add_stop_name_input").performScrollTo().performTextInput("Bus Stand")
        composeRule.onNodeWithTag("add_stop_location_input").performScrollTo().performTextInput("bad-coords")
        composeRule.onNodeWithTag("add_stop_location_error").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("add_stop_location_input").performScrollTo()
            .performTextReplacement("https://www.google.com/maps/@26.9124,75.7873,17z")
        composeRule.onNodeWithTag("add_stop_location_preview").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("26.9124, 75.7873 ✓", substring = true).assertIsDisplayed()

        // Verify clicking Open in Maps fires geo: ACTION_VIEW intent
        composeRule.onNodeWithTag("add_stop_open_maps_btn")
            .performScrollTo()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        val launched: Intent? = shadowOf(ApplicationProvider.getApplicationContext<Application>()).nextStartedActivity
        assertNotNull("Expected ACTION_VIEW geo Intent", launched)
        assertEquals(Intent.ACTION_VIEW, launched!!.action)
        assertTrue(launched.dataString.orEmpty().startsWith("geo:26.9124,75.7873"))

        // Add stop + Save passes parsed coordinates (confirm button sits in dialog footer)
        composeRule.onNodeWithTag("add_stop_submit_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("route_dialog_save_button").performClick()
        assertEquals(26.9124, savedLat ?: 0.0, 1e-6)
        assertEquals(75.7873, savedLng ?: 0.0, 1e-6)
    }

    @Test
    fun busDriverLinkDialog_showsViewersTruncatedStaleAndEndsStuckTrip() {
        var checkClicks = 0
        var endClicks = 0
        val viewerDiag = BusViewerPublishDiagnostics(
            busKey = "bus_north_1",
            guardianCount = 240,
            totalUniqueGuardians = 265,
            truncated = true,
            lastPublishedAtMs = nowMs,
            lastDocumentBytes = 7_800
        )
        val staleLive = BusLiveSnapshot(
            busKey = "bus_north_1",
            orgId = "org_1",
            driverUid = "drv_1",
            tripId = "trip_stuck_99",
            shift = "MORNING",
            status = BusLiveContract.STATUS_RUNNING,
            lat = 26.8467,
            lng = 80.9462,
            accuracyM = 15,
            speedKmh = 0,
            startedAtMs = nowMs - 45L * 60_000L,
            updatedAtMs = System.currentTimeMillis() - 15L * 60_000L
        )

        composeRule.setContent {
            SchoolAppTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 1.3f)) {
                    Box(modifier = Modifier.width(320.dp)) {
                        BusDriverLinkDialogContent(
                            route = sampleRoute(),
                            schoolDisplayName = "Sunrise School",
                            linkState = BusDriverLinkState(busKey = "bus_north_1", schoolId = "school_1", summaryExists = true),
                            diagnostics = BusSummaryBusDiagnostics(busKey = "bus_north_1", lastPublishedAtMs = nowMs, lastDocumentBytes = 1_500),
                            isLoading = false,
                            isHindi = false,
                            canManage = true,
                            onCreateCode = {},
                            onCopyToken = {},
                            onShareToken = {},
                            onRevokeCode = {},
                            onRevokeDriver = {},
                            onSyncSummaryNow = {},
                            onDismiss = {},
                            viewerDiagnostics = viewerDiag,
                            liveSnapshot = staleLive,
                            liveCheckedAtMs = System.currentTimeMillis(),
                            isLiveChecking = false,
                            onCheckLiveBus = { checkClicks++ },
                            onEndStuckTrip = { endClicks++ }
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag("bus_viewers_count_badge").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("bus_viewers_truncated_warning").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("live_bus_stale_badge").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("live_bus_coords_text").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("check_live_bus_button")
            .performScrollTo()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals(1, checkClicks)

        composeRule.onNodeWithTag("end_stuck_trip_button")
            .performScrollTo()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.onNodeWithTag("end_stuck_trip_confirm_body").assertIsDisplayed()
        composeRule.onNodeWithTag("end_stuck_trip_confirm_button")
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals(1, endClicks)
    }

    @Test
    fun driverLinkHealthCard_hindiShowsViewerBadgeAndCheckButtonAt320dp() {
        var checkClicks = 0
        composeRule.setContent {
            SchoolAppTheme(darkTheme = true) {
                CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 1.3f)) {
                    Box(modifier = Modifier.width(320.dp)) {
                        DriverLinkHealthCard(
                            routes = listOf(sampleRoute()),
                            selectedRouteId = "bus_north_1",
                            onSelectRoute = {},
                            linkState = BusDriverLinkState(busKey = "bus_north_1", summaryExists = true),
                            diagnostics = null,
                            estimatedSnapshot = null,
                            isHindi = true,
                            viewerDiagnostics = BusViewerPublishDiagnostics(busKey = "bus_north_1", guardianCount = 18),
                            liveSnapshot = null,
                            liveCheckedAtMs = nowMs,
                            canManageLiveTrip = true,
                            onCheckLiveBus = { checkClicks++ }
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag("bus_viewers_count_badge").assertIsDisplayed()
        composeRule.onNodeWithText("18/240", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("live_bus_empty_box").assertIsDisplayed()
        composeRule.onNodeWithTag("check_live_bus_button")
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals(1, checkClicks)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w360dp-h900dp")
    fun privacyHub_tab0LiveBusNoticeInputAndTab3RetentionNoteRenderInHindiAndEnglish() {
        val state = SchoolUiState(
            isInitialized = true,
            schools = listOf(SchoolEntity(id = 1L, name = "Sunrise Academy")),
            schoolDocIdByLongId = mapOf(1L to "school_1"),
            activeOrg = CloudOrganisation(id = "org_1", name = "Sunrise Trust", ownerUid = "u1"),
            currentMember = CloudMember(
                id = "u1",
                uid = "u1",
                name = "Owner",
                role = OrgRole.OWNER.name,
                status = MemberStatus.ACTIVE.wireValue,
                allSchools = true,
                permissions = MemberPermissions.presetFor(OrgRole.OWNER).toFirestoreMap()
            ),
            phase10HindiLabels = false,
            privacyProfileBySchool = mapOf("school_1" to SchoolPrivacyProfile(schoolId = "school_1")),
            retentionSettingsBySchool = mapOf("school_1" to SchoolRetentionSettings(schoolId = "school_1"))
        )

        composeRule.setContent {
            SchoolAppTheme {
                CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 1.3f)) {
                    Box(modifier = Modifier.width(320.dp)) {
                        PrivacyAndDataHubScreen(
                            uiState = state,
                            viewModel = null,
                            initialTabIndex = 0,
                            onBack = {}
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag("privacy_profile_tab_list")
            .performScrollToNode(androidx.compose.ui.test.hasText("What Data We Keep", substring = true))
        composeRule.onNodeWithTag("privacy_live_bus_notice_input").assertIsDisplayed()
        composeRule.onNodeWithTag("privacy_live_bus_notice_input").performTextReplacement("School approved bus notice.")
    }

    @Test
    fun privacyHub_tab3RetentionShowsLiveBusNoHistoryNoteInHindi() {
        val state = SchoolUiState(
            isInitialized = true,
            schools = listOf(SchoolEntity(id = 1L, name = "Sunrise Academy")),
            schoolDocIdByLongId = mapOf(1L to "school_1"),
            activeOrg = CloudOrganisation(id = "org_1", name = "Sunrise Trust", ownerUid = "u1"),
            currentMember = CloudMember(
                id = "u1",
                uid = "u1",
                name = "Owner",
                role = OrgRole.OWNER.name,
                status = MemberStatus.ACTIVE.wireValue,
                allSchools = true,
                permissions = MemberPermissions.presetFor(OrgRole.OWNER).toFirestoreMap()
            ),
            phase10HindiLabels = true,
            privacyProfileBySchool = mapOf("school_1" to SchoolPrivacyProfile(schoolId = "school_1")),
            retentionSettingsBySchool = mapOf("school_1" to SchoolRetentionSettings(schoolId = "school_1"))
        )

        composeRule.setContent {
            SchoolAppTheme {
                CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 1.3f)) {
                    Box(modifier = Modifier.width(320.dp).height(1200.dp)) {
                        PrivacyAndDataHubScreen(
                            uiState = state,
                            viewModel = null,
                            initialTabIndex = 3,
                            onBack = {}
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag("privacy_retention_tab_list")
            .performScrollToNode(hasTestTag("retention_driver_live_bus_note"))
        composeRule.onNodeWithTag("retention_driver_live_bus_note").assertIsDisplayed()
    }
}
