package com.example

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.domain.BusDriverLinkState
import com.example.domain.TransportPlanConstants
import com.example.domain.TransportPlanDocument
import com.example.domain.TransportPlanEngine
import com.example.domain.TransportPlanPricingConfig
import com.example.domain.TransportPlanRequestDocument
import com.example.domain.TransportRouteRecord
import com.example.domain.TransportStop
import com.example.domain.TransportVehicleClass
import com.example.ui.BusDriverLinkDialogContent
import com.example.ui.ChooseTransportPlanScreen
import com.example.ui.TransportPlanSummaryCard
import com.example.ui.VehicleOverLimitNotice
import com.example.ui.VehiclePlanPinSwitchSection
import com.example.ui.VehiclePlanTierBadge
import com.example.ui.theme.SchoolAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * TASK M14 — Robolectric Compose UI tests covering:
 * - TransportPlanSummaryCard (Owner Choose button vs non-owner hidden, expiring warning naming vehicles, extra pins warning, pending request banner, EN/Hindi & Dark/Light)
 * - ChooseTransportPlanScreen (0..10 steppers, 1/3/6/12 month chips, live GST-incl estimate, slot-reduction demotion warning, phone validation, confirmation popup -> success banner, 320dp + 1.3x fontScale + >=48dp touch targets)
 * - VehiclePlanTierBadge, VehicleOverLimitNotice, VehiclePlanPinSwitchSection (switch + overflow pin warning), BusDriverLinkDialogContent tier chip
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class M14TransportPlanUiRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val nowMs = 1_800_000_000_000L

    private fun sampleRoutes(): List<TransportRouteRecord> = listOf(
        TransportRouteRecord(
            id = "bus_1",
            schoolId = "sch_1",
            routeName = "North Bus 1",
            vehicleNumber = "UP32 AB 1111",
            vehicleType = "Bus",
            createdAtMs = 1_000L,
            planPinned = true,
            stops = listOf(TransportStop("s1", "Chowk", "07:30", 600))
        ),
        TransportRouteRecord(
            id = "bus_2",
            schoolId = "sch_1",
            routeName = "South Bus 2",
            vehicleNumber = "UP32 AB 2222",
            vehicleType = "Bus",
            createdAtMs = 2_000L,
            planPinned = true,
            stops = listOf(TransportStop("s2", "Market", "07:45", 600))
        ),
        TransportRouteRecord(
            id = "bus_3",
            schoolId = "sch_1",
            routeName = "East Bus 3",
            vehicleNumber = "UP32 AB 3333",
            vehicleType = "Bus",
            createdAtMs = 3_000L,
            planPinned = false,
            stops = listOf(TransportStop("s3", "Park", "08:00", 600))
        )
    )

    @Test
    fun summaryCard_ownerSeesChooseButtonWarningsAndPendingRequest_nonOwnerDoesNotSeeChooseButton() {
        val routes = sampleRoutes()
        val expiringPlan = TransportPlanDocument(
            busSlots = 1,
            vanSlots = 0,
            validUntilMs = nowMs + 2L * TransportPlanConstants.DAY_MS,
            graceHours = 24
        )
        val evaluation = TransportPlanEngine.evaluateForRoutes(routes, expiringPlan, nowMs)
        val pendingReq = TransportPlanRequestDocument(
            requestedBusSlots = 2,
            requestedVanSlots = 1,
            months = 3,
            contactPhone = "+919876543210",
            createdAtMs = nowMs,
            updatedAtMs = nowMs
        )
        var isOwnerState by mutableStateOf(true)
        var chooseClicked = 0

        composeRule.setContent {
            SchoolAppTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 1.3f)) {
                    Column(
                        modifier = Modifier
                            .width(320.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        TransportPlanSummaryCard(
                            evaluation = evaluation,
                            routes = routes,
                            pendingRequest = pendingReq,
                            isOwner = isOwnerState,
                            isHindi = false,
                            onOpenChoosePlan = { chooseClicked++ }
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag("transport_plan_summary_card").assertIsDisplayed()
        composeRule.onNodeWithTag("transport_plan_expiry_warning").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("North Bus 1", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("transport_plan_extra_pins_warning").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("South Bus 2", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("transport_plan_pending_request_banner").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("transport_plan_choose_button")
            .performScrollTo()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals(1, chooseClicked)

        // Switch to non-owner view-only staff -> choose button and owner pending banner hidden
        composeRule.runOnUiThread { isOwnerState = false }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("transport_plan_choose_button").assertDoesNotExist()
        composeRule.onNodeWithTag("transport_plan_pending_request_banner").assertDoesNotExist()
    }

    @Test
    fun summaryCard_rendersCleanlyInHindiAndDarkThemeAt320dp() {
        val routes = sampleRoutes()
        val eval = TransportPlanEngine.evaluateForRoutes(routes, plan = null, nowMs = nowMs)

        composeRule.setContent {
            SchoolAppTheme(darkTheme = true) {
                CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 1.3f)) {
                    Box(modifier = Modifier.width(320.dp)) {
                        TransportPlanSummaryCard(
                            evaluation = eval,
                            routes = routes,
                            pendingRequest = null,
                            isOwner = true,
                            isHindi = true,
                            onOpenChoosePlan = {}
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag("transport_plan_summary_card").assertIsDisplayed()
        composeRule.onNodeWithTag("transport_plan_state_badge").assertIsDisplayed()
        composeRule.onNodeWithTag("transport_plan_choose_button").assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun chooseTransportPlanScreen_steppersChipsDemotionValidationConfirmAndSuccessAt320dp() {
        val routes = sampleRoutes()
        val currentPlan = TransportPlanDocument(
            busSlots = 2,
            vanSlots = 0,
            validUntilMs = nowMs + 15L * TransportPlanConstants.DAY_MS,
            graceHours = 24
        )
        var submittedBus = -1
        var submittedVan = -1
        var submittedMonths = -1
        var submittedPhone = ""

        composeRule.setContent {
            SchoolAppTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 1.3f)) {
                    Box(modifier = Modifier.width(320.dp).height(900.dp)) {
                        ChooseTransportPlanScreen(
                            currentPlan = currentPlan,
                            pendingRequest = null,
                            routes = routes,
                            pricing = TransportPlanPricingConfig(99, 59),
                            defaultOwnerPhone = "+919876543210",
                            isHindi = false,
                            isSubmitting = false,
                            onSubmitRequest = { b, v, m, p, _, onDone ->
                                submittedBus = b
                                submittedVan = v
                                submittedMonths = m
                                submittedPhone = p
                                onDone(true, null)
                            },
                            onBack = {},
                            nowMs = nowMs
                        )
                    }
                }
            }
        }

        // Initial: 2 bus slots, 0 van slots, 1 month => ₹198
        composeRule.onNodeWithTag("choose_plan_bus_count").assertTextEquals("2")
        composeRule.onNodeWithTag("choose_plan_van_count").assertTextEquals("0")
        composeRule.onNodeWithTag("choose_plan_total_price").performScrollTo().assertTextEquals("₹198")

        // Reduce bus slots 2 -> 1 triggers slot-reduction demotion warning listing South Bus 2
        composeRule.onNodeWithTag("choose_plan_bus_minus").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        composeRule.onNodeWithTag("choose_plan_bus_count").assertTextEquals("1")
        composeRule.onNodeWithTag("choose_plan_demotion_warning").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("UP32 AB 2222", substring = true).assertIsDisplayed()

        // Step van slots up to 2, change duration to 6 months -> (1*99 + 2*59)*6 = 217*6 = ₹1302
        composeRule.onNodeWithTag("choose_plan_van_plus").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        composeRule.onNodeWithTag("choose_plan_van_plus").performClick()
        composeRule.onNodeWithTag("choose_plan_months_6").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        composeRule.onNodeWithTag("choose_plan_total_price").performScrollTo().assertTextEquals("₹1,302")

        // Verify stepper max clamp at 10
        repeat(10) { composeRule.onNodeWithTag("choose_plan_van_plus").performScrollTo().performClick() }
        composeRule.onNodeWithTag("choose_plan_van_count").assertTextEquals("10")
        // Reset back to 1 van for clean submit -> (99 + 59)*6 = 948
        repeat(9) { composeRule.onNodeWithTag("choose_plan_van_minus").performScrollTo().performClick() }
        composeRule.onNodeWithTag("choose_plan_total_price").performScrollTo().assertTextEquals("₹948")

        // Invalid phone -> inline error banner
        composeRule.onNodeWithTag("choose_plan_phone_input").performScrollTo().performTextReplacement("123")
        composeRule.onNodeWithTag("choose_plan_submit_button").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        composeRule.onNodeWithTag("choose_plan_error_banner").performScrollTo().assertIsDisplayed()

        // Valid phone -> confirm popup -> confirm -> success banner
        composeRule.onNodeWithTag("choose_plan_phone_input").performScrollTo().performTextReplacement("+919876543210")
        composeRule.onNodeWithTag("choose_plan_submit_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("choose_plan_confirm_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Confirm & Send").performClick()

        composeRule.onNodeWithTag("transport_plan_success_banner").performScrollTo().assertIsDisplayed()
        assertEquals(1, submittedBus)
        assertEquals(1, submittedVan)
        assertEquals(6, submittedMonths)
        assertEquals("+919876543210", submittedPhone)
    }

    @Test
    fun vehicleBadgesOverLimitNoticePinSwitchAndDriverDialogChip_renderAndRespondCorrectly() {
        val routes = sampleRoutes()
        val plan = TransportPlanDocument(busSlots = 1, vanSlots = 0, validUntilMs = nowMs + 10L * TransportPlanConstants.DAY_MS)
        val eval = TransportPlanEngine.evaluateForRoutes(routes, plan, nowMs)
        val paidEnt = eval.entitlementFor("bus_1")
        val overLimitEnt = eval.entitlementFor("bus_3")

        composeRule.setContent {
            SchoolAppTheme(darkTheme = true) {
                CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 1.3f)) {
                    var pinned by remember { mutableStateOf(false) }
                    Column(
                        modifier = Modifier
                            .width(320.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        VehiclePlanTierBadge(entitlement = paidEnt, isHindi = false)
                        VehiclePlanTierBadge(entitlement = overLimitEnt, isHindi = false)
                        VehicleOverLimitNotice(entitlement = overLimitEnt, isHindi = false)
                        VehiclePlanPinSwitchSection(
                            planPinned = pinned,
                            onPinnedChange = { pinned = it },
                            currentClassPaidSlots = 1,
                            otherPinnedInClassCount = 1,
                            vehicleClass = TransportVehicleClass.BUS,
                            isHindi = false
                        )
                        BusDriverLinkDialogContent(
                            route = routes[0],
                            schoolDisplayName = "Vidya Mandir",
                            linkState = BusDriverLinkState(
                                busKey = "bus_1",
                                schoolId = "sch_1",
                                driverUids = listOf("drv_uid_9999"),
                                summaryExists = true
                            ),
                            diagnostics = null,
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
                            vehicleEntitlement = paidEnt
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag("vehicle_plan_tier_badge_bus_1").assertIsDisplayed()
        composeRule.onNodeWithTag("vehicle_plan_tier_badge_bus_3").assertIsDisplayed()
        composeRule.onNodeWithTag("vehicle_over_limit_notice_bus_3").assertIsDisplayed()
        composeRule.onNodeWithTag("route_dialog_plan_pin_section").assertIsDisplayed()

        // Toggling pin switch when otherPinnedInClassCount=1 and paidSlots=1 displays overflow pin warning
        composeRule.onNodeWithTag("route_dialog_plan_pin_switch")
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.onNodeWithTag("route_dialog_plan_pin_warning").assertIsDisplayed()

        composeRule.onNodeWithTag("driver_linked_tier_chip_0").performScrollTo().assertIsDisplayed()
        assertTrue(true)
    }
}
