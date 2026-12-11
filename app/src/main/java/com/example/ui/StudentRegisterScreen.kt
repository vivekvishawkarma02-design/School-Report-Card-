package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.FamilyRestroom
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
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
import com.example.data.StudentEntity
import com.example.data.cloud.OfflinePrefsStore
import com.example.domain.AdScreenSurface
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
import com.example.util.PdfExportHelper
import com.example.domain.StudentRemarkRecord
import com.example.domain.StudentTransportFilter
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.theme.AppTheme
import com.example.ui.theme.calmEnterOnce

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

    val filteredStudents = remember(
        schoolStudents,
        searchQuery,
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
            searchQuery = searchQuery,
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
                    openIdCardPreviewForStudents(chosen, "Selected (${chosen.size})")
                } else {
                    val activeFiltered = filteredStudents.filter { com.example.domain.StudentLifecycle.isActive(it) }
                    openIdCardPreviewForStudents(
                        activeFiltered,
                        selectedClassFilter?.let { "Class $it" } ?: "All Filtered"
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

        // Summary KPI strip + School Switcher if multi-school
        if (uiState.schools.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                uiState.schools.forEach { sch ->
                    GlassChip(
                        label = sch.name,
                        selected = sch.id == activeSchool.id,
                        onClick = { viewModel.selectSchool(sch.id) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }

        // Search box
        GlassTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            label = "Search students",
            placeholder = "Search name, admission no., mobile, route",
            leadingIcon = Icons.Filled.Search,
            trailingIcon = {
                if (searchQuery.isNotBlank()) {
                    IconButton(
                        onClick = { searchQuery = "" },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(48.dp)
                            .testTag("register_search_clear_button")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Clear search")
                    }
                }
            },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("register_search_input")
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Status, Transport, ID Selection & Family filters in ONE clean horizontally scrollable row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .testTag("register_filter_chips_flow"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlassChip(
                label = "Active ($activeCount)",
                selected = statusFilter == StudentRegisterStatus.ACTIVE,
                onClick = { statusFilter = StudentRegisterStatus.ACTIVE },
                modifier = Modifier.testTag("register_filter_active")
            )
            GlassChip(
                label = if (uiState.phase10HindiLabels) "छोड़ा / TC जारी ($leftCount)" else "Left / TC issued ($leftCount)",
                selected = statusFilter == StudentRegisterStatus.LEFT,
                onClick = { statusFilter = StudentRegisterStatus.LEFT },
                modifier = Modifier.testTag("register_filter_left")
            )
            if (uiState.isAdmin || archivedCount > 0) {
                GlassChip(
                    label = "Archived ($archivedCount)",
                    selected = statusFilter == StudentRegisterStatus.ARCHIVED,
                    onClick = { statusFilter = StudentRegisterStatus.ARCHIVED },
                    modifier = Modifier.testTag("register_filter_archived")
                )
            }
            GlassChip(
                label = "All ($nonArchivedCount)",
                selected = statusFilter == null,
                onClick = { statusFilter = null },
                modifier = Modifier.testTag("register_filter_all")
            )
            GlassChip(
                label = "Transport ($transportCount)",
                selected = transportFilter == true,
                leadingIcon = Icons.Filled.DirectionsBus,
                onClick = { transportFilter = if (transportFilter == true) null else true },
                modifier = Modifier.testTag("register_filter_transport")
            )
            GlassChip(
                label = if (schoolInfoLoaded) {
                    if (uiState.phase10HindiLabels) "UDISE+ अधूरा ($incompleteUdiseCount)" else "UDISE+ incomplete ($incompleteUdiseCount)"
                } else {
                    if (uiState.phase10HindiLabels) "UDISE+ अधूरा" else "UDISE+ incomplete"
                },
                selected = incompleteUdiseOnly,
                isWarning = incompleteUdiseOnly,
                onClick = {
                    val next = !incompleteUdiseOnly
                    incompleteUdiseOnly = next
                    if (next && activeSchoolDocId !in uiState.studentInfoLoadedSchools) {
                        viewModel.ensureAllStudentInfoLoadedForSchool(activeSchoolDocId)
                    }
                },
                modifier = Modifier.testTag("register_filter_udise_incomplete")
            )
            GlassChip(
                label = if (docsLoadedForSchool) {
                    if (uiState.phase10HindiLabels) "लंबित दस्तावेज़ ($pendingDocumentsCount)" else "Documents pending ($pendingDocumentsCount)"
                } else {
                    if (uiState.phase10HindiLabels) "लंबित दस्तावेज़" else "Documents pending"
                },
                selected = documentsPendingOnly,
                isWarning = documentsPendingOnly,
                onClick = {
                    val next = !documentsPendingOnly
                    documentsPendingOnly = next
                    if (next) {
                        viewModel.loadAllStudentDocumentsForActiveSchool()
                    }
                },
                modifier = Modifier.testTag("register_filter_documents_pending")
            )
            GlassChip(
                label = if (uiState.phase10HindiLabels) "सहमति लंबित" else "Consent pending",
                selected = consentPendingOnly,
                isWarning = consentPendingOnly,
                onClick = {
                    val next = !consentPendingOnly
                    consentPendingOnly = next
                    if (next) {
                        viewModel.loadAllConsentRecordsForActiveSchool()
                    }
                },
                modifier = Modifier.testTag("register_filter_consent_pending")
            )
            if (uiState.isOwner) {
                GlassChip(
                    label = if (idCardSelectionMode) "Cancel ID Select" else "Select for ID Cards",
                    selected = idCardSelectionMode,
                    onClick = {
                        idCardSelectionMode = !idCardSelectionMode
                        if (!idCardSelectionMode) selectedIdsForIdCards.clear()
                    },
                    modifier = Modifier.testTag("register_filter_select_id_cards")
                )
            }
            if (siblingGroupFilter != null) {
                GlassChip(
                    label = "Family: $siblingGroupFilter ✕",
                    selected = true,
                    leadingIcon = Icons.Filled.FamilyRestroom,
                    onClick = { siblingGroupFilter = null },
                    modifier = Modifier.testTag("register_filter_family")
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Class filter row (separate single horizontal scrolling row)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .testTag("register_class_filter_row"),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            GlassChip(
                label = "All Classes",
                selected = selectedClassFilter == null,
                onClick = {
                    selectedClassFilter = null
                    selectedSectionFilter = null
                }
            )
            uiState.activeSchoolClassNames.forEach { cls ->
                GlassChip(
                    label = cls,
                    selected = selectedClassFilter.equals(cls, ignoreCase = true),
                    onClick = {
                        selectedClassFilter = if (selectedClassFilter.equals(cls, ignoreCase = true)) null else cls
                        selectedSectionFilter = null
                    }
                )
            }
        }

        if (documentsPendingOnly) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .testTag("register_documents_actions_row"),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (canEditRegister) {
                    GlassChip(
                        label = p10Label(uiState.phase10HindiLabels, "दस्तावेज़ प्रकार", "Manage Types"),
                        selected = false,
                        onClick = {
                            viewModel.loadDocumentTypesForSchool(activeSchoolDocId)
                            showDocTypesManager = true
                        },
                        modifier = Modifier.testTag("register_docs_manage_types_chip")
                    )
                    GlassChip(
                        label = p10Label(uiState.phase10HindiLabels, "सामूहिक चिह्नित करें", "Bulk Mark"),
                        selected = false,
                        onClick = {
                            viewModel.loadAllStudentDocumentsForActiveSchool()
                            showDocBulkUpdate = true
                        },
                        modifier = Modifier.testTag("register_docs_bulk_mark_chip")
                    )
                }
                GlassChip(
                    label = p10Label(uiState.phase10HindiLabels, "लंबित PDF", "Pending PDF"),
                    selected = false,
                    onClick = {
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
                    modifier = Modifier.testTag("register_docs_pending_pdf_chip")
                )
                GlassChip(
                    label = p10Label(uiState.phase10HindiLabels, "लंबित CSV", "Pending CSV"),
                    selected = false,
                    onClick = {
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
                    modifier = Modifier.testTag("register_docs_pending_csv_chip")
                )
            }
        }

        if (uiState.isOwner && selectedClassFilter != null) {
            val activeInClass = remember(filteredStudents) { filteredStudents.filter { com.example.domain.StudentLifecycle.isActive(it) } }
            if (activeInClass.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                GlassButton(
                    text = if (uiState.phase10HindiLabels) {
                        "कक्षा $selectedClassFilter के सभी आईडी कार्ड प्रिंट करें (${activeInClass.size})"
                    } else {
                        "Print all ID cards of Class $selectedClassFilter (${activeInClass.size})"
                    },
                    leadingIcon = Icons.Filled.Badge,
                    variant = GlassButtonVariant.Secondary,
                    onClick = {
                        openIdCardPreviewForStudents(activeInClass, "Class $selectedClassFilter")
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("register_print_class_id_cards_button")
                )
            }
        }

        if (incompleteUdiseOnly && uiState.isBulkLoadingStudentInfo) {
            Spacer(modifier = Modifier.height(6.dp))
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
                color = AppTheme.colors.textSecondary,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        if (filteredStudents.isEmpty()) {
            StudentRegisterEmptyState(
                hasAnyStudentsInSession = schoolStudents.isNotEmpty(),
                canEditRegister = canEditRegister,
                onAddFirstStudent = {
                    editingStudent = null
                    showAddEditDialog = true
                }
            )
        } else {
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
            val desiredNativeSlots = remember(filteredStudents.size, nativeEligibility.allowed, isSearchingOrFiltering, idCardSelectionMode) {
                com.example.domain.NativeAdPlacementPolicy.computeAfterItemIndices(
                    itemCount = filteredStudents.size,
                    isEligible = nativeEligibility.allowed,
                    isSearchingOrFiltering = isSearchingOrFiltering,
                    isSelectionMode = idCardSelectionMode
                ).size
            }
            val nativeAds = rememberNativeAdPool(
                listKey = "student_register",
                targetCount = desiredNativeSlots,
                eligible = nativeEligibility.allowed && desiredNativeSlots > 0,
                canRequestAds = adsUiState.canRequestAdsFromConsent,
                unitIds = adsUiState.unitIds
            )
            val interleavedStudents = remember(
                filteredStudents,
                nativeEligibility.allowed,
                nativeAds.size,
                isSearchingOrFiltering,
                idCardSelectionMode
            ) {
                com.example.domain.NativeAdPlacementPolicy.interleave(
                    items = filteredStudents,
                    isEligible = nativeEligibility.allowed && nativeAds.isNotEmpty(),
                    isSearchingOrFiltering = isSearchingOrFiltering,
                    isSelectionMode = idCardSelectionMode
                )
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = studentListBottomPadding)
            ) {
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
                        isHindi = uiState.phase10HindiLabels,
                        modifier = Modifier.calmEnterOnce(index = idx)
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

    if (classChangeTarget != null) {
        StudentClassSectionChangeDialog(
            viewModel = viewModel,
            student = classChangeTarget!!,
            availableClasses = uiState.activeSchoolClassNames,
            onDismiss = { classChangeTarget = null }
        )
    }

    if (statusChangeTarget != null) {
        StudentStatusChangeDialog(
            viewModel = viewModel,
            student = statusChangeTarget!!,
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
            alternativeActionLabel = if (!com.example.domain.StudentLifecycle.isArchived(st) && !summary.canHardDelete) "Archive Student" else null,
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

    if (siblingLinkTarget != null) {
        SiblingLinkDialog(
            viewModel = viewModel,
            primaryStudent = siblingLinkTarget!!,
            allSchoolStudents = schoolStudents,
            onDismiss = { siblingLinkTarget = null }
        )
    }

    if (historyTarget != null) {
        val target = historyTarget!!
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
        GlassDialog(
            onDismissRequest = { historyTarget = null },
            title = "Session History — ${target.name}",
            subtitle = "Adm No: ${target.admNo.ifBlank { "—" }}",
            confirmLabel = "Close",
            onConfirm = { historyTarget = null },
            dismissLabel = null,
            onDismiss = null
        ) {
            if (entries.isEmpty()) {
                Text(
                    "No multi-session records yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            } else {
                entries.forEach { e ->
                    Text(
                        text = "• ${e.session}: ${e.className}${if (e.section.isNotBlank()) "-${e.section}" else ""}${if (e.rollNo > 0) " (Roll #${e.rollNo})" else ""} — ${e.statusLabel}" +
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
        val targetDocKey = uiState.resolveStudentDocKey(targetStudent)
        val targetLegacyKey = targetStudent.id.toString()
        val pickups = uiState.authorizedPickups.filter {
            it.schoolId == activeSchoolDocId &&
                (it.studentId == targetDocKey || it.studentId == targetLegacyKey)
        }
        var showAddSubDialog by remember { mutableStateOf(false) }

        GlassDialog(
            onDismissRequest = { pickupTarget = null },
            title = "Authorised Pickup Persons",
            subtitle = "${targetStudent.name} • Class ${targetStudent.className}-${targetStudent.section} • Adm No: ${targetStudent.admNo}",
            confirmLabel = "Close",
            onConfirm = { pickupTarget = null },
            dismissLabel = null,
            onDismiss = null
        ) {
            if (pickups.isEmpty()) {
                Text(
                    text = "No authorised pickup persons stored for this student yet.",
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
                                    text = person.mobile.ifBlank { "No mobile" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                                if (!person.active) {
                                    val closedWhen = com.example.domain.StudentLifecycle.formatChipDate(person.closedDateIso)
                                    val closedLabel = buildString {
                                        append("Closed")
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
                                        contentDescription = "Remove pickup person",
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
                    text = "Add Authorised Pickup Person",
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

            val hasPdf = uiState.canPrintStudentRemarkSummaryPdf && studentRemarks.isNotEmpty()
            GlassDialog(
                onDismissRequest = { remarksTarget = null },
                title = "Remark History",
                subtitle = "${targetStudent.name} • Class ${targetStudent.className}-${targetStudent.section} • Adm No: ${targetStudent.admNo}",
                confirmLabel = if (hasPdf) "Print A4 Summary PDF" else "Close",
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
                dismissLabel = if (hasPdf) "Close" else null,
                onDismiss = if (hasPdf) ({ remarksTarget = null }) else null
            ) {
                if (studentRemarks.isEmpty()) {
                    Text(
                        text = "No remarks recorded for this student yet.",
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
                                    text = "${com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(r.dateIso, uiState.phase10HindiLabels)} • ${r.category}" +
                                        if (!r.isActive) " [CANCELLED]" else "",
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
                                        text = "Cancelled Reason: ${r.cancelledReason} (by ${r.cancelledByName})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.negativeAmount
                                    )
                                }
                                Text(
                                    text = "By: ${r.authorName}",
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
