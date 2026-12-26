package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.cloud.SuiteHardeningFlags
import com.example.util.rememberDebouncedSearchQuery
import com.example.data.StudentEntity
import com.example.data.cloud.OfflinePrefsStore
import com.example.domain.AppModule
import com.example.domain.FeeAccessEvaluator
import com.example.domain.IdCardSubjectData
import com.example.domain.LeaveSubDateUtils
import com.example.domain.PromotionEngine
import com.example.domain.SignatureDocumentType
import com.example.domain.StudentInfoValidator
import com.example.domain.StudentRegisterEngine
import com.example.domain.StudentRegisterStatus
import com.example.domain.StudentRegisterStatusFilter
import com.example.domain.StudentRemarkRecord
import com.example.domain.StudentTransportFilter
import com.example.ui.design.OfflineBanner
import com.example.ui.design.SkeletonList
import com.example.ui.design.staggerEnterOnce
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.theme.AppTheme
import com.example.util.PdfExportHelper

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudentRegisterScreen(
    viewModel: SchoolViewModel,
    onBack: () -> Unit,
    onOpenFeeCollectionForStudent: (StudentEntity) -> Unit = {},
    onOpenCertificatesForStudent: (StudentEntity) -> Unit = {},
    onOpenCoScholasticForStudent: (StudentEntity) -> Unit = {},
    onNavigateToTransport: () -> Unit = {},
    onOpenStudentProfile: (StudentEntity) -> Unit = {},
    initialOpenAddStudentDialog: Boolean = false,
    onInitialJumpConsumed: () -> Unit = {},
    onOpenSubscriptionScreen: () -> Unit = {}
) {
    BackHandler(onBack = onBack)

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val pdfState by viewModel.timetablePdfState.collectAsStateWithLifecycle()
    val adsUiState by viewModel.adsUiState.collectAsStateWithLifecycle()

    val activeSchool = uiState.activeSchool
    val activeSchoolDocId = uiState.activeSchoolDocId
    val canEditRegister = FeeAccessEvaluator.canEditStudentRegister(
        uiState.accessProfile,
        activeSchoolDocId
    ) || uiState.canEditStudentRegister
    val canViewCoScholastic = uiState.canView(AppModule.CO_SCHOLASTIC)

    LaunchedEffect(uiState.filter.session) {
        viewModel.ensureFullSessionStudentAttendanceLoaded(uiState.filter.session)
    }

    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf<StudentRegisterStatus?>(StudentRegisterStatus.ACTIVE) }
    var selectedClassFilter by remember { mutableStateOf<String?>(null) }
    var selectedSectionFilter by remember { mutableStateOf<String?>(null) }
    var transportFilter by remember { mutableStateOf<Boolean?>(null) }
    var siblingGroupFilter by remember { mutableStateOf<String?>(null) }
    var incompleteUdiseOnly by remember { mutableStateOf(false) }
    var documentsPendingOnly by remember { mutableStateOf(false) }
    var consentPendingOnly by remember { mutableStateOf(false) }
    var showDocTypesManager by remember { mutableStateOf(false) }
    var showDocQuickStart by remember { mutableStateOf(false) }
    var showDocBulkUpdate by remember { mutableStateOf(false) }

    var editingStudent by remember { mutableStateOf<StudentEntity?>(null) }
    var showAddEditDialog by remember { mutableStateOf(initialOpenAddStudentDialog && canEditRegister) }
    LaunchedEffect(initialOpenAddStudentDialog, canEditRegister) {
        if (initialOpenAddStudentDialog) {
            if (canEditRegister) {
                editingStudent = null
                showAddEditDialog = true
            }
            onInitialJumpConsumed()
        }
    }
    var deletingStudent by remember { mutableStateOf<StudentEntity?>(null) }
    var classChangeTarget by remember { mutableStateOf<StudentEntity?>(null) }
    var statusChangeTarget by remember { mutableStateOf<StudentEntity?>(null) }
    var siblingLinkTarget by remember { mutableStateOf<StudentEntity?>(null) }
    var historyTarget by remember { mutableStateOf<StudentEntity?>(null) }
    var pickupTarget by remember { mutableStateOf<StudentEntity?>(null) }
    var remarksTarget by remember { mutableStateOf<StudentEntity?>(null) }

    val selectedIdsForIdCards = remember { mutableStateListOf<Long>() }
    var idCardSelectionMode by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val offlinePrefs = remember(context) { OfflinePrefsStore(context) }
    val whatsAppController = rememberWhatsAppShareController(uiState, viewModel)
    var idCardBatchSubjects by remember { mutableStateOf<List<IdCardSubjectData>?>(null) }
    var idCardBatchScopeTitle by remember { mutableStateOf("") }

    fun openIdCardPreviewForStudents(students: List<StudentEntity>, scopeTitle: String) {
        if (!uiState.isOwner) return
        if (students.isEmpty()) return
        idCardBatchSubjects = students.map { st ->
            val docId = uiState.studentDocIdFor(st.id)
            val safeStudent = if (docId.isNotBlank() && uiState.isStudentPhotoConsentWithdrawn(docId, activeSchoolDocId)) {
                st.copy(photoBase64 = "")
            } else st
            IdCardSubjectData.fromStudent(safeStudent, defaultSession = uiState.filter.session)
        }
        idCardBatchScopeTitle = scopeTitle
    }

    val schoolStudents = remember(uiState.allStudents, activeSchool.id, uiState.filter.session) {
        uiState.allStudents.filter {
            it.schoolId == activeSchool.id && it.session.equals(uiState.filter.session, ignoreCase = true)
        }
    }

    val activeAliasSet = remember(uiState.schoolRecordsByDocId, activeSchoolDocId, uiState.schoolClasses, uiState.subjects) {
        uiState.aliasSetForSchool(activeSchoolDocId)
    }

    val schoolInfoLoaded = activeSchoolDocId in uiState.studentInfoLoadedSchools
    val incompleteUdiseCount = remember(
        schoolStudents,
        schoolInfoLoaded,
        uiState.studentInfoByDocId,
        uiState.studentDocIdByLongId
    ) {
        if (!schoolInfoLoaded) {
            0
        } else {
            schoolStudents.count { st ->
                !com.example.domain.StudentLifecycle.isArchived(st) &&
                    !StudentInfoValidator.computeCompleteness(
                        st,
                        uiState.studentInfoByDocId[uiState.resolveStudentDocKey(st)]
                    ).isCompleteForUdise
            }
        }
    }

    val docsLoadedForSchool = activeSchoolDocId in uiState.studentDocumentsLoadedSchools
    val todayIsoForDocs = remember { LeaveSubDateUtils.todayIso() }
    val pendingDocumentsCount = remember(
        schoolStudents,
        docsLoadedForSchool,
        uiState.documentTypesBySchool,
        uiState.studentDocumentsByDocId,
        todayIsoForDocs
    ) {
        if (!docsLoadedForSchool) {
            0
        } else {
            schoolStudents.count { st ->
                com.example.domain.StudentLifecycle.isActive(st) &&
                    uiState.studentDocumentSummaryFor(st, todayIso = todayIsoForDocs).hasPendingRequired
            }
        }
    }

    val hardeningFlags by SuiteHardeningFlags.state.collectAsStateWithLifecycle()
    val effectiveSearchQuery = rememberDebouncedSearchQuery(
        rawQuery = searchQuery,
        enabled = hardeningFlags.suiteHardeningV1Enabled
    )

    val filteredStudents = remember(
        schoolStudents,
        effectiveSearchQuery,
        statusFilter,
        selectedClassFilter,
        selectedSectionFilter,
        transportFilter,
        siblingGroupFilter,
        incompleteUdiseOnly,
        schoolInfoLoaded,
        uiState.studentInfoByDocId,
        documentsPendingOnly,
        docsLoadedForSchool,
        uiState.documentTypesBySchool,
        uiState.studentDocumentsByDocId,
        consentPendingOnly,
        uiState.consentRecordsLoadedSchools,
        uiState.consentRecordsByStudentId,
        uiState.privacyProfileBySchool,
        activeAliasSet
    ) {
        val base = StudentRegisterEngine.filterStudents(
            students = schoolStudents,
            searchQuery = effectiveSearchQuery,
            classNameFilter = selectedClassFilter,
            sectionFilter = selectedSectionFilter,
            statusFilter = when (statusFilter) {
                StudentRegisterStatus.ACTIVE -> StudentRegisterStatusFilter.ACTIVE_ONLY
                StudentRegisterStatus.LEFT -> StudentRegisterStatusFilter.LEFT_ONLY
                StudentRegisterStatus.ARCHIVED -> StudentRegisterStatusFilter.ARCHIVED_ONLY
                null -> StudentRegisterStatusFilter.ALL
            },
            transportFilter = when (transportFilter) {
                true -> StudentTransportFilter.TRANSPORT_USERS
                false -> StudentTransportFilter.NON_TRANSPORT
                null -> StudentTransportFilter.ALL
            },
            siblingGroupIdFilter = siblingGroupFilter,
            aliasSet = activeAliasSet
        )
        val nonArchived = if (statusFilter == null) {
            base.filter { !com.example.domain.StudentLifecycle.isArchived(it) }
        } else {
            base
        }
        val afterUdise = if (incompleteUdiseOnly && schoolInfoLoaded) {
            nonArchived.filter { st ->
                !StudentInfoValidator.computeCompleteness(
                    st,
                    uiState.studentInfoByDocId[uiState.resolveStudentDocKey(st)]
                ).isCompleteForUdise
            }
        } else {
            nonArchived
        }
        val afterDocs = if (documentsPendingOnly && docsLoadedForSchool) {
            afterUdise.filter { st ->
                com.example.domain.StudentLifecycle.isActive(st) &&
                    uiState.studentDocumentSummaryFor(st, todayIso = todayIsoForDocs).hasPendingRequired
            }
        } else {
            afterUdise
        }
        val consentLoadedForSchool = activeSchoolDocId in uiState.consentRecordsLoadedSchools
        if (consentPendingOnly && consentLoadedForSchool) {
            val purposes = uiState.privacyProfileForSchool(activeSchoolDocId).activePurposes()
            if (purposes.isEmpty()) {
                afterDocs
            } else {
                afterDocs.filter { st ->
                    val docId = uiState.studentDocIdFor(st.id).ifBlank { st.id.toString() }
                    com.example.domain.StudentLifecycle.isActive(st) &&
                        com.example.domain.ConsentRegisterEngine.evaluateCompleteness(
                            purposes,
                            uiState.consentRecordsByStudentId[docId]
                        ).hasAnyPending
                }
            }
        } else {
            afterDocs
        }
    }

    val tcIndex = remember(uiState.schoolCertificates) {
        com.example.domain.StudentLifecycle.buildTcIssuedIndex(uiState.schoolCertificates)
    }
    val activeCount = remember(schoolStudents, tcIndex) {
        schoolStudents.count {
            com.example.domain.StudentLifecycle.isActive(it, studentDocId = uiState.studentDocIdFor(it.id), tcIndex = tcIndex, schoolDocId = activeSchoolDocId)
        }
    }
    val leftCount = remember(schoolStudents, tcIndex) {
        schoolStudents.count {
            com.example.domain.StudentLifecycle.isLeft(it, studentDocId = uiState.studentDocIdFor(it.id), tcIndex = tcIndex, schoolDocId = activeSchoolDocId)
        }
    }
    val archivedCount = remember(schoolStudents) { schoolStudents.count { com.example.domain.StudentLifecycle.isArchived(it) } }
    val nonArchivedCount = activeCount + leftCount
    val transportCount = remember(schoolStudents, tcIndex) {
        schoolStudents.count {
            com.example.domain.StudentLifecycle.isActive(it, studentDocId = uiState.studentDocIdFor(it.id), tcIndex = tcIndex, schoolDocId = activeSchoolDocId) && it.usesTransport
        }
    }

    if (pdfState.isGenerating || pdfState.generatedFile != null || pdfState.error != null) {
        TimetablePdfPreviewDialog(
            pdfState = pdfState,
            onSavePdfToUri = viewModel::saveTimetablePdfToUri,
            onSaveZipToUri = viewModel::saveTimetableZipToUri,
            onDismiss = viewModel::clearTimetablePdfPreview
        )
    }

    GlassBackdropCanvas(
        modifier = Modifier
            .fillMaxSize()
            .testTag("phase9_student_register_screen")
    ) {
    Column(modifier = Modifier.fillMaxSize()) {
        // Full-bleed responsive header bar with shared status-bar & cutout insets
        StudentRegisterHeader(
            schoolName = com.example.ui.designsystem.SchoolIdentityLabels.schoolDisplayName(activeSchool, uiState.phase10HindiLabels),
            session = uiState.filter.session,
            canEditRegister = canEditRegister,
            isOwner = uiState.isOwner,
            idCardSelectionMode = idCardSelectionMode,
            selectedIdCardsCount = selectedIdsForIdCards.size,
            onBack = onBack,
            onPrintIdCards = {
                if (idCardSelectionMode && selectedIdsForIdCards.isNotEmpty()) {
                    val chosen = filteredStudents.filter { it.id in selectedIdsForIdCards }
                    openIdCardPreviewForStudents(
                        chosen,
                        p10Label(uiState.phase10HindiLabels, "चयनित (${chosen.size})", "Selected (${chosen.size})")
                    )
                } else {
                    val activeFiltered = filteredStudents.filter { com.example.domain.StudentLifecycle.isActive(it) }
                    openIdCardPreviewForStudents(
                        activeFiltered,
                        selectedClassFilter?.let {
                            p10Label(uiState.phase10HindiLabels, "कक्षा $it", "Class $it")
                        } ?: p10Label(uiState.phase10HindiLabels, "सभी फ़िल्टर किए गए", "All Filtered")
                    )
                }
            },
            onAddStudent = {
                editingStudent = null
                showAddEditDialog = true
            },
            applyStatusBarInsets = true,
            isHindi = uiState.phase10HindiLabels
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
        OfflineBanner(
            isOffline = !uiState.isOnline,
            isHindi = uiState.phase10HindiLabels,
            modifier = Modifier.padding(bottom = 8.dp)
        )

        val availableSectionsForClass = remember(schoolStudents, selectedClassFilter) {
            if (selectedClassFilter == null) {
                emptyList()
            } else {
                schoolStudents
                    .filter { it.className.equals(selectedClassFilter, ignoreCase = true) }
                    .map { it.section.trim().uppercase().ifBlank { "A" } }
                    .distinct()
                    .sorted()
            }
        }

        val filterBarSection: @Composable (Boolean, Boolean) -> Unit = { showSearch, showChips ->
            StudentRegisterFilterBar(
                schools = uiState.schools,
                activeSchoolId = activeSchool.id,
                onSelectSchool = viewModel::selectSchool,
                searchQuery = searchQuery,
                onSearchQueryChange = { searchQuery = it },
                statusFilter = statusFilter,
                onStatusFilterChange = { statusFilter = it },
                activeCount = activeCount,
                leftCount = leftCount,
                archivedCount = archivedCount,
                nonArchivedCount = nonArchivedCount,
                transportCount = transportCount,
                isAdmin = uiState.isAdmin,
                isOwner = uiState.isOwner,
                canEditRegister = canEditRegister,
                transportFilter = transportFilter,
                onToggleTransportFilter = { transportFilter = if (transportFilter == true) null else true },
                incompleteUdiseOnly = incompleteUdiseOnly,
                schoolInfoLoaded = schoolInfoLoaded,
                incompleteUdiseCount = incompleteUdiseCount,
                onToggleUdiseFilter = {
                    val next = !incompleteUdiseOnly
                    incompleteUdiseOnly = next
                    if (next && activeSchoolDocId !in uiState.studentInfoLoadedSchools) {
                        viewModel.ensureAllStudentInfoLoadedForSchool(activeSchoolDocId)
                    }
                },
                documentsPendingOnly = documentsPendingOnly,
                docsLoadedForSchool = docsLoadedForSchool,
                pendingDocumentsCount = pendingDocumentsCount,
                onToggleDocumentsPendingFilter = {
                    val next = !documentsPendingOnly
                    documentsPendingOnly = next
                    if (next) {
                        viewModel.loadAllStudentDocumentsForActiveSchool()
                    }
                },
                consentPendingOnly = consentPendingOnly,
                onToggleConsentPendingFilter = {
                    val next = !consentPendingOnly
                    consentPendingOnly = next
                    if (next) {
                        viewModel.loadAllConsentRecordsForActiveSchool()
                    }
                },
                idCardSelectionMode = idCardSelectionMode,
                onToggleIdCardSelectionMode = {
                    idCardSelectionMode = !idCardSelectionMode
                    if (!idCardSelectionMode) selectedIdsForIdCards.clear()
                },
                siblingGroupFilter = siblingGroupFilter,
                onClearSiblingGroupFilter = { siblingGroupFilter = null },
                classNames = uiState.activeSchoolClassNames,
                selectedClassFilter = selectedClassFilter,
                onSelectClassFilter = { cls ->
                    selectedClassFilter = cls
                    selectedSectionFilter = null
                },
                availableSectionsForClass = availableSectionsForClass,
                selectedSectionFilter = selectedSectionFilter,
                onSelectSectionFilter = { selectedSectionFilter = it },
                onOpenDocTypesManager = {
                    viewModel.loadDocumentTypesForSchool(activeSchoolDocId)
                    showDocTypesManager = true
                },
                onOpenDocBulkUpdate = {
                    viewModel.loadAllStudentDocumentsForActiveSchool()
                    showDocBulkUpdate = true
                },
                onExportPendingDocsPdf = {
                    viewModel.generatePendingDocumentsPdf(classFilter = selectedClassFilter.orEmpty()) { file ->
                        if (file != null) {
                            PdfExportHelper.shareFile(
                                context,
                                file,
                                "application/pdf",
                                p10Label(uiState.phase10HindiLabels, "लंबित दस्तावेज़ PDF साझा करें", "Share Pending Documents PDF")
                            )
                        }
                    }
                },
                onExportPendingDocsCsv = {
                    viewModel.exportPendingDocumentsCsv(classFilter = selectedClassFilter.orEmpty()) { file ->
                        if (file != null) {
                            PdfExportHelper.shareFile(
                                context,
                                file,
                                "text/csv",
                                p10Label(uiState.phase10HindiLabels, "लंबित दस्तावेज़ CSV साझा करें", "Share Pending Documents CSV")
                            )
                        }
                    }
                },
                isHindi = uiState.phase10HindiLabels,
                showSearchField = showSearch,
                showFilterChips = showChips
            )
        }

        filterBarSection(true, false)

        Spacer(modifier = Modifier.height(6.dp))

        val isInitialLoading = !uiState.isInitialized && schoolStudents.isEmpty()
        val hasStudentsToRender = !isInitialLoading && filteredStudents.isNotEmpty()
        val studentListBottomPadding = com.example.ui.designsystem.rememberScrollBottomPadding()
        val isSearchingOrFiltering = searchQuery.isNotBlank() ||
            selectedClassFilter != null ||
            selectedSectionFilter != null ||
            transportFilter != null ||
            siblingGroupFilter != null ||
            incompleteUdiseOnly ||
            documentsPendingOnly
        val nativeEligibility = remember(adsUiState, isSearchingOrFiltering, idCardSelectionMode) {
            com.example.domain.NativeAdPlacementPolicy.evaluateEligibility(
                listKey = "student_register",
                effectiveSubscription = adsUiState.effectiveSubscription,
                rewardedState = adsUiState.rewardedState,
                remoteConfig = adsUiState.remoteConfig,
                unitIds = adsUiState.unitIds,
                isOnline = adsUiState.isOnline,
                canRequestAdsFromConsent = adsUiState.canRequestAdsFromConsent,
                isSearchingOrFiltering = isSearchingOrFiltering,
                isSelectionMode = idCardSelectionMode,
                firstInstallServerMs = adsUiState.firstInstallServerMs,
                serverNowMs = adsUiState.serverNowMs,
                debugBypassInstallGrace = adsUiState.unitIds.isDebugBuild && adsUiState.debugBypassInstallGrace
            )
        }
        val desiredNativeSlots = remember(filteredStudents.size, nativeEligibility.allowed, isSearchingOrFiltering, idCardSelectionMode, hasStudentsToRender) {
            if (!hasStudentsToRender) 0
            else com.example.domain.NativeAdPlacementPolicy.computeAfterItemIndices(
                itemCount = filteredStudents.size,
                isEligible = nativeEligibility.allowed,
                isSearchingOrFiltering = isSearchingOrFiltering,
                isSelectionMode = idCardSelectionMode
            ).size
        }
        val nativeAds = rememberNativeAdPool(
            listKey = "student_register",
            targetCount = desiredNativeSlots,
            eligible = hasStudentsToRender && nativeEligibility.allowed && desiredNativeSlots > 0,
            canRequestAds = adsUiState.canRequestAdsFromConsent,
            unitIds = adsUiState.unitIds
        )
        val interleavedStudents = remember(
            filteredStudents,
            nativeEligibility.allowed,
            nativeAds.size,
            isSearchingOrFiltering,
            idCardSelectionMode,
            hasStudentsToRender
        ) {
            if (!hasStudentsToRender) {
                emptyList()
            } else {
                com.example.domain.NativeAdPlacementPolicy.interleave(
                    items = filteredStudents,
                    isEligible = nativeEligibility.allowed && nativeAds.isNotEmpty(),
                    isSearchingOrFiltering = isSearchingOrFiltering,
                    isSelectionMode = idCardSelectionMode
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = studentListBottomPadding)
        ) {
            item(key = "register_filter_chips_item") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    filterBarSection(false, true)

                    if (uiState.isOwner && selectedClassFilter != null) {
                        val activeInClass = remember(filteredStudents) {
                            filteredStudents.filter { com.example.domain.StudentLifecycle.isActive(it) }
                        }
                        if (activeInClass.isNotEmpty()) {
                            GlassButton(
                                text = if (uiState.phase10HindiLabels) {
                                    "कक्षा $selectedClassFilter के सभी आईडी कार्ड प्रिंट करें (${activeInClass.size})"
                                } else {
                                    "Print all ID cards of Class $selectedClassFilter (${activeInClass.size})"
                                },
                                leadingIcon = Icons.Filled.Badge,
                                variant = GlassButtonVariant.Secondary,
                                onClick = {
                                    openIdCardPreviewForStudents(
                                        activeInClass,
                                        p10Label(uiState.phase10HindiLabels, "कक्षा $selectedClassFilter", "Class $selectedClassFilter")
                                    )
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("register_print_class_id_cards_button")
                            )
                        }
                    }

                    if (incompleteUdiseOnly && uiState.isBulkLoadingStudentInfo) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("register_udise_loading_indicator")
                        )
                        Text(
                            text = if (uiState.phase10HindiLabels) {
                                "UDISE+ जानकारी लोड हो रही है…"
                            } else {
                                "Loading UDISE+ details for school…"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = AppTheme.colors.textSecondary
                        )
                    }
                }
            }

            if (isInitialLoading) {
                item(key = "register_skeleton_list") {
                    SkeletonList(count = 4)
                }
            } else if (filteredStudents.isEmpty()) {
                item(key = "register_empty_state") {
                    StudentRegisterEmptyState(
                        hasAnyStudentsInSession = schoolStudents.isNotEmpty(),
                        canEditRegister = canEditRegister,
                        onAddFirstStudent = {
                            editingStudent = null
                            showAddEditDialog = true
                        },
                        isHindi = uiState.phase10HindiLabels
                    )
                }
            } else {
                itemsIndexed(
                    items = interleavedStudents,
                    key = { _, row ->
                        when (row) {
                            is com.example.domain.NativeInterleavedRow.Content -> "stu_${row.item.id}"
                            is com.example.domain.NativeInterleavedRow.NativeAdSlot -> "native_stu_ad_${row.slotIndex}"
                        }
                    }
                ) { _, row ->
                    when (row) {
                        is com.example.domain.NativeInterleavedRow.NativeAdSlot -> {
                            val ad = nativeAds.getOrNull(row.slotIndex)
                            if (ad != null) {
                                NativeListAdCard(
                                    nativeAd = ad,
                                    isHindi = uiState.phase10HindiLabels,
                                    testTag = "student_register_native_ad_${row.slotIndex}"
                                )
                            }
                        }
                        is com.example.domain.NativeInterleavedRow.Content -> {
                    val idx = row.originalIndex
                    val student = row.item
                    val siblings = remember(student.id, student.siblingGroupId, schoolStudents) {
                        StudentRegisterEngine.findSiblingsForStudent(student, schoolStudents)
                    }
                    val targetDocKey = uiState.resolveStudentDocKey(student)
                    val targetLegacyKey = student.id.toString()
                    val pickupList = remember(uiState.authorizedPickups, activeSchoolDocId, targetDocKey, targetLegacyKey) {
                        uiState.authorizedPickups.filter {
                            it.schoolId == activeSchoolDocId &&
                                (it.studentId == targetDocKey || it.studentId == targetLegacyKey)
                        }
                    }
                    val canViewStudentRemarks = remember(
                        activeSchoolDocId,
                        student.className,
                        student.section,
                        uiState.accessProfile,
                        uiState.effectiveOwnTeacherScope
                    ) {
                        viewModel.canViewStudentRemarksForClassSection(
                            schoolDocId = activeSchoolDocId,
                            className = student.className,
                            section = student.section
                        )
                    }
                    val studentRemarksCount = remember(
                        uiState.studentRemarks,
                        activeSchoolDocId,
                        targetDocKey,
                        targetLegacyKey,
                        canViewStudentRemarks
                    ) {
                        if (!canViewStudentRemarks) 0
                        else uiState.studentRemarks.count {
                            it.schoolId == activeSchoolDocId &&
                                (it.studentId == targetDocKey || it.studentId == targetLegacyKey) &&
                                it.isActive
                        }
                    }
                    val feeRemainingDue = remember(
                        uiState.canViewFees,
                        student.id,
                        uiState.feeStructures,
                        uiState.studentFeeOverrides,
                        uiState.feeReceipts,
                        uiState.transportRoutes
                    ) {
                        if (uiState.canViewFees) {
                            uiState.computeStudentFeeAccount(student).totalRemainingDue
                        } else {
                            null
                        }
                    }
                    val photoConsentWithdrawn = remember(targetDocKey, activeSchoolDocId, uiState.consentRecordsByStudentId) {
                        targetDocKey.isNotBlank() &&
                            uiState.isStudentPhotoConsentWithdrawn(targetDocKey, activeSchoolDocId)
                    }
                    StudentRegisterCard(
                        student = student,
                        transportRoutes = uiState.transportRoutes.filter { it.schoolId == activeSchoolDocId },
                        siblings = siblings,
                        canEditRegister = canEditRegister,
                        isAdmin = uiState.isAdmin,
                        isOwner = uiState.isOwner,
                        canViewFees = uiState.canViewFees,
                        canViewCoScholastic = canViewCoScholastic,
                        idCardSelectionMode = idCardSelectionMode,
                        isSelectedForIdCard = student.id in selectedIdsForIdCards,
                        onToggleIdCardSelect = {
                            if (student.id in selectedIdsForIdCards) {
                                selectedIdsForIdCards.remove(student.id)
                            } else {
                                selectedIdsForIdCards.add(student.id)
                            }
                        },
                        onEditStudent = {
                            editingStudent = student
                            showAddEditDialog = true
                        },
                        onChangeClassSection = { classChangeTarget = student },
                        onChangeStatus = { statusChangeTarget = student },
                        onDeleteStudent = { deletingStudent = student },
                        onRestoreStudent = { viewModel.restoreStudent(student) },
                        onLinkSiblings = { siblingLinkTarget = student },
                        onFilterBySiblingGroup = { grp -> siblingGroupFilter = grp },
                        onPrintAdmissionForm = { viewModel.generateStudentAdmissionFormPdf(student) },
                        onPrintSingleIdCard = { openIdCardPreviewForStudents(listOf(student), student.name) },
                        onOpenFees = { onOpenFeeCollectionForStudent(student) },
                        onOpenCoScholastic = { onOpenCoScholasticForStudent(student) },
                        canViewCertificates = uiState.canViewCertificates,
                        onOpenCertificates = { onOpenCertificatesForStudent(student) },
                        onOpenSessionHistory = { historyTarget = student },
                        authorizedPickupsCount = pickupList.count { it.active },
                        onOpenAuthorizedPickups = { pickupTarget = student },
                        canViewRemarksForStudent = canViewStudentRemarks,
                        remarksCount = studentRemarksCount,
                        onOpenRemarks = { remarksTarget = student },
                        onOpenProfile = { onOpenStudentProfile(student) },
                        studentDocId = targetDocKey,
                        certificates = uiState.schoolCertificates,
                        tcIndex = tcIndex,
                        schoolDocId = activeSchoolDocId,
                        cachedStudentInfo = uiState.studentInfoByDocId[targetDocKey],
                        feeRemainingDue = feeRemainingDue,
                        photoConsentWithdrawn = photoConsentWithdrawn,
                        isHindi = uiState.phase10HindiLabels,
                        modifier = Modifier.staggerEnterOnce(index = idx, key = "stu_${student.id}")
                    )
                        }
                    }
                }
            }
        }
    }

    }
    }

    val pendingIdCardSubjects = idCardBatchSubjects
    if (pendingIdCardSubjects != null && uiState.isOwner) {
        val resolvedIdCardSignatures = remember(
            uiState.schoolSignatures,
            activeSchoolDocId,
            uiState.schoolSignaturePrintConfigs
        ) {
            uiState.resolveDocumentSignaturesForPrint(
                documentType = SignatureDocumentType.ID_CARD,
                documentDateIso = LeaveSubDateUtils.todayIso(),
                schoolDocId = activeSchoolDocId,
                decodeBitmaps = true
            )
        }
        IdCardBatchPreviewAndGenerateDialog(
            school = activeSchool,
            schoolKey = activeSchoolDocId.ifBlank { activeSchool.id.toString() },
            session = uiState.filter.session,
            subjects = pendingIdCardSubjects,
            signatures = resolvedIdCardSignatures,
            offlinePrefs = offlinePrefs,
            isOwner = uiState.isOwner,
            isHindi = uiState.phase10HindiLabels,
            whatsAppController = whatsAppController,
            batchScopeTitle = idCardBatchScopeTitle,
            onDismiss = { idCardBatchSubjects = null }
        )
    }

    if (showAddEditDialog) {
        StudentRegisterAddEditDialog(
            viewModel = viewModel,
            existingStudent = editingStudent,
            allSchoolStudents = schoolStudents,
            onNavigateToTransport = {
                showAddEditDialog = false
                onNavigateToTransport()
            },
            onOpenSubscriptionScreen = {
                showAddEditDialog = false
                onOpenSubscriptionScreen()
            },
            onOpenExistingStudent = { matched ->
                showAddEditDialog = false
                onOpenStudentProfile(matched)
            },
            onDismiss = { showAddEditDialog = false }
        )
    }

    val activeClassChangeTarget = classChangeTarget
    if (activeClassChangeTarget != null) {
        StudentClassSectionChangeDialog(
            viewModel = viewModel,
            student = activeClassChangeTarget,
            availableClasses = uiState.activeSchoolClassNames,
            onDismiss = { classChangeTarget = null }
        )
    }

    val activeStatusChangeTarget = statusChangeTarget
    if (activeStatusChangeTarget != null) {
        StudentStatusChangeDialog(
            viewModel = viewModel,
            student = activeStatusChangeTarget,
            onDismiss = { statusChangeTarget = null },
            onUpgradePlan = onOpenSubscriptionScreen
        )
    }

    deletingStudent?.let { st ->
        val summary = remember(st, uiState.allMarks, uiState.feeReceipts, uiState.studentAttendanceSheets, uiState.schoolCertificates, uiState.promotionRecords) {
            viewModel.previewStudentDeletion(st)
        }
        EntitySafeDeleteDialog(
            summary = summary,
            isAdmin = uiState.isAdmin,
            alternativeActionLabel = if (!com.example.domain.StudentLifecycle.isArchived(st) && !summary.canHardDelete) {
                p10Label(uiState.phase10HindiLabels, "छात्र आर्काइव करें", "Archive Student")
            } else null,
            onAlternativeAction = if (!com.example.domain.StudentLifecycle.isArchived(st) && !summary.canHardDelete) {
                {
                    viewModel.archiveStudent(st)
                    deletingStudent = null
                }
            } else null,
            onConfirmHardDelete = {
                viewModel.confirmHardDeleteStudent(st)
                deletingStudent = null
            },
            onDismiss = { deletingStudent = null }
        )
    }

    val activeSiblingLinkTarget = siblingLinkTarget
    if (activeSiblingLinkTarget != null) {
        SiblingLinkDialog(
            viewModel = viewModel,
            primaryStudent = activeSiblingLinkTarget,
            allSchoolStudents = schoolStudents,
            onDismiss = { siblingLinkTarget = null }
        )
    }

    val target = historyTarget
    if (target != null) {
        val colors = AppTheme.colors
        val allInSchool = uiState.allStudents.filter { it.schoolId == uiState.activeSchool.id }
        val promInSchool = uiState.promotionRecords.filter { it.schoolId == uiState.activeSchoolDocId }
        val entries = remember(target.id, allInSchool.size, promInSchool.size) {
            PromotionEngine.buildStudentSessionHistory(
                admNo = target.admNo,
                studentName = target.name,
                fatherName = target.fatherName,
                allStudentsInSchool = allInSchool,
                promotionRecordsInSchool = promInSchool
            )
        }
        val isHindi = uiState.phase10HindiLabels
        GlassDialog(
            onDismissRequest = { historyTarget = null },
            title = p10Label(isHindi, "सत्र इतिहास — ${target.name}", "Session History — ${target.name}"),
            subtitle = p10Label(
                isHindi,
                "प्रवेश संख्या: ${target.admNo.ifBlank { "—" }}",
                "Adm No: ${target.admNo.ifBlank { "—" }}"
            ),
            confirmLabel = p10Label(isHindi, "बंद करें", "Close"),
            onConfirm = { historyTarget = null },
            dismissLabel = null,
            onDismiss = null
        ) {
            if (entries.isEmpty()) {
                Text(
                    p10Label(isHindi, "अभी तक कोई बहु-सत्र रिकॉर्ड नहीं है।", "No multi-session records yet."),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            } else {
                entries.forEach { e ->
                    val rollPart = if (e.rollNo > 0) {
                        " (${p10Label(isHindi, "रोल #${e.rollNo}", "Roll #${e.rollNo}")})"
                    } else ""
                    Text(
                        text = "• ${e.session}: ${e.className}${if (e.section.isNotBlank()) "-${e.section}" else ""}$rollPart — ${e.statusLabel}" +
                            if (e.graceRemark.isNotBlank()) " [${e.graceRemark}]" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textPrimary
                    )
                }
            }
        }
    }

    pickupTarget?.let { targetStudent ->
        val colors = AppTheme.colors
        val spacing = AppTheme.spacing
        val radii = AppTheme.radii
        val isHindi = uiState.phase10HindiLabels
        val targetDocKey = uiState.resolveStudentDocKey(targetStudent)
        val targetLegacyKey = targetStudent.id.toString()
        val pickups = uiState.authorizedPickups.filter {
            it.schoolId == activeSchoolDocId &&
                (it.studentId == targetDocKey || it.studentId == targetLegacyKey)
        }
        var showAddSubDialog by remember { mutableStateOf(false) }

        GlassDialog(
            onDismissRequest = { pickupTarget = null },
            title = p10Label(isHindi, "अधिकृत पिकअप व्यक्ति", "Authorised Pickup Persons"),
            subtitle = p10Label(
                isHindi,
                "${targetStudent.name} • कक्षा ${targetStudent.className}-${targetStudent.section} • प्रवेश सं.: ${targetStudent.admNo}",
                "${targetStudent.name} • Class ${targetStudent.className}-${targetStudent.section} • Adm No: ${targetStudent.admNo}"
            ),
            confirmLabel = p10Label(isHindi, "बंद करें", "Close"),
            onConfirm = { pickupTarget = null },
            dismissLabel = null,
            onDismiss = null
        ) {
            if (pickups.isEmpty()) {
                Text(
                    text = p10Label(
                        isHindi,
                        "इस छात्र के लिए अभी कोई अधिकृत पिकअप व्यक्ति सहेजा नहीं गया है।",
                        "No authorised pickup persons stored for this student yet."
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            } else {
                pickups.forEach { person ->
                    GlassSurface(
                        shape = RoundedCornerShape(radii.md),
                        intensity = GlassIntensity.Subtle,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(spacing.md),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                        ) {
                            if (person.photoBase64.isNotBlank()) {
                                val bmp = remember(person.photoBase64) {
                                    decodeBase64Thumbnail(person.photoBase64)
                                }
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = person.personName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(radii.xs))
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${person.personName} (${person.relation})",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (person.active) colors.textPrimary else colors.textSecondary
                                )
                                Text(
                                    text = person.mobile.ifBlank { p10Label(isHindi, "मोबाइल दर्ज नहीं", "No mobile") },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                                if (!person.active) {
                                    val closedWhen = com.example.domain.StudentLifecycle.formatChipDate(person.closedDateIso)
                                    val closedLabel = buildString {
                                        append(p10Label(isHindi, "बंद", "Closed"))
                                        if (closedWhen.isNotBlank()) append(" · $closedWhen")
                                        if (person.closedReason.isNotBlank()) append(" (${person.closedReason})")
                                    }
                                    Text(
                                        text = closedLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.warningMoneyDue
                                    )
                                }
                            }
                            if (canEditRegister && person.active) {
                                IconButton(
                                    onClick = { viewModel.deleteAuthorizedPickupPerson(person) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(48.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = p10Label(isHindi, "पिकअप व्यक्ति हटाएँ", "Remove pickup person"),
                                        tint = colors.negativeAmount
                                    )
                                }
                            }
                        }
                    }
                }
            }
            if (canEditRegister) {
                GlassButton(
                    text = p10Label(isHindi, "अधिकृत पिकअप व्यक्ति जोड़ें", "Add Authorised Pickup Person"),
                    leadingIcon = Icons.Default.PersonAdd,
                    variant = GlassButtonVariant.Secondary,
                    onClick = { showAddSubDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("register_add_pickup_person_btn")
                )
            }
        }

        if (showAddSubDialog && canEditRegister) {
            AddAuthorizedPickupPersonDialog(
                studentName = targetStudent.name,
                hi = uiState.phase10HindiLabels,
                onDismiss = { showAddSubDialog = false },
                onSave = { pName, pRel, pMob, pPhoto ->
                    viewModel.saveAuthorizedPickupPerson(
                        schoolDocId = activeSchoolDocId,
                        student = targetStudent,
                        personName = pName,
                        relation = pRel,
                        mobile = pMob,
                        photoBase64 = pPhoto
                    ) { ok, _ ->
                        if (ok) showAddSubDialog = false
                    }
                }
            )
        }
    }

    remarksTarget?.let { targetStudent ->
        val colors = AppTheme.colors
        val spacing = AppTheme.spacing
        val radii = AppTheme.radii
        val canViewStudentRemarks = viewModel.canViewStudentRemarksForClassSection(
            schoolDocId = activeSchoolDocId,
            className = targetStudent.className,
            section = targetStudent.section
        )
        if (canViewStudentRemarks) {
            val targetDocKey = uiState.resolveStudentDocKey(targetStudent)
            val targetLegacyKey = targetStudent.id.toString()
            val studentRemarks = viewModel.visibleStudentRemarksForActiveSchool(activeSchoolDocId)
                .filter { it.studentId == targetDocKey || it.studentId == targetLegacyKey }
                .sortedWith(compareByDescending<StudentRemarkRecord> { it.dateIso }.thenByDescending { it.createdAtMs })

            val isHindi = uiState.phase10HindiLabels
            val hasPdf = uiState.canPrintStudentRemarkSummaryPdf && studentRemarks.isNotEmpty()
            GlassDialog(
                onDismissRequest = { remarksTarget = null },
                title = p10Label(isHindi, "टिप्पणी इतिहास", "Remark History"),
                subtitle = p10Label(
                    isHindi,
                    "${targetStudent.name} • कक्षा ${targetStudent.className}-${targetStudent.section} • प्रवेश सं.: ${targetStudent.admNo}",
                    "${targetStudent.name} • Class ${targetStudent.className}-${targetStudent.section} • Adm No: ${targetStudent.admNo}"
                ),
                confirmLabel = if (hasPdf) {
                    p10Label(isHindi, "A4 सारांश PDF प्रिंट करें", "Print A4 Summary PDF")
                } else {
                    p10Label(isHindi, "बंद करें", "Close")
                },
                onConfirm = {
                    if (hasPdf) {
                        viewModel.previewStudentRemarkSummaryPdf(
                            schoolDocId = activeSchoolDocId,
                            session = uiState.filter.session,
                            student = targetStudent,
                            classFilterLabel = "${targetStudent.className}-${targetStudent.section}",
                            remarks = studentRemarks.filter { it.isActive }
                        )
                    }
                    remarksTarget = null
                },
                dismissLabel = if (hasPdf) p10Label(isHindi, "बंद करें", "Close") else null,
                onDismiss = if (hasPdf) ({ remarksTarget = null }) else null
            ) {
                if (studentRemarks.isEmpty()) {
                    Text(
                        text = p10Label(isHindi, "इस छात्र के लिए अभी कोई टिप्पणी दर्ज नहीं है।", "No remarks recorded for this student yet."),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                } else {
                    studentRemarks.forEach { r ->
                        GlassSurface(
                            shape = RoundedCornerShape(radii.md),
                            intensity = GlassIntensity.Subtle,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(spacing.md),
                                verticalArrangement = Arrangement.spacedBy(spacing.xs)
                            ) {
                                Text(
                                    text = "${com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(r.dateIso, isHindi)} • ${r.category}" +
                                        if (!r.isActive) " [${p10Label(isHindi, "रद्द", "CANCELLED")}]" else "",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = r.note,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textPrimary
                                )
                                if (!r.isActive) {
                                    Text(
                                        text = p10Label(
                                            isHindi,
                                            "रद्द करने का कारण: ${r.cancelledReason} (${r.cancelledByName} द्वारा)",
                                            "Cancelled Reason: ${r.cancelledReason} (by ${r.cancelledByName})"
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.negativeAmount
                                    )
                                }
                                Text(
                                    text = p10Label(isHindi, "लेखक: ${r.authorName}", "By: ${r.authorName}"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDocTypesManager) {
        StudentDocumentTypesManagerDialog(
            schoolDocId = activeSchoolDocId,
            docTypes = uiState.documentTypesForSchool(activeSchoolDocId),
            availableClasses = uiState.activeSchoolClassNames,
            isHindi = uiState.phase10HindiLabels,
            onDismiss = { showDocTypesManager = false },
            onSaveDocType = { cfg, onDone ->
                viewModel.saveDocumentType(cfg) { ok, _ -> onDone(ok) }
            },
            onOpenQuickStart = {
                showDocTypesManager = false
                showDocQuickStart = true
            }
        )
    }

    if (showDocQuickStart) {
        StudentDocumentQuickStartDialog(
            isHindi = uiState.phase10HindiLabels,
            onDismiss = { showDocQuickStart = false },
            onApply = { keys ->
                viewModel.applyDocumentQuickStartTypes(keys) { ok, _ ->
                    if (ok) showDocQuickStart = false
                }
            }
        )
    }

    if (showDocBulkUpdate) {
        val activeFilteredDocIds = remember(filteredStudents, uiState.studentDocIdByLongId) {
            filteredStudents
                .filter { com.example.domain.StudentLifecycle.isActive(it) }
                .mapNotNull { uiState.studentDocIdFor(it.id).takeIf(String::isNotBlank) }
        }
        StudentDocumentBulkUpdateDialog(
            studentCount = activeFilteredDocIds.size,
            docTypes = uiState.documentTypesForSchool(activeSchoolDocId),
            isHindi = uiState.phase10HindiLabels,
            onDismiss = { showDocBulkUpdate = false },
            onApply = { docTypeId, status, originalHeld, note ->
                viewModel.bulkMarkStudentDocuments(
                    studentDocIds = activeFilteredDocIds,
                    docTypeId = docTypeId,
                    status = status,
                    originalHeld = originalHeld,
                    noteShort = note
                ) { ok, _ ->
                    if (ok) showDocBulkUpdate = false
                }
            }
        )
    }
}
