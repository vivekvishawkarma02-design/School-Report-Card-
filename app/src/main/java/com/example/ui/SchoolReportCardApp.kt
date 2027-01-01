package com.example.ui

import android.app.Application
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ads.AdMobController
import com.example.ads.findActivityOrNull
import com.example.data.AppDatabase
import com.example.data.ReportCardRepository
import com.example.data.cloud.FirestoreProvider
import com.example.data.cloud.GoogleAuthHelper
import com.example.data.cloud.NetworkConnectivityMonitor
import com.example.data.cloud.OfflinePrefsStore
import com.example.data.cloud.OrgAcademicRepository
import com.example.data.cloud.OrgCloudRepository
import com.example.data.cloud.TeachersAndSetupRepository
import com.example.data.cloud.LeavesAndSubstitutionsRepository
import com.example.data.cloud.TeacherAttendanceAndScopeRepository
import com.example.data.cloud.StudentAttendanceRepository
import com.example.data.cloud.TimetableRepository
import com.example.data.cloud.authStateFlow
import com.example.util.FirebaseNotConfiguredScreen
import com.example.util.LastCrashReportScreen
import com.example.util.StartupSafetyManager
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth

object AppRoutes {
    const val ROUTE_DASHBOARD = "dashboard"
    const val ROUTE_SECTION_STUDENTS = "section_students"
    const val ROUTE_SECTION_ACADEMICS = "section_academics"
    const val ROUTE_SECTION_FINANCE = "section_finance"
    const val ROUTE_SECTION_MANAGE = "section_manage"
    const val ROUTE_MARKS = "marks"
    const val ROUTE_REPORTS = "reports"
    const val ROUTE_MEMBERS = "members"
    const val ROUTE_SETTINGS = "settings"
    const val ROUTE_COSCHOLASTIC = "coscholastic"
    const val ROUTE_SCHOOLS = "schools"
    const val ROUTE_TEACHER_PROFILE = "teacher_profile"
    const val ROUTE_TEACHERS = "teachers_and_assignments"
    const val ROUTE_TIMETABLE = "timetable"
    const val ROUTE_PENDING_MARKS = "pending_marks"
    const val ROUTE_WORKLOAD_REPORT = "workload_report"
    const val ROUTE_TEACHER_ATTENDANCE = "teacher_attendance"
    const val ROUTE_STUDENT_ATTENDANCE = "student_attendance"
    const val ROUTE_STUDENT_REGISTER = "student_register"
    const val ROUTE_FEE_MANAGEMENT = "fee_management"
    const val ROUTE_CERTIFICATES = "certificates"
    const val ROUTE_CASH_BOOK = "cash_book"
    const val ROUTE_ENQUIRY = "enquiry"
    const val ROUTE_EXAMS = "exams"
    const val ROUTE_MY_EXAM_DUTIES = "my_exam_duties"
    const val ROUTE_STOCK = "stock"
    const val ROUTE_TRANSPORT = "transport"
    const val ROUTE_SALARY = "salary"
    const val ROUTE_SESSION_PROMOTION = "session_promotion"
    const val ROUTE_BULK_IMPORT = "bulk_import"
    const val ROUTE_BACKUP_EXPORT = "backup_export"
    const val ROUTE_RESULT_ANALYSIS = "result_analysis"
    const val ROUTE_CLASS_DIARY = "phase18_class_diary"
    const val ROUTE_BIRTHDAYS = "phase18_birthdays"
    const val ROUTE_STUDENT_REMARKS = "phase19_student_remarks"
    const val ROUTE_GATE_PASS = "phase19_gate_pass"
    const val ROUTE_SCHOOL_SUBSCRIPTION = "phase16_school_subscription"
    const val ROUTE_SETTINGS_SCHOOL_PROFILE = "settings_school_profile"
    const val ROUTE_SETTINGS_ACADEMIC_YEAR = "settings_academic_year"
    const val ROUTE_SETTINGS_CLASSES_SUBJECTS = "settings_classes_subjects"
    const val ROUTE_SETTINGS_MEMBERS = "settings_members_permissions"
    const val ROUTE_SETTINGS_FEES_MONEY = "settings_fees_money"
    const val ROUTE_SETTINGS_EXAMS_REPORTS = "settings_exams_reports"
    const val ROUTE_SETTINGS_APPEARANCE = "settings_appearance"
    const val ROUTE_SETTINGS_DATA_ACCOUNT = "settings_data_account"
    const val ROUTE_STUDENT_PROFILE = "student_profile"
    const val ROUTE_FEE_REGISTER = "fee_register"
    const val ROUTE_MARKSHEET_REGISTER = "marksheet_register"
    const val ROUTE_UDISE_EXPORT = "udise_export"
    const val ROUTE_FEE_POLICY_RULES = "fee_policy_rules"
    const val ROUTE_PRIVACY_DATA_HUB = "privacy_data_hub"
    const val ROUTE_CURRICULUM = "curriculum_tracker"
    const val ROUTE_LIBRARY = "library_module"
    const val ROUTE_MESSENGER = "suite_messenger"
    const val ROUTE_AI_HELPER = "suite_ai_helper"
    const val ROUTE_USER_PROFILE = "suite_user_profile"
    const val ROUTE_INBOX_DESK = "suite_inbox_desk"
    const val ROUTE_AI_PAPER_STUDIO = "suite_ai_paper_studio"
    const val ROUTE_STUDY_ROUTE_TOOLS = "suite_study_route_tools"
    const val ROUTE_UPI_QR_DESK = "suite_upi_qr_desk"
    const val ROUTE_OWNER_SUITE_CONTROLS = "suite_owner_suite_controls"
    const val ROUTE_LOCAL_ARCHIVE_3YR = "suite_local_archive_3yr"
    const val ROUTE_ERP_TOOLS = "suite_erp_tools"
}

