package com.example.ui

import android.app.Activity
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.example.data.cloud.LocalMigrationSummary
import com.example.domain.AppModule
import com.example.domain.FeeMessageType
import com.example.domain.PlayBillingUiSnapshot

internal fun NavGraphBuilder.addWorkspaceFinanceAndSettingsRoutes(
    viewModel: SchoolViewModel,
    navState: WorkspaceNavState,
    uiStateState: State<SchoolUiState>,
    workspaceAdsUiStateState: State<AdsUiState>,
    workspaceBillingStateState: State<PlayBillingUiSnapshot>,
    workspaceActivity: Activity?,
    localMigrationSummary: LocalMigrationSummary,
    onSwitchOrganisation: (String?) -> Unit,
    onSignOut: () -> Unit,
    onOpenLegalDoc: (LegalDocType) -> Unit,
    onDeleteAccountClick: () -> Unit
) {
    val navController = navState.navController

    composable(AppRoutes.ROUTE_MEMBERS) {
        val uiState = uiStateState.value
        if (AppNavigationRegistry.canAccessRoute(AppRoutes.ROUTE_MEMBERS, uiState)) {
            RequireModuleDemand(
                viewModel,
                ModuleKey.AUDIT_LOG,
                ModuleKey.MEMBERS_ADMIN,
                ModuleKey.DELETED_USERS
            )
            MembersScreen(
                uiState = uiState,
                viewModel = viewModel,
                onBack = { navController.popBackStack() }
            )
        } else {
            LaunchedEffect(Unit) {
                navController.popBackStack()
            }
        }
    }

    composable(AppRoutes.ROUTE_SETTINGS) {
        val uiState = uiStateState.value
        RequireModuleDemand(viewModel, ModuleKey.CO_SCHOLASTIC_TERM)
        SettingsScreen(
            uiState = uiState,
            viewModel = viewModel,
            focusBackupSection = navState.focusBackupSection,
            onBackupFocusConsumed = { navState.focusBackupSection = false },
            onOpenGroup = { group ->
                navState.navigateSectionChild(group.route, uiState)
            },
            onExecuteJumpAction = { action ->
                navState.executeSettingsJumpAction(action, uiState)
            },
            onManageSchools = { navState.openSchoolsScreen(uiState) },
            localMigrationSummary = localMigrationSummary,
            onOpenLocalMigration = {
                viewModel.resetMigrationProgress()
                navState.showMigrationDialog = true
            },
            onSwitchOrganisation = { onSwitchOrganisation(null) },
            onLeaveOrganisation = {
                viewModel.leaveOrganisation { onSwitchOrganisation("Left organisation.") }
            },
            onDeleteOrganisationClick = {
                viewModel.resetDeleteOrgBackupFlag()
                navState.showDeleteOrgDialog = true
            },
            onOpenLegalDoc = onOpenLegalDoc,
            onOpenSubscriptionScreen = {
                navState.navigateSectionChild(AppRoutes.ROUTE_SCHOOL_SUBSCRIPTION, uiState)
            },
            onOpenZipBackupExport = {
                if (uiState.canUseBackupExport) {
                    navState.navigateSectionChild(AppRoutes.ROUTE_BACKUP_EXPORT, uiState)
                }
            },
            onSignOut = onSignOut,
            onDeleteAccountClick = onDeleteAccountClick,
            onBack = { navController.popBackStack() }
        )
    }

    SettingsGroupId.entries.forEach { settingsGroup ->
        composable(settingsGroup.route) {
            val uiState = uiStateState.value
            if (AppNavigationRegistry.canAccessRoute(settingsGroup.route, uiState)) {
                SettingsGroupDetailScreen(
                    group = settingsGroup,
                    uiState = uiState,
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onExecuteAction = { action ->
                        navState.executeSettingsJumpAction(action, uiState)
                    },
                    onManageSchools = { navState.openSchoolsScreen(uiState) },
                    initialOpenSignaturesAndSeal = settingsGroup == SettingsGroupId.SCHOOL_PROFILE && navState.schoolProfileOpenSignaturesJump,
                    onInitialSignaturesConsumed = { navState.schoolProfileOpenSignaturesJump = false },
                    localMigrationSummary = localMigrationSummary,
                    onOpenLocalMigration = {
                        viewModel.resetMigrationProgress()
                        navState.showMigrationDialog = true
                    },
                    onSwitchOrganisation = { onSwitchOrganisation(null) },
                    onLeaveOrganisation = {
                        viewModel.leaveOrganisation { onSwitchOrganisation("Left organisation.") }
                    },
                    onDeleteOrganisationClick = {
                        viewModel.resetDeleteOrgBackupFlag()
                        navState.showDeleteOrgDialog = true
                    },
                    onOpenLegalDoc = onOpenLegalDoc,
                    onOpenSubscriptionScreen = {
                        navState.navigateSectionChild(AppRoutes.ROUTE_SCHOOL_SUBSCRIPTION, uiState)
                    },
                    onOpenZipBackupExport = {
                        if (uiState.canUseBackupExport) {
                            navState.navigateSectionChild(AppRoutes.ROUTE_BACKUP_EXPORT, uiState)
                        }
                    },
                    onSignOut = onSignOut,
                    onDeleteAccountClick = onDeleteAccountClick
                )
            } else {
                LaunchedEffect(Unit) {
                    navController.popBackStack()
                }
            }
        }
    }

    composable(AppRoutes.ROUTE_SCHOOL_SUBSCRIPTION) {
        val uiState = uiStateState.value
        val workspaceAdsUiState = workspaceAdsUiStateState.value
        val workspaceBillingState = workspaceBillingStateState.value
        val orgSchools = androidx.compose.runtime.remember(
            uiState.activeSchools,
            uiState.allStudents,
            uiState.schoolCertificates,
            uiState.filter.session,
            uiState.phase10HindiLabels
        ) {
            val session = uiState.filter.session
            uiState.activeSchools.map { school ->
                val schDocId = uiState.schoolDocIdByLongId[school.id].orEmpty()
                val activeCount = uiState.allStudents.count { st ->
                    st.schoolId == school.id &&
                        st.session == session &&
                        com.example.domain.StudentLifecycle.isActive(
                            student = st,
                            studentDocId = uiState.studentDocIdFor(st.id),
                            certificates = uiState.schoolCertificates,
                            schoolDocId = schDocId
                        )
                }
                SchoolPlanSchoolItem(
                    schoolName = com.example.ui.designsystem.SchoolIdentityLabels.schoolDisplayName(
                        school,
                        uiState.phase10HindiLabels
                    ),
                    activeChildCount = activeCount
                )
            }
        }
        val transportPlan by viewModel.transportPlan.collectAsStateWithLifecycle()
        val transportPlanPricing by viewModel.transportPlanPricing.collectAsStateWithLifecycle()
        val schoolDoc = uiState.activeSchoolDocId
        val feeSession = uiState.filter.session
        val allowCalls = com.example.BuildConfig.FEE_CALL_BRIDGE &&
            schoolDoc.isNotBlank() && feeSession.isNotBlank() &&
            com.example.domain.FeeAccessEvaluator.canEditFees(uiState.accessProfile, schoolDoc)
        SchoolSubscriptionScreen(
            feeCallScope = listOf(uiState.activeOrgId, schoolDoc, feeSession, uiState.currentMember?.uid.orEmpty()),
            feeCallQueue = if (!allowCalls) null else {
                {
                    RequireModuleDemand(viewModel, ModuleKey.FEES_DETAIL)
                    androidx.compose.runtime.remember(uiState.feeReceipts, uiState.allStudents, schoolDoc, feeSession) {
                        val contacts = uiState.allStudents.asSequence()
                            .filter { it.schoolId == uiState.activeSchool.id && it.session == feeSession }
                            .associate { uiState.resolveStudentDocKey(it) to it.mobile }
                        com.example.domain.RealDataErpAdapters.buildAiFeeDueQueue(
                            uiState.feeReceipts.filter { it.schoolId == schoolDoc && it.session == feeSession }
                        ).map { item ->
                            item.copy(guardianMobile = contacts[item.studentId].orEmpty())
                        }
                    }
                }
            },
            orgName = com.example.ui.designsystem.SchoolIdentityLabels.organisationDisplayName(
                uiState.activeOrg,
                uiState.phase10HindiLabels
            ),
            isOwner = uiState.isOwner,
            isHindi = uiState.phase10HindiLabels,
            isOnline = uiState.isOnline,
            subscription = workspaceAdsUiState.effectiveSubscription,
            billingState = workspaceBillingState,
            onRefreshOffers = viewModel::refreshSubscriptionOffers,
            onSubscribePlan = { offer ->
                viewModel.startOwnerSubscriptionPurchase(workspaceActivity, offer)
            },
            onRestorePurchase = viewModel::restoreOwnerPurchases,
            onOpenPrivacyAndTerms = { onOpenLegalDoc(LegalDocType.PRIVACY_POLICY) },
            onOpenTermsOfService = { onOpenLegalDoc(LegalDocType.TERMS_OF_SERVICE) },
            onBack = { navController.popBackStack() },
            planStatus = uiState.orgPlanStatus,
            isRefreshingChildCount = uiState.isRefreshingPlanCount,
            onRefreshChildCount = {
                viewModel.refreshSchoolPlanAndActiveCount(
                    forceRemoteCount = true,
                    notifyFeedback = true
                )
            },
            onSelectSetCPlan = { tier, cycle ->
                viewModel.onSelectSetCPlanAction(workspaceActivity, tier, cycle)
            },
            adsUiState = workspaceAdsUiState,
            activeSchoolName = com.example.ui.designsystem.SchoolIdentityLabels.schoolDisplayName(
                uiState.activeSchool,
                uiState.phase10HindiLabels
            ),
            orgSchools = orgSchools,
            transportPlan = transportPlan,
            transportPlanPricing = transportPlanPricing,
            onOpenChooseTransportPlan = if (uiState.canView(AppModule.TRANSPORT)) {
                {
                    navController.navigate(AppRoutes.ROUTE_TRANSPORT) { launchSingleTop = true }
                }
            } else null
        )
    }

    composable(AppRoutes.ROUTE_SCHOOLS) {
        val uiState = uiStateState.value
        if (AppNavigationRegistry.canAccessRoute(AppRoutes.ROUTE_SCHOOLS, uiState)) {
            RequireModuleDemand(viewModel, ModuleKey.TIMETABLE_ADMIN)
            SchoolsScreen(
                uiState = uiState,
                viewModel = viewModel,
                onBack = { navController.popBackStack() }
            )
        } else {
            LaunchedEffect(Unit) {
                navController.popBackStack()
            }
        }
    }

    composable(AppRoutes.ROUTE_TEACHER_PROFILE) {
        val uiState = uiStateState.value
        val member = uiState.currentMember
        if (member != null && AppNavigationRegistry.canAccessRoute(AppRoutes.ROUTE_TEACHER_PROFILE, uiState)) {
            TeacherProfileOnboardingScreen(
                orgName = uiState.activeOrg?.name.orEmpty(),
                member = member,
                availableClasses = uiState.schoolClasses.map { it.name }.distinct(),
                availableSubjects = uiState.subjects.map { it.name }.distinct(),
                onSaveProfile = { name, mobile, photo, subjects, classes ->
                    viewModel.completeTeacherProfile(name, mobile, photo, subjects, classes) {
                        navController.popBackStack()
                    }
                },
                onSwitchOrg = { navController.popBackStack() }
            )
        } else {
            LaunchedEffect(Unit) {
                navController.popBackStack()
            }
        }
    }

    composable(AppRoutes.ROUTE_FEE_MANAGEMENT) {
        val uiState = uiStateState.value
        if (uiState.canViewFees) {
            RequireModuleDemand(
                viewModel,
                ModuleKey.FEES_DETAIL,
                ModuleKey.STOCK,
                ModuleKey.SIGNATURE,
                ModuleKey.DELETED_USERS
            )
            FeeManagementScreen(
                viewModel = viewModel,
                initialTab = navState.feeJumpInitialTab,
                preselectedStudent = navState.feeJumpPreselectedStudent,
                initialQueueMessageType = navState.feeJumpQueueMessageType,
                initialQueueMonthFilter = navState.feeJumpQueueMonthFilter,
                initialQueueRouteIdFilter = navState.feeJumpQueueRouteId,
                initialOpenTemplatesDialog = navState.feeOpenTemplatesJump,
                initialReportsSubView = navState.feeJumpReportsSubView,
                onQueueJumpConsumed = {
                    navState.feeJumpQueueMessageType = null
                    navState.feeJumpQueueMonthFilter = null
                    navState.feeJumpQueueRouteId = null
                    navState.feeOpenTemplatesJump = false
                    navState.feeJumpReportsSubView = null
                },
                onOpenStudentRegister = {
                    navState.navigateSectionChild(AppRoutes.ROUTE_STUDENT_REGISTER, uiState)
                },
                onOpenTransport = {
                    if (uiState.canViewTransport) {
                        navState.transportJumpTab = 0
                        navController.navigate(AppRoutes.ROUTE_TRANSPORT) { launchSingleTop = true }
                    }
                },
                onOpenStudentProfile = { student ->
                    navState.openStudentProfile(student, uiState, viewModel)
                },
                onBack = { navController.popBackStack() }
            )
        } else {
            LaunchedEffect(Unit) {
                navController.popBackStack()
            }
        }
    }

    composable(AppRoutes.ROUTE_FEE_REGISTER) {
        val uiState = uiStateState.value
        if (uiState.canViewFees) {
            RequireModuleDemand(viewModel, ModuleKey.FEES_DETAIL, ModuleKey.SIGNATURE)
            FeeRegisterScreen(
                uiState = uiState,
                viewModel = viewModel,
                initialDatePreset = navState.feeRegisterJumpDatePreset,
                initialStudentIdFilter = navState.feeRegisterJumpStudentId,
                initialStudentLabel = navState.feeRegisterJumpStudentLabel,
                initialSearchQuery = navState.feeRegisterJumpSearchQuery,
                onInitialFilterConsumed = {
                    navState.feeRegisterJumpDatePreset = null
                    navState.feeRegisterJumpStudentId = null
                    navState.feeRegisterJumpStudentLabel = null
                    navState.feeRegisterJumpSearchQuery = null
                },
                onBack = { navController.popBackStack() }
            )
        } else {
            LaunchedEffect(Unit) {
                navController.popBackStack()
            }
        }
    }

    composable(AppRoutes.ROUTE_FEE_POLICY_RULES) {
        val uiState = uiStateState.value
        if (AppNavigationRegistry.canAccessRoute(AppRoutes.ROUTE_FEE_POLICY_RULES, uiState)) {
            RequireModuleDemand(viewModel, ModuleKey.FEES_DETAIL, ModuleKey.AUDIT_LOG)
            FeePolicySettingsScreen(
                uiState = uiState,
                viewModel = viewModel,
                onBack = { navController.popBackStack() }
            )
        } else {
            LaunchedEffect(Unit) {
                navController.popBackStack()
            }
        }
    }

    composable(AppRoutes.ROUTE_CERTIFICATES) {
        val uiState = uiStateState.value
        if (uiState.canViewCertificates) {
            RequireModuleDemand(
                viewModel,
                ModuleKey.CERTIFICATES,
                ModuleKey.FEES_DETAIL,
                ModuleKey.TRANSPORT_DETAIL,
                ModuleKey.SIGNATURE,
                ModuleKey.DELETED_USERS
            )
            CertificatesScreen(
                uiState = uiState,
                viewModel = viewModel,
                initialStudentId = navState.certificateJumpStudentId,
                onInitialStudentConsumed = { navState.certificateJumpStudentId = null },
                onOpenFeeCollectionForStudent = { stu ->
                    navState.feeJumpPreselectedStudent = stu
                    navState.feeJumpInitialTab = 0
                    navState.navigateSectionChild(AppRoutes.ROUTE_FEE_MANAGEMENT, uiState)
                },
                onOpenTransport = {
                    navState.navigateSectionChild(AppRoutes.ROUTE_TRANSPORT, uiState)
                },
                onOpenGatePickups = {
                    navState.navigateSectionChild(AppRoutes.ROUTE_GATE_PASS, uiState)
                },
                onBack = { navController.popBackStack() }
            )
        } else {
            LaunchedEffect(Unit) {
                navController.popBackStack()
            }
        }
    }

    composable(AppRoutes.ROUTE_CASH_BOOK) {
        val uiState = uiStateState.value
        if (uiState.canViewCashBook) {
            RequireModuleDemand(viewModel, ModuleKey.CASH_BOOK_AUDIT, ModuleKey.DELETED_USERS)
            CashBookScreen(
                uiState = uiState,
                viewModel = viewModel,
                initialTabIndex = navState.cashBookJumpTab,
                initialDateIso = navState.cashBookJumpDateIso,
                onInitialJumpConsumed = {
                    navState.cashBookJumpTab = null
                    navState.cashBookJumpDateIso = null
                },
                onBack = { navController.popBackStack() }
            )
        } else {
            LaunchedEffect(Unit) {
                navController.popBackStack()
            }
        }
    }

    composable(AppRoutes.ROUTE_ENQUIRY) {
        val uiState = uiStateState.value
        if (uiState.canViewEnquiry) {
            EnquiryScreen(
                uiState = uiState,
                viewModel = viewModel,
                initialOpenSettingsDialog = navState.enquiryOpenSettingsJump,
                initialOpenAddEnquiryDialog = navState.enquiryOpenAddJump,
                onInitialJumpConsumed = {
                    navState.enquiryOpenSettingsJump = false
                    navState.enquiryOpenAddJump = false
                },
                onOpenSubscriptionScreen = {
                    navState.navigateSectionChild(AppRoutes.ROUTE_SCHOOL_SUBSCRIPTION, uiState)
                },
                onBack = { navController.popBackStack() }
            )
        } else {
            LaunchedEffect(Unit) {
                navController.popBackStack()
            }
        }
    }

    composable(AppRoutes.ROUTE_STOCK) {
        val uiState = uiStateState.value
        if (uiState.canViewStock) {
            RequireModuleDemand(viewModel, ModuleKey.STOCK)
            StockScreen(
                uiState = uiState,
                viewModel = viewModel,
                onBack = { navController.popBackStack() }
            )
        } else {
            LaunchedEffect(Unit) {
                navController.popBackStack()
            }
        }
    }

    composable(AppRoutes.ROUTE_TRANSPORT) {
        val uiState = uiStateState.value
        if (uiState.canViewTransport) {
            RequireModuleDemand(viewModel, ModuleKey.TRANSPORT_DETAIL, ModuleKey.CASH_BOOK_AUDIT)
            TransportScreen(
                uiState = uiState,
                viewModel = viewModel,
                initialTab = navState.transportJumpTab,
                initialOpenCategoriesDialog = navState.transportOpenCategoriesJump,
                onJumpConsumed = {
                    navState.transportJumpTab = null
                    navState.transportOpenCategoriesJump = false
                },
                onOpenSendQueueForTransportDues = { monthCode, routeId ->
                    if (uiState.canViewFees) {
                        navState.feeJumpInitialTab = 3
                        navState.feeJumpQueueMessageType = FeeMessageType.TRANSPORT_DUE_REMINDER
                        navState.feeJumpQueueMonthFilter = monthCode
                        navState.feeJumpQueueRouteId = routeId
                        navController.navigate(AppRoutes.ROUTE_FEE_MANAGEMENT) { launchSingleTop = true }
                    }
                },
                onOpenStudentProfile = { student ->
                    navState.openStudentProfile(student, uiState, viewModel)
                },
                onBack = { navController.popBackStack() }
            )
        } else {
            LaunchedEffect(Unit) {
                navController.popBackStack()
            }
        }
    }

    composable(AppRoutes.ROUTE_SALARY) {
        val uiState = uiStateState.value
        if (uiState.canViewSalary) {
            RequireModuleDemand(
                viewModel,
                ModuleKey.SALARY,
                ModuleKey.SIGNATURE,
                ModuleKey.DELETED_USERS,
                ModuleKey.TEACHER_ATTENDANCE
            )
            SalaryScreen(
                uiState = uiState,
                viewModel = viewModel,
                initialTabIndex = navState.salaryJumpTab,
                onInitialJumpConsumed = { navState.salaryJumpTab = null },
                onBack = { navController.popBackStack() }
            )
        } else {
            LaunchedEffect(Unit) {
                navController.popBackStack()
            }
        }
    }

    composable(AppRoutes.ROUTE_SESSION_PROMOTION) {
        val uiState = uiStateState.value
        if (uiState.canViewSessionPromotion) {
            RequireModuleDemand(viewModel, ModuleKey.SESSION_BACKUP)
            SessionPromotionScreen(
                uiState = uiState,
                viewModel = viewModel,
                initialTabIndex = navState.promotionJumpTab,
                onInitialJumpConsumed = { navState.promotionJumpTab = null },
                onBack = { navController.popBackStack() }
            )
        } else {
            LaunchedEffect(Unit) {
                navController.popBackStack()
            }
        }
    }

    composable(AppRoutes.ROUTE_BULK_IMPORT) {
        val uiState = uiStateState.value
        if (uiState.canUseBulkStudentImport) {
            RequireModuleDemand(viewModel, ModuleKey.SESSION_BACKUP, ModuleKey.DELETED_USERS)
            BulkStudentImportScreen(
                uiState = uiState,
                viewModel = viewModel,
                onOpenSubscriptionScreen = {
                    navState.navigateSectionChild(AppRoutes.ROUTE_SCHOOL_SUBSCRIPTION, uiState)
                },
                onBack = { navController.popBackStack() }
            )
        } else {
            LaunchedEffect(Unit) {
                navController.popBackStack()
            }
        }
    }

    composable(AppRoutes.ROUTE_BACKUP_EXPORT) {
        val uiState = uiStateState.value
        if (uiState.canUseBackupExport) {
            RequireModuleDemand(
                viewModel,
                ModuleKey.SESSION_BACKUP,
                ModuleKey.CERTIFICATES,
                ModuleKey.SALARY,
                ModuleKey.CO_SCHOLASTIC_TERM,
                ModuleKey.DELETED_USERS
            )
            BackupExportScreen(
                uiState = uiState,
                viewModel = viewModel,
                onBack = { navController.popBackStack() }
            )
        } else {
            LaunchedEffect(Unit) {
                navController.popBackStack()
            }
        }
    }

    composable(AppRoutes.ROUTE_GATE_PASS) {
        val uiState = uiStateState.value
        if (uiState.canViewGateModule) {
            RequireModuleDemand(viewModel, ModuleKey.GATE_VISITOR)
            GateAndVisitorScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() }
            )
        } else {
            LaunchedEffect(Unit) {
                navController.popBackStack()
            }
        }
    }

    composable(AppRoutes.ROUTE_PRIVACY_DATA_HUB) {
        val uiState = uiStateState.value
        if (AppNavigationRegistry.canAccessRoute(AppRoutes.ROUTE_PRIVACY_DATA_HUB, uiState)) {
            RequireModuleDemand(viewModel, ModuleKey.CERTIFICATES, ModuleKey.FEES_DETAIL, ModuleKey.AUDIT_LOG)
            PrivacyAndDataHubScreen(
                uiState = uiState,
                viewModel = viewModel,
                onOpenStudentProfile = { student, tab ->
                    navState.openStudentProfile(student, uiState, viewModel, initialTab = tab)
                },
                onOpenBackupExport = {
                    if (uiState.canUseBackupExport) {
                        navState.navigateSectionChild(AppRoutes.ROUTE_BACKUP_EXPORT, uiState)
                    }
                },
                onOpenPublicPrivacyScreen = { onOpenLegalDoc(LegalDocType.PRIVACY_POLICY) },
                onBack = { navController.popBackStack() }
            )
        } else {
            LaunchedEffect(Unit) {
                navController.popBackStack()
            }
        }
    }

    composable(ROUTE_HELP_AND_LEGAL) {
        val uiState = uiStateState.value
        val appearanceState = com.example.ui.theme.LocalAppearanceController.current
            ?.settings?.collectAsStateWithLifecycle()?.value
        val appLockState = com.example.LocalAppLockController.current
            ?.uiState?.collectAsStateWithLifecycle()?.value
        val resolvedRole = uiState.currentMember?.role
            ?: if (uiState.isOwner) "OWNER" else "NONE"
        HelpAndLegalScreen(
            isHindi = uiState.phase10HindiLabels,
            onBack = { navController.popBackStack() },
            onOpenLegalDoc = onOpenLegalDoc,
            diagnosticsContext = SupportDiagnosticsContext(
                planId = uiState.orgPlanStatus.currentPlan.id,
                role = resolvedRole,
                isOnline = uiState.isOnline,
                pendingWriteCount = uiState.syncUiState.pendingCount,
                lockEnabled = appLockState?.isEnabled ?: false,
                isDarkTheme = appearanceState?.darkMode ?: false
            )
        )
    }

    composable(AppRoutes.ROUTE_MESSENGER) {
        val uiState = uiStateState.value
        MessengerScreen(
            uiState = uiState,
            onBack = { navController.popBackStack() },
            onOpenUserProfile = {
                navState.navigateSectionChild(AppRoutes.ROUTE_USER_PROFILE, uiState)
            },
            onOpenInboxDesk = {
                navState.navigateSectionChild(AppRoutes.ROUTE_INBOX_DESK, uiState)
            },
            onOpenAiHelper = {
                navState.navigateSectionChild(AppRoutes.ROUTE_AI_HELPER, uiState)
            }
        )
    }

    composable(AppRoutes.ROUTE_AI_HELPER) {
        val uiState = uiStateState.value
        AiHelperScreen(
            uiState = uiState,
            onBack = { navController.popBackStack() },
            onOpenPaperStudio = { navState.navigateSectionChild(AppRoutes.ROUTE_AI_PAPER_STUDIO, uiState) },
            onOpenMessenger = { navState.navigateSectionChild(AppRoutes.ROUTE_MESSENGER, uiState) },
            onOpenUpiQr = { navState.navigateSectionChild(AppRoutes.ROUTE_UPI_QR_DESK, uiState) },
            onOpenFees = { navState.navigateSectionChild(AppRoutes.ROUTE_FEE_MANAGEMENT, uiState) }
        )
    }

    composable(AppRoutes.ROUTE_USER_PROFILE) {
        val uiState = uiStateState.value
        UserProfileScreen(
            uiState = uiState,
            onBack = { navController.popBackStack() },
            onSyncMemberProfile = { name, mobile, photo, subjects, classes ->
                viewModel.completeTeacherProfile(name, mobile, photo, subjects, classes)
            }
        )
    }

    composable(AppRoutes.ROUTE_INBOX_DESK) {
        OfficeInboxDeskScreen(
            uiState = uiStateState.value,
            onBack = { navController.popBackStack() }
        )
    }

    composable(AppRoutes.ROUTE_AI_PAPER_STUDIO) {
        AiPaperStudioFullScreen(
            uiState = uiStateState.value,
            onBack = { navController.popBackStack() }
        )
    }

    composable(AppRoutes.ROUTE_STUDY_ROUTE_TOOLS) {
        StudyAndRouteToolsScreen(
            uiState = uiStateState.value,
            onBack = { navController.popBackStack() }
        )
    }

    composable(AppRoutes.ROUTE_UPI_QR_DESK) {
        val uiState = uiStateState.value
        if (uiState.canViewFees) {
            OnlinePayUpiQrScreen(
                uiState = uiState,
                onBack = { navController.popBackStack() }
            )
        } else {
            LaunchedEffect(Unit) { navController.popBackStack() }
        }
    }

    composable(AppRoutes.ROUTE_OWNER_SUITE_CONTROLS) {
        val uiState = uiStateState.value
        if (uiState.isOwner) {
            OwnerSuiteControlsScreen(
                uiState = uiState,
                onBack = { navController.popBackStack() },
                onOpenAppearance = {
                    navState.navigateSectionChild(AppRoutes.ROUTE_SETTINGS_APPEARANCE, uiState)
                }
            )
        } else {
            LaunchedEffect(Unit) { navController.popBackStack() }
        }
    }

    composable(AppRoutes.ROUTE_LOCAL_ARCHIVE_3YR) {
        val uiState = uiStateState.value
        if (uiState.isOwner || uiState.isAdmin) {
            LocalArchive3YrFullScreen(
                uiState = uiState,
                incomingFileUri = com.example.LocalIncomingArchiveUri.current,
                onBack = { navController.popBackStack() }
            )
        } else {
            LaunchedEffect(Unit) { navController.popBackStack() }
        }
    }

    composable(AppRoutes.ROUTE_ERP_TOOLS) {
        val uiState = uiStateState.value
        if (uiState.isOwner || uiState.isAdmin) {
            ErpToolsFullScreen(
                uiState = uiState,
                onBack = { navController.popBackStack() },
                onOpenUdiseExport = { navState.navigateSectionChild(AppRoutes.ROUTE_UDISE_EXPORT, uiState) },
                onOpenResultAnalysis = { navState.navigateSectionChild(AppRoutes.ROUTE_RESULT_ANALYSIS, uiState) },
                onOpenTimetable = { navState.navigateSectionChild(AppRoutes.ROUTE_TIMETABLE, uiState) },
                onOpenGatePass = { navState.navigateSectionChild(AppRoutes.ROUTE_GATE_PASS, uiState) }
            )
        } else {
            LaunchedEffect(Unit) { navController.popBackStack() }
        }
    }
}
