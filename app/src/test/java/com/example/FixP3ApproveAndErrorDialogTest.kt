package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.ui.MembersActionErrorDialog
import com.example.ui.theme.LocalMotionConfig
import com.example.ui.theme.MotionConfig
import com.example.ui.theme.SchoolAppTheme
import com.example.util.MembersActionErrorDialogState
import com.example.util.OperationType
import com.example.util.buildMembersActionErrorDialogState
import com.example.util.formatBilingualStepProgressLine
import com.example.util.formatStepProgressLineEn
import com.example.util.formatStepProgressLineHi
import com.example.util.friendlyFirestoreErrorMessage
import com.example.util.wrapFirestoreOperationError
import com.google.firebase.firestore.FirebaseFirestoreException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * FIX-P3 Unit & Compose UI Tests:
 * - Step-aware error formatting in English and Hindi ("Step 2 of 3: saving member" / "चरण 2 / 3: सदस्य सेव करना")
 *   plus the technical line ("<collection path> / <operation>") for approveJoinRequest and all Owner member actions.
 * - Centered error dialog (MembersActionErrorDialog) rendering and dismissal across 320dp/360dp/411dp,
 *   font scales 1.0/1.3/1.5, and light/dark themes.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FixP3ApproveAndErrorDialogTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun formatStepProgressLines_formatsEnglishAndHindiForAllApproveSteps() {
        assertEquals(
            "Step 1 of 3: checking existing member",
            formatStepProgressLineEn(1, 3, "checking existing member")
        )
        assertEquals(
            "चरण 1 / 3: मौजूदा सदस्य की जांच करना",
            formatStepProgressLineHi(1, 3, "मौजूदा सदस्य की जांच करना")
        )

        assertEquals(
            "Step 2 of 3: saving member",
            formatStepProgressLineEn(2, 3, "saving member")
        )
        assertEquals(
            "चरण 2 / 3: सदस्य सेव करना",
            formatStepProgressLineHi(2, 3, "सदस्य सेव करना")
        )

        assertEquals(
            "Step 3 of 3: updating join request",
            formatStepProgressLineEn(3, 3, "updating join request")
        )
        assertEquals(
            "चरण 3 / 3: जॉइन रिक्वेस्ट अपडेट करना",
            formatStepProgressLineHi(3, 3, "जॉइन रिक्वेस्ट अपडेट करना")
        )

        val bilingual = formatBilingualStepProgressLine(
            stepIndex = 2,
            totalSteps = 3,
            stepLabelEn = "saving member",
            stepLabelHi = "सदस्य सेव करना"
        )
        assertTrue(bilingual.contains("Step 2 of 3: saving member"))
        assertTrue(bilingual.contains("चरण 2 / 3: सदस्य सेव करना"))
    }

    @Test
    fun buildMembersActionErrorDialogState_extractsStepInEnglishAndHindiAndTechnicalLine() {
        val rawPermDenied = FirebaseFirestoreException(
            "PERMISSION_DENIED: Missing or insufficient permissions.",
            FirebaseFirestoreException.Code.PERMISSION_DENIED
        )

        // Step 2 of 3: saving member (create)
        val wrappedStep2 = wrapFirestoreOperationError(
            exception = rawPermDenied,
            operationType = OperationType.CREATE,
            path = "organisations/org_sunrise/members/applicant_01dec",
            stepIndex = 2,
            totalSteps = 3,
            stepLabelEn = "saving member",
            stepLabelHi = "सदस्य सेव करना"
        )
        val dialogStep2 = buildMembersActionErrorDialogState(
            error = wrappedStep2,
            actionTitleEn = "Could not approve join request",
            actionTitleHi = "जॉइन रिक्वेस्ट स्वीकृत नहीं हो सकी",
            fallbackActionMessage = "Could not approve join request.",
            defaultStepIndex = 2,
            defaultTotalSteps = 3,
            defaultStepLabelEn = "saving member",
            defaultStepLabelHi = "सदस्य सेव करना",
            defaultPath = "organisations/org_sunrise/members/applicant_01dec",
            defaultOperation = OperationType.WRITE
        )
        assertEquals("Could not approve join request", dialogStep2.titleEn)
        assertEquals("जॉइन रिक्वेस्ट स्वीकृत नहीं हो सकी", dialogStep2.titleHi)
        assertEquals("Step 2 of 3: saving member", dialogStep2.stepProgressEn)
        assertEquals("चरण 2 / 3: सदस्य सेव करना", dialogStep2.stepProgressHi)
        assertEquals("organisations/org_sunrise/members/applicant_01dec / create", dialogStep2.technicalLine)
        assertTrue(dialogStep2.friendlyMessageEn.contains("permission", ignoreCase = true))
        assertTrue(dialogStep2.friendlyMessageHi.contains("अनुमति"))

        // Step 3 of 3: updating join request
        val wrappedStep3 = wrapFirestoreOperationError(
            exception = rawPermDenied,
            operationType = OperationType.UPDATE,
            path = "organisations/org_sunrise/joinRequests/applicant_01dec",
            stepIndex = 3,
            totalSteps = 3,
            stepLabelEn = "updating join request",
            stepLabelHi = "जॉइन रिक्वेस्ट अपडेट करना"
        )
        val dialogStep3 = buildMembersActionErrorDialogState(
            error = wrappedStep3,
            actionTitleEn = "Could not approve join request",
            actionTitleHi = "जॉइन रिक्वेस्ट स्वीकृत नहीं हो सकी",
            fallbackActionMessage = "Could not approve join request.",
            defaultStepIndex = 2,
            defaultTotalSteps = 3,
            defaultStepLabelEn = "saving member",
            defaultStepLabelHi = "सदस्य सेव करना",
            defaultPath = "organisations/org_sunrise/members/applicant_01dec",
            defaultOperation = OperationType.WRITE
        )
        assertEquals("Step 3 of 3: updating join request", dialogStep3.stepProgressEn)
        assertEquals("चरण 3 / 3: जॉइन रिक्वेस्ट अपडेट करना", dialogStep3.stepProgressHi)
        assertEquals("organisations/org_sunrise/joinRequests/applicant_01dec / update", dialogStep3.technicalLine)

        // Friendly message string also contains both step line and technical line
        val friendly = friendlyFirestoreErrorMessage(wrappedStep2, "Could not approve join request.")
        assertTrue("Expected English step in friendly message: $friendly", friendly.contains("Step 2 of 3: saving member"))
        assertTrue("Expected Hindi step in friendly message: $friendly", friendly.contains("चरण 2 / 3: सदस्य सेव करना"))
        assertTrue(
            "Expected technical line in friendly message: $friendly",
            friendly.contains("organisations/org_sunrise/members/applicant_01dec / create")
        )
    }

    @Test
    fun buildMembersActionErrorDialogState_coversRejectUpdatePermissionsRemoveSavedRoleAndInvite() {
        val rawPermDenied = FirebaseFirestoreException(
            "PERMISSION_DENIED: Missing or insufficient permissions.",
            FirebaseFirestoreException.Code.PERMISSION_DENIED
        )

        val actions = listOf(
            wrapFirestoreOperationError(
                rawPermDenied,
                OperationType.UPDATE,
                "organisations/org_1/joinRequests/u_req",
                stepIndex = 1,
                totalSteps = 1,
                stepLabelEn = "rejecting join request",
                stepLabelHi = "जॉइन रिक्वेस्ट अस्वीकार करना"
            ) to ("Step 1 of 1: rejecting join request" to "organisations/org_1/joinRequests/u_req / update"),
            wrapFirestoreOperationError(
                rawPermDenied,
                OperationType.UPDATE,
                "organisations/org_1/members/u_staff",
                stepIndex = 1,
                totalSteps = 1,
                stepLabelEn = "updating member permissions",
                stepLabelHi = "सदस्य अनुमतियां अपडेट करना"
            ) to ("Step 1 of 1: updating member permissions" to "organisations/org_1/members/u_staff / update"),
            wrapFirestoreOperationError(
                rawPermDenied,
                OperationType.DELETE,
                "organisations/org_1/members/u_staff",
                stepIndex = 1,
                totalSteps = 1,
                stepLabelEn = "removing member",
                stepLabelHi = "सदस्य को हटाना"
            ) to ("Step 1 of 1: removing member" to "organisations/org_1/members/u_staff / delete"),
            wrapFirestoreOperationError(
                rawPermDenied,
                OperationType.CREATE,
                "organisations/org_1/savedRoles/role_coord",
                stepIndex = 1,
                totalSteps = 1,
                stepLabelEn = "saving custom role",
                stepLabelHi = "कस्टम रोल सेव करना"
            ) to ("Step 1 of 1: saving custom role" to "organisations/org_1/savedRoles/role_coord / create"),
            wrapFirestoreOperationError(
                rawPermDenied,
                OperationType.CREATE,
                "organisations/org_1/inviteCodes/INV99",
                stepIndex = 1,
                totalSteps = 1,
                stepLabelEn = "creating invite code",
                stepLabelHi = "आमंत्रण कोड बनाना"
            ) to ("Step 1 of 1: creating invite code" to "organisations/org_1/inviteCodes/INV99 / create")
        )

        for ((err, expected) in actions) {
            val (expectedStepEn, expectedTechLine) = expected
            val state = buildMembersActionErrorDialogState(
                error = err,
                actionTitleEn = "Action failed",
                actionTitleHi = "कार्रवाई विफल रही",
                fallbackActionMessage = "Action failed.",
                defaultStepIndex = 1,
                defaultTotalSteps = 1,
                defaultStepLabelEn = "saving",
                defaultStepLabelHi = "सेव करना",
                defaultPath = "organisations/org_1",
                defaultOperation = OperationType.WRITE
            )
            assertEquals(expectedStepEn, state.stepProgressEn)
            assertEquals(expectedTechLine, state.technicalLine)
            assertFalse(state.stepProgressHi.isBlank())
        }
    }

    @Test
    fun membersActionErrorDialog_rendersCenteredWithBilingualStepAndTechnicalLineAndDismisses() {
        var currentWidthDp by mutableStateOf(360.dp)
        var currentFontScale by mutableStateOf(1.0f)
        var isDark by mutableStateOf(false)
        var dialogState by mutableStateOf<MembersActionErrorDialogState?>(
            MembersActionErrorDialogState(
                titleEn = "Could not approve join request",
                titleHi = "जॉइन रिक्वेस्ट स्वीकृत नहीं हो सकी",
                stepProgressEn = "Step 2 of 3: saving member",
                stepProgressHi = "चरण 2 / 3: सदस्य सेव करना",
                friendlyMessageEn = "You do not have permission for this action.",
                friendlyMessageHi = "आपके पास इस कार्य की अनुमति नहीं है।",
                technicalLine = "organisations/org_sunrise/members/applicant_01dec / create"
            )
        )

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(baseDensity.density, fontScale = currentFontScale),
                LocalMotionConfig provides MotionConfig(reduceMotion = true)
            ) {
                SchoolAppTheme(darkTheme = isDark) {
                    Box(
                        modifier = Modifier
                            .width(currentWidthDp)
                            .fillMaxSize()
                    ) {
                        dialogState?.let { state ->
                            MembersActionErrorDialog(
                                state = state,
                                onDismiss = { dialogState = null }
                            )
                        }
                    }
                }
            }
        }

        val matrix = listOf(
            Triple(320.dp, 1.0f, false),
            Triple(360.dp, 1.3f, true),
            Triple(411.dp, 1.5f, false)
        )

        for ((w, scale, dark) in matrix) {
            currentWidthDp = w
            currentFontScale = scale
            isDark = dark
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("members_action_error_dialog").assertIsDisplayed()
            composeRule.onNodeWithTag("members_error_dialog_step_en")
                .performScrollTo()
                .assertIsDisplayed()
                .assertTextContains("Step 2 of 3: saving member")
            composeRule.onNodeWithTag("members_error_dialog_step_hi")
                .performScrollTo()
                .assertIsDisplayed()
                .assertTextContains("चरण 2 / 3: सदस्य सेव करना")
            composeRule.onNodeWithTag("members_error_dialog_friendly_en")
                .performScrollTo()
                .assertIsDisplayed()
                .assertTextContains("You do not have permission for this action.")
            composeRule.onNodeWithTag("members_error_dialog_friendly_hi")
                .performScrollTo()
                .assertIsDisplayed()
                .assertTextContains("आपके पास इस कार्य की अनुमति नहीं है।")
            composeRule.onNodeWithTag("members_error_dialog_tech_line")
                .performScrollTo()
                .assertIsDisplayed()
                .assertTextContains("organisations/org_sunrise/members/applicant_01dec / create")
        }

        // Tap OK button to dismiss the centered dialog
        composeRule.onNodeWithTag("dismiss_members_error_dialog_button")
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()
        assertNull(dialogState)
    }
}
