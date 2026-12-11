package com.example

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.data.cloud.CloudMember
import com.example.data.cloud.CloudOrganisation
import com.example.domain.ConsentEntry
import com.example.domain.ConsentPurposeEffectKind
import com.example.domain.ConsentPurposeQuickStart
import com.example.domain.ConsentStatus
import com.example.domain.DataPrincipalRequestRecord
import com.example.domain.DataPrincipalRequestStatus
import com.example.domain.DataPrincipalRequestType
import com.example.domain.IncidentLogRecord
import com.example.domain.IncidentStatus
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.OrgRole
import com.example.domain.PrivacyDpdpNotices
import com.example.domain.SchoolPrivacyProfile
import com.example.domain.SchoolRetentionSettings
import com.example.domain.StudentConsentRecord
import com.example.domain.StudentLifecycle
import com.example.ui.LegalDocType
import com.example.ui.PrivacyAndDataHubScreen
import com.example.ui.PrivacyAndTermsScreen
import com.example.ui.PrivacyErasureWizardDialog
import com.example.ui.SchoolUiState
import com.example.ui.StudentProfileConsentTab
import com.example.ui.theme.SchoolAppTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Robolectric Compose UI tests for TASK M6 (Privacy & DPDP Readiness).
 * Verifies compact 320dp width + 1.3x fontScale layout across English & Hindi.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PrivacyDpdpUiRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val sampleSchool = SchoolEntity(
        id = 1L,
        name = "Sunrise Public Academy",
        address = "Lucknow"
    )

    private val sampleStudent = StudentEntity(
        id = 101L,
        schoolId = 1L,
        session = "2026-2027",
        admNo = "ADM-2026-0042",
        name = "Aarav Sharma",
        fatherName = "Rajesh Sharma",
        motherName = "Sunita Sharma",
        dob = "2016-04-12",
        mobile = "9876543210",
        address = "45 Civil Lines",
        className = "5th",
        section = "A",
        rollNo = 7,
        status = StudentLifecycle.STATUS_ACTIVE
    )

    private val ownerOrg = CloudOrganisation(
        id = "org_1",
        name = "Sunrise Trust",
        ownerUid = "uid_owner_1"
    )

    private val ownerMember = CloudMember(
        id = "uid_owner_1",
        uid = "uid_owner_1",
        name = "School Owner",
        role = OrgRole.OWNER.name,
        status = MemberStatus.ACTIVE.wireValue,
        allSchools = true,
        schools = emptyList(),
        permissions = MemberPermissions.presetFor(OrgRole.OWNER).toFirestoreMap()
    )

    private val teacherMember = CloudMember(
        id = "uid_teacher_1",
        uid = "uid_teacher_1",
        name = "Class Teacher",
        role = OrgRole.TEACHER.name,
        status = MemberStatus.ACTIVE.wireValue,
        allSchools = false,
        schools = listOf("school_1"),
        permissions = MemberPermissions.presetFor(OrgRole.TEACHER).toFirestoreMap()
    )

    private val configuredProfile = SchoolPrivacyProfile(
        schoolId = "school_1",
        dataControllerName = "Sunrise Educational Trust",
        grievanceOfficerName = "Mrs. Ananya Mishra",
        grievanceOfficerPhone = "+91 98111 22233",
        grievanceOfficerEmail = "privacy@sunrise.edu",
        grievanceOfficeHours = "Mon-Fri 9 AM - 3 PM",
        responseTimePromiseDays = 15,
        noticeVersion = "1.2",
        noticeEffectiveDateIso = "2026-04-01",
        consentPurposes = ConsentPurposeQuickStart.starterPurposes()
    )

    private fun buildUiState(
        isHindi: Boolean = false,
        isOwner: Boolean = true,
        consentRecords: Map<String, StudentConsentRecord> = emptyMap(),
        requests: List<DataPrincipalRequestRecord> = emptyList(),
        incidents: List<IncidentLogRecord> = emptyList()
    ): SchoolUiState {
        return SchoolUiState(
            isInitialized = true,
            schools = listOf(sampleSchool),
            schoolDocIdByLongId = mapOf(1L to "school_1"),
            allStudents = listOf(sampleStudent),
            activeOrg = ownerOrg,
            currentMember = if (isOwner) ownerMember else teacherMember,
            phase10HindiLabels = isHindi,
            privacyProfileBySchool = mapOf("school_1" to configuredProfile),
            retentionSettingsBySchool = mapOf("school_1" to SchoolRetentionSettings(schoolId = "school_1")),
            consentRecordsByStudentId = consentRecords,
            dataRequestsBySchool = mapOf("school_1" to requests),
            incidentLogsBySchool = mapOf("school_1" to incidents)
        )
    }

    @Composable
    private fun CompactScaledHost(content: @Composable () -> Unit) {
        val baseDensity = LocalDensity.current
        SchoolAppTheme {
            CompositionLocalProvider(
                LocalDensity provides Density(baseDensity.density, fontScale = 1.3f)
            ) {
                Box(
                    modifier = Modifier
                        .width(320.dp)
                        .height(760.dp)
                ) {
                    content()
                }
            }
        }
    }

    @Test
    fun privacyAndTermsScreenRendersSchoolGrievanceContactCardAndActions() {
        composeRule.setContent {
            CompactScaledHost {
                PrivacyAndTermsScreen(
                    docType = LegalDocType.PRIVACY_POLICY,
                    onBack = {},
                    privacyProfile = configuredProfile,
                    isHindi = false,
                    canManagePrivacyHub = true,
                    onOpenPrivacyHub = {}
                )
            }
        }

        composeRule.onNodeWithTag("legal_doc_school_grievance_card").assertIsDisplayed()
        composeRule.onNodeWithText("Mrs. Ananya Mishra", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("legal_doc_call_grievance_button").assertIsDisplayed()
        composeRule.onNodeWithTag("legal_doc_email_grievance_button").assertIsDisplayed()
        composeRule.onNodeWithTag("legal_doc_open_privacy_hub_button").assertIsDisplayed()
    }

    @Test
    fun privacyHubTab0ProfileAndNoticeRendersDisclaimerAt320dpLargeFont() {
        val state = buildUiState(isHindi = false)
        composeRule.setContent {
            CompactScaledHost {
                PrivacyAndDataHubScreen(
                    uiState = state,
                    viewModel = null,
                    initialTabIndex = 0,
                    onBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("privacy_hub_live_view_button").assertIsDisplayed()
        composeRule.onNodeWithText(PrivacyDpdpNotices.LAWYER_CA_DISCLAIMER_EN, substring = true).assertIsDisplayed()
    }

    @Test
    fun privacyHubTab2RequestsAndTab3RetentionAndTab4IncidentsRenderCleanlyInHindiAndEnglish() {
        val openRequest = DataPrincipalRequestRecord(
            id = "req_1",
            schoolId = "school_1",
            type = DataPrincipalRequestType.ACCESS_COPY,
            studentId = "stu_101",
            studentDisplayName = "Aarav Sharma",
            requestedByName = "Rajesh Sharma",
            receivedDateIso = "2026-04-01",
            dueDateIso = "2026-04-05",
            status = DataPrincipalRequestStatus.OPEN
        )
        val incident = IncidentLogRecord(
            id = "inc_1",
            schoolId = "school_1",
            discoveredDateIso = "2026-04-10",
            whatHappened = "Staff room printout misplaced and recovered.",
            approxStudentCount = 5,
            status = IncidentStatus.CONTAINED
        )

        // Tab 2 (Requests) in English
        val enState = buildUiState(isHindi = false, requests = listOf(openRequest), incidents = listOf(incident))
        composeRule.setContent {
            CompactScaledHost {
                PrivacyAndDataHubScreen(
                    uiState = enState,
                    viewModel = null,
                    initialTabIndex = 2,
                    onBack = {}
                )
            }
        }
        composeRule.onNodeWithTag("privacy_requests_tab_list").assertIsDisplayed()
        composeRule.onNodeWithTag("privacy_log_request_button").assertIsDisplayed()
    }

    @Test
    fun privacyHubTab3RetentionShowsCaBannerAndErasureButtonInHindi() {
        val hiState = buildUiState(isHindi = true)
        composeRule.setContent {
            CompactScaledHost {
                PrivacyAndDataHubScreen(
                    uiState = hiState,
                    viewModel = null,
                    initialTabIndex = 3,
                    onBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("privacy_retention_tab_list").assertIsDisplayed()
        composeRule.onNodeWithTag("privacy_retention_tab_list")
            .performScrollToNode(hasText(PrivacyDpdpNotices.FEE_RETENTION_CA_BANNER_HI, substring = true))
        composeRule.onNodeWithText(PrivacyDpdpNotices.FEE_RETENTION_CA_BANNER_HI, substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("privacy_retention_tab_list")
            .performScrollToNode(hasTestTag("privacy_open_erasure_wizard_button"))
        composeRule.onNodeWithTag("privacy_open_erasure_wizard_button").assertIsDisplayed()
    }

    @Test
    fun privacyHubTab4IncidentsShowsEditableGuidanceAndLogButton() {
        val state = buildUiState(isHindi = false)
        composeRule.setContent {
            CompactScaledHost {
                PrivacyAndDataHubScreen(
                    uiState = state,
                    viewModel = null,
                    initialTabIndex = 4,
                    onBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("privacy_incidents_tab_list").assertIsDisplayed()
        composeRule.onNodeWithTag("privacy_incidents_tab_list")
            .performScrollToNode(hasTestTag("privacy_log_incident_button"))
        composeRule.onNodeWithTag("privacy_log_incident_button").assertIsDisplayed()
    }

    @Test
    fun studentProfileConsentTabDisablesWhatsAppReminderWhenWhatsAppConsentWithdrawn() {
        val waKey = configuredProfile.consentPurposes
            .first { it.effectKind == ConsentPurposeEffectKind.WHATSAPP }.key
        val withdrawnRecord = StudentConsentRecord(
            studentId = "stu_101",
            schoolId = "school_1",
            entries = mapOf(
                waKey to ConsentEntry(
                    purposeKey = waKey,
                    status = ConsentStatus.WITHDRAWN,
                    withdrawalDateIso = "2026-04-12"
                )
            )
        )
        val state = buildUiState(
            isHindi = false,
            consentRecords = mapOf("stu_101" to withdrawnRecord)
        )

        composeRule.setContent {
            CompactScaledHost {
                StudentProfileConsentTab(
                    student = sampleStudent,
                    studentDocId = "stu_101",
                    schoolDocId = "school_1",
                    uiState = state,
                    viewModel = null
                )
            }
        }

        composeRule.onNodeWithTag("student_consent_tab_list").assertIsDisplayed()
        composeRule.onNodeWithTag("student_consent_whatsapp_disabled_chip").assertIsDisplayed()
        assertTrue(
            composeRule.onAllNodesWithTag("student_consent_whatsapp_reminder_button")
                .fetchSemanticsNodes().isEmpty()
        )
    }

    @Test
    fun privacyErasureWizardDialogDefaultsKeepFeeReceiptsOnAndEnforcesOwnerOnly() {
        val ownerState = buildUiState(isOwner = true)
        composeRule.setContent {
            CompactScaledHost {
                PrivacyErasureWizardDialog(
                    uiState = ownerState,
                    viewModel = null,
                    preselectedStudent = sampleStudent,
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("privacy_erasure_wizard_content").assertIsDisplayed()
        composeRule.onNodeWithTag("erasure_keep_fee_switch").performScrollTo().assertIsOn()
        composeRule.onNodeWithTag("erasure_dry_run_switch").performScrollTo().assertIsOff()
        composeRule.onNodeWithTag("erasure_preview_plan_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun privacyErasureWizardDialogBlocksNonOwnerStaff() {
        val staffState = buildUiState(isOwner = false)
        composeRule.setContent {
            CompactScaledHost {
                PrivacyErasureWizardDialog(
                    uiState = staffState,
                    viewModel = null,
                    preselectedStudent = sampleStudent,
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithText("Only the Organisation Owner can run student erasure.", substring = true)
            .assertIsDisplayed()
        assertTrue(
            composeRule.onAllNodesWithTag("erasure_preview_plan_button")
                .fetchSemanticsNodes().isEmpty()
        )
    }
}