private enum class OnboardingSubScreen {
    PICKER,
    CREATE_ORG,
    JOIN_ORG
}

/**
 * Root multi-tenant gate:
 * 0) Startup safety: show previous uncaught crash report if present; if FirebaseApp.getApps(context).isEmpty(),
 *    show FirebaseNotConfiguredScreen without touching Firebase.auth or Firestore.
 * 1) Signed out -> ONLY AuthScreen (zero Firestore listeners, zero data screens reachable).
 * 2) Signed in -> OrgSessionHost (keyed by user.uid) -> Org Picker / Create / Join / Waiting.
 * 3) Selected Org -> OrganisationWorkspace (keyed by "${user.uid}_$orgId") -> Teacher Onboarding or App.
 */
@Composable
fun SchoolReportCardApp() {
    val context = LocalContext.current
    remember(context) {
        StartupSafetyManager.installGlobalExceptionHandler(context)
        true
    }

    var lastCrashTrace by remember(context) {
        mutableStateOf(StartupSafetyManager.readLastCrashStackTrace(context))
    }

    val activeCrashTrace = lastCrashTrace
    if (!activeCrashTrace.isNullOrBlank()) {
        LastCrashReportScreen(
            stackTrace = activeCrashTrace,
            onDismiss = {
                StartupSafetyManager.clearLastCrashStackTrace(context)
                lastCrashTrace = null
            }
        )
        return
    }

    val isFirebaseConfigured = remember(context) {
        !FirebaseApp.getApps(context).isEmpty()
    }
    if (!isFirebaseConfigured) {
        FirebaseNotConfiguredScreen()
        return
    }

    val auth = remember { Firebase.auth }
    val currentUser by remember(auth) { auth.authStateFlow() }
        .collectAsStateWithLifecycle(initialValue = auth.currentUser)

    var viewingLegalDoc by remember { mutableStateOf<LegalDocType?>(null) }

    val activeLegalDoc = viewingLegalDoc
    if (activeLegalDoc != null) {
        com.example.ui.designsystem.StatusBarScrimHost(modifier = Modifier.fillMaxSize()) {
            PrivacyAndTermsScreen(
                docType = activeLegalDoc,
                onBack = { viewingLegalDoc = null },
                isHindi = remember(context) { OfflinePrefsStore(context.applicationContext).getHindiLabelsEnabled() },
                modifier = Modifier.fillMaxSize()
            )
        }
        return
    }

    val user = currentUser
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val rootConnectivity = remember(context.applicationContext) {
        NetworkConnectivityMonitor(context.applicationContext)
    }
    val rootIsOnline by rootConnectivity.isOnline.collectAsStateWithLifecycle(
        initialValue = rootConnectivity.isCurrentlyOnline()
    )
    var verificationRefreshTick by remember(user?.uid) { mutableStateOf(0) }

    val needsEmailVerification = user != null && remember(user.uid, user.isEmailVerified, verificationRefreshTick) {
        GoogleAuthHelper.requiresEmailVerification(Firebase.auth.currentUser ?: user)
    }
    LaunchedEffect(user, needsEmailVerification) {
        com.example.ads.AdTriggers.setLoginOrConsentShowing(user == null || needsEmailVerification)
    }

    com.example.ui.designsystem.StatusBarScrimHost(modifier = Modifier.fillMaxSize()) {
        if (user == null) {
            AuthScreen(
                isOnline = rootIsOnline,
                onOpenLegalDoc = { viewingLegalDoc = it },
                modifier = Modifier.fillMaxSize()
            )
        } else if (needsEmailVerification) {
            EmailVerificationGateScreen(
                email = user.email.orEmpty(),
                isOnline = rootIsOnline,
                onVerified = { verificationRefreshTick++ },
                onSignOutClick = {
                    GoogleAuthHelper.signOutAndClearLocalCache(
                        context = context,
                        credentialManager = credentialManager,
                        scope = scope
                    )
                },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            key(user.uid) {
                AuthenticatedSessionHost(
                    user = user,
                    onOpenLegalDoc = { viewingLegalDoc = it }
                )
            }
        }
    }
}

@Composable
private fun AuthenticatedSessionHost(
    user: FirebaseUser,
    onOpenLegalDoc: (LegalDocType) -> Unit
) {
    val context = LocalContext.current
    val appContext = context.applicationContext as Application
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val connectivityMonitor = remember(appContext) { NetworkConnectivityMonitor(appContext) }
    val offlinePrefs = remember(appContext) { OfflinePrefsStore(appContext) }
    val orgRepo = remember(appContext, connectivityMonitor) {
        OrgCloudRepository(
            dbProvider = { FirestoreProvider.getDatabase(appContext) },
            isOnlineProvider = { connectivityMonitor.isCurrentlyOnline() }
        )
    }
    val academicRepo = remember(orgRepo) { OrgAcademicRepository(orgRepo) }
    val teachersSetupRepo = remember(orgRepo) { TeachersAndSetupRepository(orgRepo) }
    val timetableRepo = remember(orgRepo) { TimetableRepository(orgRepo) }
    val leavesSubsRepo = remember(orgRepo) { LeavesAndSubstitutionsRepository(orgRepo) }
    val teacherAttendanceRepo = remember(orgRepo) { TeacherAttendanceAndScopeRepository(orgRepo) }
    val studentAttendanceRepo = remember(orgRepo) { StudentAttendanceRepository(orgRepo) }
    val localRepo = remember(appContext) {
        ReportCardRepository(
            daoProvider = { AppDatabase.getInstance(appContext).reportCardDao() },
            hasLocalDatabaseProvider = { appContext.getDatabasePath(AppDatabase.DB_NAME).exists() },
            clearAllTablesProvider = { AppDatabase.clearAllTablesIfPresent(appContext) }
        )
    }

    val sessionViewModel: OrgSessionViewModel = viewModel(
        key = "org_session_${user.uid}",
        factory = OrgSessionViewModel.provideFactory(
            currentUserId = user.uid,
            orgRepo = orgRepo,
            localRepo = localRepo,
            connectivityMonitor = connectivityMonitor,
            offlinePrefs = offlinePrefs
        )
    )
    val sessionState by sessionViewModel.state.collectAsStateWithLifecycle()
    val sessionAdsUiState by sessionViewModel.adsUiState.collectAsStateWithLifecycle()
    val sessionFeedbackController = remember(sessionViewModel) {
        com.example.ui.feedback.FeedbackController(scope = scope)
    }
    val hostActivity = remember(context) { context.findActivityOrNull() }
    val appLockController = com.example.LocalAppLockController.current
    val appLockState = if (appLockController != null) {
        val observed by appLockController.uiState.collectAsStateWithLifecycle()
        observed
    } else {
        com.example.util.AppLockUiState()
    }

    val foregroundResumeEpoch by com.example.ads.AdTriggers.foregroundResumeEpoch.collectAsStateWithLifecycle()
    val isConsentFormShowing by AdMobController.isConsentFormShowing.collectAsStateWithLifecycle()
    val isPdfOrExportShowing by com.example.ads.AdTriggers.isPdfOrExportShowing.collectAsStateWithLifecycle()
    val isLoginOrConsentShowing by com.example.ads.AdTriggers.isLoginOrConsentShowing.collectAsStateWithLifecycle()

    LaunchedEffect(
        sessionState.isOnline,
        sessionAdsUiState.effectiveSubscription.suppressesAllAds,
        appLockState.isLocked
    ) {
        if (!appLockState.isLocked &&
            sessionState.isOnline &&
            !sessionAdsUiState.effectiveSubscription.suppressesAllAds
        ) {
            AdMobController.gatherConsentAndInitializeIfAllowed(
                activity = hostActivity,
                isOnline = true,
                unitIds = sessionAdsUiState.unitIds
            )
        }
    }

    LaunchedEffect(
        sessionState.isOnline,
        sessionAdsUiState.canRequestAdsFromConsent,
        appLockState.isLocked,
        foregroundResumeEpoch
    ) {
        if (!appLockState.isLocked &&
            sessionState.isOnline &&
            sessionAdsUiState.canRequestAdsFromConsent
        ) {
            com.example.ads.AdTriggers.onColdStartAppOpenOpportunity(
                activity = hostActivity,
                context = appContext,
                prefs = offlinePrefs,
                remoteConfig = sessionAdsUiState.remoteConfig,
                unitIds = sessionAdsUiState.unitIds,
                isOnline = sessionState.isOnline,
                canRequestAdsFromConsent = sessionAdsUiState.canRequestAdsFromConsent,
                isAppLocked = appLockState.isLocked,
                rewardedState = sessionAdsUiState.rewardedState,
                serverNowMs = sessionAdsUiState.serverNowMs,
                isParentFlow = false,
                isForegroundResume = foregroundResumeEpoch > 0,
                isPdfOrExportShowing = isPdfOrExportShowing,
                isLoginOrConsentShowing = isLoginOrConsentShowing || isConsentFormShowing
            )
        }
    }

    var subScreen by remember { mutableStateOf(OnboardingSubScreen.PICKER) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }
    var isDeletingAccount by remember { mutableStateOf(false) }
    var deleteAccountError by remember { mutableStateOf<String?>(null) }
    var jumpToMembersTrigger by remember { mutableStateOf(0) }

    LaunchedEffect(Unit) {
        sessionViewModel.snackbar.collect { msg ->
            sessionFeedbackController.showSmartMessage(msg)
        }
    }

    fun performSignOut() {
        AdMobController.clearPreloadedAds()
        GoogleAuthHelper.signOutAndClearLocalCache(
            context = context,
            credentialManager = credentialManager,
            scope = scope,
            onBeforeSignOut = {
                sessionViewModel.exitOrganisationToPicker()
            }
        )
    }

    if (appLockState.isLocked) {
        val isHindiLock = remember(offlinePrefs, appLockState) {
            offlinePrefs.getHindiLabelsEnabled()
        }
        val fragmentActivity = hostActivity as? androidx.fragment.app.FragmentActivity
        com.example.ui.feedback.AppFeedbackHost(
            controller = sessionFeedbackController
        ) {
            CompositionLocalProvider(
                com.example.ui.designsystem.LocalInEdgeToEdgeShell provides true
            ) {
                AppLockScreen(
                    lockState = appLockState,
                    isHindi = isHindiLock,
                    onUnlockClick = { preferDeviceCred ->
                        appLockController?.promptUnlock(
                            activity = fragmentActivity,
                            preferDeviceCredentialOnly = preferDeviceCred,
                            isHindi = isHindiLock
                        )
                    },
                    onSignOutClick = {
                        if (appLockController != null) {
                            appLockController.onSignOutFromLockScreen(::performSignOut)
                        } else {
                            performSignOut()
                        }
                    }
                )
            }
        }
        return
    }

    val selectedOrgId = sessionState.selectedOrgId
    if (selectedOrgId == null) {
        com.example.ui.feedback.AppFeedbackHost(
            controller = sessionFeedbackController
        ) {
            CompositionLocalProvider(
                com.example.ui.designsystem.LocalInEdgeToEdgeShell provides true
            ) {
                when (subScreen) {
                    OnboardingSubScreen.PICKER -> {
                        OrgPickerAndOnboardingScreen(
                            state = sessionState,
                            userDisplayName = user.displayName ?: sessionState.userAccount?.name.orEmpty(),
                            userEmail = user.email.orEmpty(),
                            onSelectOrg = { orgId -> sessionViewModel.selectOrganisation(orgId) },
                            onCreateOrgClick = {
                                sessionViewModel.resetOrgCodeCheck()
                                sessionViewModel.clearError()
                                subScreen = OnboardingSubScreen.CREATE_ORG
                            },
                            onJoinOrgClick = {
                                sessionViewModel.resetJoinLookup()
                                sessionViewModel.clearError()
                                subScreen = OnboardingSubScreen.JOIN_ORG
                            },
                            onRefresh = sessionViewModel::refreshMemberships,
                            onCancelPendingRequest = sessionViewModel::cancelJoinRequest,
                            onOpenLegalDoc = onOpenLegalDoc,
                            onDeleteAccountClick = { showDeleteAccountDialog = true },
                            onSignOutClick = ::performSignOut,
                            adsUiState = sessionAdsUiState,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    OnboardingSubScreen.CREATE_ORG -> {
                        CreateOrganisationScreen(
                            state = sessionState,
                            defaultEmail = user.email.orEmpty(),
                            onCheckCode = sessionViewModel::checkOrgCodeAvailability,
                            onGenerateCode = sessionViewModel::generateAndCheckOrgCode,
                            onSubmit = { orgName, orgCode, contactMobile, contactEmail, schName, schAddr, schMob, schEmail, schLogo ->
                                sessionViewModel.createOrganisation(
                                    orgName = orgName,
                                    rawCode = orgCode,
                                    contactMobile = contactMobile,
                                    contactEmail = contactEmail,
                                    firstSchoolName = schName,
                                    firstSchoolAddress = schAddr,
                                    firstSchoolMobile = schMob,
                                    firstSchoolEmail = schEmail,
                                    firstSchoolLogoBase64 = schLogo,
                                    onCreated = { subScreen = OnboardingSubScreen.PICKER }
                                )
                            },
                            onSubmitWithEnvironment = { orgName, orgCode, contactMobile, contactEmail, schName, schAddr, schMob, schEmail, schLogo, env ->
                                sessionViewModel.createOrganisation(
                                    orgName = orgName,
                                    rawCode = orgCode,
                                    contactMobile = contactMobile,
                                    contactEmail = contactEmail,
                                    firstSchoolName = schName,
                                    firstSchoolAddress = schAddr,
                                    firstSchoolMobile = schMob,
                                    firstSchoolEmail = schEmail,
                                    firstSchoolLogoBase64 = schLogo,
                                    institutionEnvironment = env,
                                    onCreated = { subScreen = OnboardingSubScreen.PICKER }
                                )
                            },
                            onSubmitWithConfig = { orgName, orgCode, contactMobile, contactEmail, schName, schAddr, schMob, schEmail, schLogo, env, modules ->
                                sessionViewModel.createOrganisation(
                                    orgName = orgName,
                                    rawCode = orgCode,
                                    contactMobile = contactMobile,
                                    contactEmail = contactEmail,
                                    firstSchoolName = schName,
                                    firstSchoolAddress = schAddr,
                                    firstSchoolMobile = schMob,
                                    firstSchoolEmail = schEmail,
                                    firstSchoolLogoBase64 = schLogo,
                                    institutionEnvironment = env,
                                    enabledModules = modules,
                                    onCreated = { subScreen = OnboardingSubScreen.PICKER }
                                )
                            },
                            onBack = {
                                sessionViewModel.resetOrgCodeCheck()
                                sessionViewModel.clearError()
                                subScreen = OnboardingSubScreen.PICKER
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    OnboardingSubScreen.JOIN_ORG -> {
                        JoinOrganisationScreen(
                            state = sessionState,
                            defaultDisplayName = user.displayName.orEmpty(),
                            onLookupCode = sessionViewModel::lookupOrgCodeForJoin,
                            onResetLookup = sessionViewModel::resetJoinLookup,
                            onSubmitJoinRequest = { lookup, name, phone, msg ->
                                sessionViewModel.submitJoinRequest(
                                    orgLookup = lookup,
                                    displayName = name,
                                    message = msg,
                                    requestedRole = com.example.domain.OrgRole.OTHER,
                                    phone = phone
                                ) {
                                    subScreen = OnboardingSubScreen.PICKER
                                }
                            },
                            onRedeemInviteCode = { orgCode, inviteCode ->
                                sessionViewModel.redeemInviteCode(orgCode, inviteCode) {
                                    subScreen = OnboardingSubScreen.PICKER
                                }
                            },
                            onBack = {
                                sessionViewModel.resetJoinLookup()
                                sessionViewModel.clearError()
                                subScreen = OnboardingSubScreen.PICKER
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
    } else {
        val selectedMembership = sessionState.userAccount?.memberships
            ?.firstOrNull { it.orgId == selectedOrgId }
        val selectedKnownRole = com.example.domain.OrgRole.fromRawOrNull(selectedMembership?.role)
        val hasOtherNonTransportOrgs = sessionState.userAccount?.memberships.orEmpty().any { entry ->
            entry.orgId != selectedOrgId &&
                entry.status.equals(com.example.domain.MemberStatus.ACTIVE.wireValue, ignoreCase = true) &&
                com.example.domain.OrgRole.fromRawOrNull(entry.role)?.isTransportOnly != true
        }
        if (selectedKnownRole != null && selectedKnownRole.isTransportOnly) {
            TransportOnlyAppGuardScreen(
                role = selectedKnownRole,
                schoolName = selectedMembership?.orgName.orEmpty(),
                isHindi = false,
                canSwitchOrganisation = hasOtherNonTransportOrgs ||
                    (sessionState.userAccount?.memberships.orEmpty().size > 1),
                onSwitchOrganisation = { sessionViewModel.exitOrganisationToPicker(null) },
                onSignOut = ::performSignOut,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            key("${user.uid}_$selectedOrgId") {
                val schoolViewModel: SchoolViewModel = viewModel(
                    key = "school_vm_${user.uid}_$selectedOrgId",
                    factory = SchoolViewModel.provideFactory(
                        appContext = appContext,
                        orgId = selectedOrgId,
                        currentUserId = user.uid,
                        orgRepo = orgRepo,
                        academicRepo = academicRepo,
                        teachersSetupRepo = teachersSetupRepo,
                        timetableRepo = timetableRepo,
                        leavesSubsRepo = leavesSubsRepo,
                        teacherAttendanceRepo = teacherAttendanceRepo,
                        studentAttendanceRepo = studentAttendanceRepo,
                        localRepo = localRepo,
                        connectivityMonitor = connectivityMonitor,
                        offlinePrefs = offlinePrefs
                    )
                )
                OrganisationWorkspace(
                    viewModel = schoolViewModel,
                    localMigrationSummary = sessionState.localMigrationSummary,
                    shouldAutoPromptMigration = sessionState.promptLocalMigrationForOrgId == selectedOrgId,
                    jumpToMembersTrigger = jumpToMembersTrigger,
                    onDismissAutoMigrationPrompt = sessionViewModel::dismissLocalMigrationPrompt,
                    onSwitchOrganisation = { notice -> sessionViewModel.exitOrganisationToPicker(notice) },
                    onSignOut = ::performSignOut,
                    onOpenLegalDoc = onOpenLegalDoc,
                    onDeleteAccountClick = { showDeleteAccountDialog = true }
                )
            }
        }
    }

    if (showDeleteAccountDialog) {
        val reauthMethod = remember(user.uid, showDeleteAccountDialog) {
            GoogleAuthHelper.determineReauthMethod(context, Firebase.auth.currentUser ?: user)
        }
        DeleteAccountDialog(
            memberships = sessionState.userAccount?.memberships.orEmpty(),
            reauthMethod = reauthMethod,
            userEmail = user.email.orEmpty(),
            isDeleting = isDeletingAccount,
            errorMessage = deleteAccountError,
            onConfirmDeleteWithPassword = { password, deleteOwnedOrgs ->
                deleteAccountError = null
                isDeletingAccount = true
                sessionViewModel.deleteOwnAccount(
                    reauthenticate = { GoogleAuthHelper.reauthenticateWithPassword(password) },
                    deleteOwnedOrgsConfirmed = deleteOwnedOrgs,
                    onResult = { ok, err ->
                        isDeletingAccount = false
                        if (ok) {
                            showDeleteAccountDialog = false
                            performSignOut()
                        } else {
                            deleteAccountError = err
                        }
                    }
                )
            },
            onConfirmDeleteWithGoogle = { deleteOwnedOrgs ->
                deleteAccountError = null
                isDeletingAccount = true
                sessionViewModel.deleteOwnAccount(
                    reauthenticate = { GoogleAuthHelper.reauthenticateWithGoogle(context, credentialManager) },
                    deleteOwnedOrgsConfirmed = deleteOwnedOrgs,
                    onResult = { ok, err ->
                        isDeletingAccount = false
                        if (ok) {
                            showDeleteAccountDialog = false
                            performSignOut()
                        } else {
                            deleteAccountError = err
                        }
                    }
                )
            },
            onTransferOwnershipClick = if (selectedOrgId != null) {
                { jumpToMembersTrigger++ }
            } else null,
            onDismiss = {
                if (!isDeletingAccount) {
                    deleteAccountError = null
                    showDeleteAccountDialog = false
                }
            },
            isHindi = remember(offlinePrefs, showDeleteAccountDialog) {
                offlinePrefs.getHindiLabelsEnabled()
            }
        )
    }
}
