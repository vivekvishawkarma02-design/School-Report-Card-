package com.example.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.StudentEntity
import com.example.domain.LeaveSubDateUtils
import com.example.domain.TransportEngine
import com.example.domain.TransportTripType
import com.example.ui.design.DesignTokens
import com.example.ui.design.LocalAppFeedbackHost
import com.example.ui.design.LocalInsideModalVerticalScroll
import com.example.ui.design.ModalDialogBackdropLayout
import com.example.ui.design.rememberModalChildVerticalScrollGuard
import com.example.ui.design.PrimaryButton
import com.example.ui.design.SectionHeader
import com.example.ui.design.StatusTone
import com.example.ui.design.dialogActionRowTransparent
import com.example.ui.design.dialogSingleSurface
import com.example.ui.design.focusFirstInvalidField
import com.example.ui.design.semanticColorsFor
import com.example.util.ImageUtils
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StudentRegisterAddEditDialog(
    viewModel: SchoolViewModel,
    existingStudent: StudentEntity?,
    allSchoolStudents: List<StudentEntity>,
    onNavigateToTransport: () -> Unit = {},
    focusTransportSection: Boolean = false,
    onOpenSubscriptionScreen: (() -> Unit)? = null,
    onOpenExistingStudent: ((StudentEntity) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isHindi = uiState.phase10HindiLabels
    val appFeedback = LocalAppFeedbackHost.current

    val structure = remember(
        uiState.feeStructures,
        uiState.activeSchoolDocId,
        uiState.filter.session,
        uiState.activeSchoolClassNames
    ) {
        uiState.feeStructureForSchool(uiState.activeSchoolDocId, uiState.filter.session)
    }
    val chargedMonths = remember(structure) {
        structure.chargedTransportMonths.ifEmpty { structure.monthOrder }.ifEmpty {
            listOf("APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC", "JAN", "FEB", "MAR")
        }
    }
    val defaultStartMonth = remember(chargedMonths) {
        val cur = currentSessionMonthCode()
        if (chargedMonths.any { it.equals(cur, ignoreCase = true) }) cur else chargedMonths.first()
    }
    LaunchedEffect(uiState.activeSchoolDocId, existingStudent == null) {
        if (existingStudent == null && uiState.activeSchoolDocId.isNotBlank()) {
            viewModel.loadDocumentTypesForSchool(uiState.activeSchoolDocId)
        }
    }

    var name by remember { mutableStateOf(existingStudent?.name.orEmpty()) }
    var admNo by remember { mutableStateOf(existingStudent?.admNo.orEmpty()) }
    var admissionDate by remember {
        mutableStateOf(
            existingStudent?.admissionDate?.ifBlank { LeaveSubDateUtils.todayIso() }
                ?: LeaveSubDateUtils.todayIso()
        )
    }
    var dob by remember { mutableStateOf(existingStudent?.dob.orEmpty()) }
    var className by remember {
        mutableStateOf(
            existingStudent?.className?.ifBlank { uiState.effectiveClassName }
                ?: uiState.effectiveClassName
        )
    }
    var section by remember {
        mutableStateOf(existingStudent?.section?.ifBlank { uiState.filter.section } ?: uiState.filter.section)
    }
    var rollNoText by remember { mutableStateOf((existingStudent?.rollNo ?: 1).toString()) }
    var fatherName by remember { mutableStateOf(existingStudent?.fatherName.orEmpty()) }
    var motherName by remember { mutableStateOf(existingStudent?.motherName.orEmpty()) }
    var mobile by remember { mutableStateOf(existingStudent?.mobile.orEmpty()) }
    var secondMobile by remember { mutableStateOf(existingStudent?.secondMobile.orEmpty()) }
    var address by remember { mutableStateOf(existingStudent?.address.orEmpty()) }
    var previousSchool by remember { mutableStateOf(existingStudent?.previousSchool.orEmpty()) }
    var siblingGroupId by remember { mutableStateOf(existingStudent?.siblingGroupId.orEmpty()) }
    var usesTransport by remember { mutableStateOf(existingStudent?.usesTransport ?: false) }
    var transportRouteId by remember { mutableStateOf(existingStudent?.transportRouteId.orEmpty()) }
    var transportStopId by remember { mutableStateOf(existingStudent?.transportStopId.orEmpty()) }
    var transportStopName by remember { mutableStateOf(existingStudent?.transportStopName.orEmpty()) }
    var transportRouteName by remember { mutableStateOf(existingStudent?.transportRouteName.orEmpty()) }
    var transportTripType by remember {
        mutableStateOf(TransportTripType.fromRaw(existingStudent?.transportTripType))
    }
    var transportStartMonth by remember {
        mutableStateOf(existingStudent?.transportStartMonth?.ifBlank { defaultStartMonth } ?: defaultStartMonth)
    }
    var transportEndMonth by remember { mutableStateOf(existingStudent?.transportEndMonth.orEmpty()) }
    var transportFeeOverridden by remember { mutableStateOf(existingStudent?.transportFeeOverridden ?: false) }
    var transportOverrideRemark by remember { mutableStateOf(existingStudent?.transportOverrideRemark.orEmpty()) }
    var transportAmountText by remember {
        mutableStateOf(
            if ((existingStudent?.transportMonthlyAmount ?: 0) > 0) {
                (existingStudent?.transportMonthlyAmount ?: 0).toString()
            } else {
                ""
            }
        )
    }
    var overCapacityAcknowledged by remember { mutableStateOf(false) }
    var photoBase64 by remember { mutableStateOf(existingStudent?.photoBase64.orEmpty()) }
    var checkedAdmissionConsentKeys by remember { mutableStateOf<Set<String>>(emptySet()) }

    LaunchedEffect(existingStudent, uiState.activeSchoolDocId) {
        if (existingStudent == null && uiState.activeSchoolDocId.isNotBlank()) {
            viewModel.loadPrivacyProfileForSchool(uiState.activeSchoolDocId)
        }
    }
    val admissionPrivacyProfile = uiState.privacyProfileForSchool(uiState.activeSchoolDocId)
    val admissionConsentPurposes = remember(admissionPrivacyProfile) { admissionPrivacyProfile.activePurposes() }

    var nameError by remember { mutableStateOf<String?>(null) }
    var admNoError by remember { mutableStateOf<String?>(null) }
    var sectionError by remember { mutableStateOf<String?>(null) }
    var rollError by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var pendingDuplicateStudentToSave by remember { mutableStateOf<StudentEntity?>(null) }
    var detectedDuplicates by remember { mutableStateOf<List<com.example.domain.DuplicateStudentMatch>>(emptyList()) }

    val nameFocus = remember { FocusRequester() }
    val admNoFocus = remember { FocusRequester() }
    val sectionFocus = remember { FocusRequester() }
    val rollFocus = remember { FocusRequester() }

    LaunchedEffect(existingStudent, className, section) {
        if (existingStudent == null) {
            val suggested = viewModel.suggestRollNo(
                schoolId = uiState.activeSchool.id,
                session = uiState.filter.session,
                className = className,
                section = section
            )
            rollNoText = suggested.toString()
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val encoded = ImageUtils.encodeProfilePhotoUriToBase64(context, uri)
                if (!encoded.isNullOrBlank()) {
                    photoBase64 = encoded
                }
            }
        }
    }

    val scrollState = rememberScrollState()
    LaunchedEffect(focusTransportSection) {
        if (focusTransportSection) {
            scrollState.scrollTo(scrollState.maxValue)
        }
    }

    val addLimitCheck = remember(uiState.orgPlanStatus, existingStudent) {
        if (existingStudent == null) viewModel.checkCanAddNewStudentsForPlan(1) else null
    }
    val canSaveStudent = existingStudent != null || (addLimitCheck?.allowed != false)
    val errorColors = semanticColorsFor(StatusTone.ERROR)

    fun onSubmitForm() {
        val cleanName = name.trim()
        val cleanAdm = admNo.trim()
        val cleanSection = section.trim().uppercase()
        val rollVal = rollNoText.toIntOrNull()

        nameError = if (cleanName.isBlank()) {
            p10Label(isHindi, "छात्र का नाम आवश्यक है", "Student name is required")
        } else null
        admNoError = if (cleanAdm.isBlank()) {
            p10Label(isHindi, "प्रवेश संख्या आवश्यक है", "Admission number is required")
        } else null
        sectionError = if (cleanSection.isBlank()) {
            p10Label(isHindi, "सेक्शन आवश्यक है", "Section is required")
        } else null
        rollError = if (rollVal == null || rollVal < 1) {
            p10Label(isHindi, "मान्य रोल नंबर दर्ज करें", "Enter a valid roll number")
        } else null

        if (nameError != null || admNoError != null || sectionError != null || rollError != null) {
            errorMsg = p10Label(
                isHindi,
                "कृपया लाल चिह्नित आवश्यक फ़ील्ड भरें।",
                "Student Name and Admission Number are required."
            )
            focusFirstInvalidField(
                listOf(
                    (nameError != null) to nameFocus,
                    (admNoError != null) to admNoFocus,
                    (sectionError != null) to sectionFocus,
                    (rollError != null) to rollFocus
                )
            )
            return
        }

        val transportAmt = if (usesTransport) {
            transportAmountText.toIntOrNull() ?: 0
        } else {
            0
        }
        if (usesTransport && transportAmt < 0) {
            errorMsg = p10Label(
                isHindi,
                "वाहन मासिक शुल्क ऋणात्मक नहीं हो सकता।",
                "Transport monthly amount cannot be negative."
            )
            return
        }
        if (usesTransport && transportFeeOverridden && transportOverrideRemark.trim().isEmpty()) {
            errorMsg = p10Label(
                isHindi,
                "कृपया शुल्क बदलाव का कारण दर्ज करें (या रूट शुल्क पर रीसेट करें)।",
                "Please enter an override remark (or reset to route fee)."
            )
            return
        }
        val schoolRoutes = uiState.transportRoutes.filter { it.schoolId == uiState.activeSchoolDocId && it.active }
        val pickedRoute = schoolRoutes.firstOrNull { it.id == transportRouteId }
        if (usesTransport && pickedRoute != null) {
            val targetId = existingStudent?.id ?: -999999L
            val wouldExceed = TransportEngine.willExceedCapacity(pickedRoute, allSchoolStudents, setOf(targetId))
            if (wouldExceed && !overCapacityAcknowledged) {
                errorMsg = p10Label(
                    isHindi,
                    "रूट '${pickedRoute.routeName}' की सीटें भर चुकी हैं। आगे बढ़ने के लिए 'क्षमता से अधिक' चेकबॉक्स चुनें।",
                    "Route '${pickedRoute.routeName}' seats are full. Tick 'Confirm over-capacity assignment' to proceed."
                )
                return
            }
        }
        if (existingStudent == null && admissionPrivacyProfile.requireConsentBeforeAdmissionComplete) {
            val missingRequired = admissionConsentPurposes
                .filter { it.requiredForAdmission && it.key !in checkedAdmissionConsentKeys }
            if (missingRequired.isNotEmpty()) {
                val names = missingRequired.joinToString(", ") { it.displayName(isHindi) }
                errorMsg = if (isHindi) {
                    "प्रवेश पूरा करने के लिए आवश्यक सहमति चुनें: $names"
                } else {
                    "Tick required consent(s) before completing admission: $names"
                }
                return
            }
        }
        errorMsg = null

        val clsEntity = uiState.classEntityForName(className, uiState.activeSchool.id)
        val studentToSave = (existingStudent ?: StudentEntity(
            schoolId = uiState.activeSchool.id,
            session = uiState.filter.session,
            classId = clsEntity?.id ?: 0L,
            className = className.trim(),
            section = cleanSection,
            rollNo = (rollVal ?: 1).coerceAtLeast(1),
            name = cleanName,
            fatherName = fatherName.trim(),
            motherName = motherName.trim(),
            mobile = mobile.trim(),
            address = address.trim(),
            dob = dob.trim(),
            admNo = cleanAdm
        )).copy(
            schoolId = existingStudent?.schoolId ?: uiState.activeSchool.id,
            session = existingStudent?.session ?: uiState.filter.session,
            classId = clsEntity?.id ?: existingStudent?.classId ?: 0L,
            className = className.trim(),
            section = cleanSection,
            rollNo = (rollVal ?: 1).coerceAtLeast(1),
            name = cleanName,
            fatherName = fatherName.trim(),
            motherName = motherName.trim(),
            mobile = mobile.trim(),
            secondMobile = secondMobile.trim(),
            address = address.trim(),
            dob = dob.trim(),
            admNo = cleanAdm,
            admissionDate = admissionDate.trim(),
            previousSchool = previousSchool.trim(),
            siblingGroupId = siblingGroupId.trim(),
            usesTransport = usesTransport,
            transportRouteId = if (usesTransport) transportRouteId.trim() else "",
            transportStopId = if (usesTransport) transportStopId.trim() else "",
            transportStopName = if (usesTransport) transportStopName.trim() else "",
            transportRouteName = if (usesTransport) transportRouteName.trim() else "",
            transportTripType = if (usesTransport) transportTripType.wireValue else TransportTripType.BOTH_WAYS.wireValue,
            transportMonthlyAmount = if (usesTransport) transportAmt else 0,
            transportStartMonth = if (usesTransport) transportStartMonth.trim().ifBlank { defaultStartMonth } else "",
            transportEndMonth = if (usesTransport) transportEndMonth.trim() else "",
            transportFeeOverridden = if (usesTransport) transportFeeOverridden else false,
            transportOverrideRemark = if (usesTransport && transportFeeOverridden) transportOverrideRemark.trim() else "",
            photoBase64 = photoBase64,
            isSample = false
        )

        val performSave = { target: StudentEntity ->
            viewModel.saveStudent(target) { ok, err ->
                if (ok) {
                    if (existingStudent == null && checkedAdmissionConsentKeys.isNotEmpty()) {
                        val latest = viewModel.uiState.value
                        val created = latest.allStudents.lastOrNull {
                            it.schoolId == target.schoolId &&
                                it.name.equals(target.name, ignoreCase = true) &&
                                it.className.equals(target.className, ignoreCase = true)
                        }
                        val createdDocId = created?.let { latest.studentDocIdFor(it.id) }.orEmpty()
                        if (createdDocId.isNotBlank()) {
                            viewModel.saveInitialAdmissionConsents(
                                studentDocId = createdDocId,
                                schoolDocId = latest.activeSchoolDocId,
                                givenPurposeKeys = checkedAdmissionConsentKeys,
                                guardianName = target.fatherName.ifBlank { target.motherName },
                                guardianRelation = if (target.fatherName.isNotBlank()) {
                                    "Father"
                                } else if (target.motherName.isNotBlank()) {
                                    "Mother"
                                } else {
                                    "Guardian"
                                }
                            )
                        }
                    }
                    appFeedback?.showSuccess(
                        if (isHindi) {
                            if (existingStudent == null) "छात्र जोड़ा गया।" else "छात्र विवरण अपडेट हुआ।"
                        } else {
                            if (existingStudent == null) "Student added." else "Student updated."
                        }
                    )
                    onDismiss()
                } else {
                    errorMsg = err
                    if (!err.isNullOrBlank()) {
                        appFeedback?.showError(err)
                    }
                }
            }
        }

        val shouldCheckDuplicates = existingStudent == null ||
            !existingStudent.name.trim().equals(studentToSave.name, ignoreCase = true) ||
            !existingStudent.admNo.trim().equals(studentToSave.admNo, ignoreCase = true) ||
            !existingStudent.dob.trim().equals(studentToSave.dob, ignoreCase = true) ||
            !existingStudent.fatherName.trim().equals(studentToSave.fatherName, ignoreCase = true) ||
            !existingStudent.mobile.trim().equals(studentToSave.mobile, ignoreCase = true)

        if (shouldCheckDuplicates) {
            val matches = com.example.domain.DuplicateStudentEngine.findDuplicates(
                candidate = com.example.domain.DuplicateCandidateInput(
                    schoolId = studentToSave.schoolId,
                    name = studentToSave.name,
                    fatherName = studentToSave.fatherName,
                    motherName = studentToSave.motherName,
                    dob = studentToSave.dob,
                    mobile = studentToSave.mobile,
                    secondMobile = studentToSave.secondMobile,
                    admNo = studentToSave.admNo,
                    className = studentToSave.className
                ),
                existingStudents = allSchoolStudents,
                excludeStudentId = existingStudent?.id
            )
            if (matches.isNotEmpty()) {
                detectedDuplicates = matches
                pendingDuplicateStudentToSave = studentToSave
                return
            }
        }
        performSave(studentToSave)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val density = LocalDensity.current
        val fontScale = density.fontScale
        val childScrollGuard = rememberModalChildVerticalScrollGuard("StudentAddEditFormDialog")
        var actionBarHeightPx by remember { mutableIntStateOf(0) }
        val actionBarClearanceDp = if (actionBarHeightPx > 0) {
            with(density) { actionBarHeightPx.toDp() } + DesignTokens.Spacing.lg
        } else {
            96.dp
        }
        val showBottomDivider = scrollState.value > 0 && scrollState.canScrollForward

        ModalDialogBackdropLayout(onDismissRequest = onDismiss) {
            Surface(
                shape = RoundedCornerShape(DesignTokens.Radius.dialog),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = DesignTokens.Elevation.dialog,
                shadowElevation = DesignTokens.Elevation.dialog,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .heightIn(max = maxHeight)
                    .pointerInput(Unit) {}
                    .semantics { dialogSingleSurface = true }
                    .testTag("student_add_edit_dialog_surface")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Header row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = DesignTokens.Spacing.xl,
                                end = DesignTokens.Spacing.sm,
                                top = DesignTokens.Spacing.lg,
                                bottom = DesignTokens.Spacing.sm
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (existingStudent == null) {
                                    p10Label(isHindi, "नया छात्र जोड़ें", "Add Student to Register")
                                } else {
                                    p10Label(isHindi, "छात्र विवरण संपादित करें", "Edit Student Register")
                                },
                                style = DesignTokens.Type.scaledTextStyle(
                                    MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    isHindi = isHindi
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("student_add_edit_dialog_title")
                            )
                            Text(
                                text = p10Label(
                                    isHindi,
                                    "सत्र ${uiState.filter.session} • * अनिवार्य फ़ील्ड",
                                    "Session ${uiState.filter.session} • * Required fields"
                                ),
                                style = DesignTokens.Type.scaledTextStyle(
                                    MaterialTheme.typography.bodySmall,
                                    isHindi = isHindi
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(DesignTokens.Spacing.minTouchTarget)
                                .testTag("register_dialog_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = p10Label(isHindi, "बंद करें", "Close")
                            )
                        }
                    }

                    if (scrollState.value > 0) {
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                            modifier = Modifier.testTag("register_dialog_scroll_divider")
                        )
                    }

                    // Body + transparent overlaid bottom action row (zero hard clip line, zero card-in-card)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                    CompositionLocalProvider(LocalInsideModalVerticalScroll provides true) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(scrollState)
                                .nestedScroll(childScrollGuard)
                                .padding(
                                    start = DesignTokens.Spacing.xl,
                                    end = DesignTokens.Spacing.xl,
                                    top = DesignTokens.Spacing.md,
                                    bottom = actionBarClearanceDp
                                ),
                            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.lg)
                        ) {
                            if (existingStudent == null && addLimitCheck != null && !addLimitCheck.allowed) {
                                StudentPlanLimitBlockedBanner(
                                    limitCheck = addLimitCheck,
                                    isOwner = uiState.isOwner,
                                    isHindi = isHindi,
                                    tagPrefix = "student_add_limit",
                                    onUpgradeClick = onOpenSubscriptionScreen
                                )
                            }

                            if (!errorMsg.isNullOrBlank()) {
                                Text(
                                    text = errorMsg.orEmpty(),
                                    color = errorColors.content,
                                    style = DesignTokens.Type.scaledTextStyle(
                                        MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                        isHindi = isHindi
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("register_dialog_error_banner")
                                )
                            }

                            // Section 1: Basic & Class Details (flat, no nested card)
                            StudentBasicDetailsFormSection(
                                isHindi = isHindi,
                                photoBase64 = photoBase64,
                                onChoosePhoto = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                onRemovePhoto = { photoBase64 = "" },
                                name = name,
                                onNameChange = {
                                    name = it
                                    if (nameError != null && it.isNotBlank()) nameError = null
                                },
                                nameError = nameError,
                                nameFocus = nameFocus,
                                admNo = admNo,
                                onAdmNoChange = {
                                    admNo = it
                                    if (admNoError != null && it.isNotBlank()) admNoError = null
                                },
                                admNoError = admNoError,
                                admNoFocus = admNoFocus,
                                admissionDate = admissionDate,
                                onAdmissionDateChange = { admissionDate = it },
                                availableClasses = uiState.activeSchoolClassNames,
                                className = className,
                                onClassNameChange = { className = it },
                                section = section,
                                onSectionChange = {
                                    section = it.uppercase()
                                    if (sectionError != null && it.isNotBlank()) sectionError = null
                                },
                                sectionError = sectionError,
                                sectionFocus = sectionFocus,
                                rollNoText = rollNoText,
                                onRollNoChange = {
                                    rollNoText = it.filter { ch -> ch.isDigit() }
                                    if (rollError != null && rollNoText.isNotBlank()) rollError = null
                                },
                                rollError = rollError,
                                rollFocus = rollFocus,
                                dob = dob,
                                onDobChange = { dob = it }
                            )

                            HorizontalDivider(
                                thickness = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                            )

                            // Section 2: Parent / Guardian & Contact (flat, no nested card)
                            StudentParentContactFormSection(
                                isHindi = isHindi,
                                fatherName = fatherName,
                                onFatherNameChange = { fatherName = it },
                                motherName = motherName,
                                onMotherNameChange = { motherName = it },
                                mobile = mobile,
                                onMobileChange = { mobile = it },
                                secondMobile = secondMobile,
                                onSecondMobileChange = { secondMobile = it },
                                address = address,
                                onAddressChange = { address = it },
                                previousSchool = previousSchool,
                                onPreviousSchoolChange = { previousSchool = it },
                                siblingGroupId = siblingGroupId,
                                onSiblingGroupIdChange = { siblingGroupId = it }
                            )

                            HorizontalDivider(
                                thickness = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                            )

                            // Section 3: School Transport (flat, no nested card)
                            val schoolRoutes = remember(uiState.transportRoutes, uiState.activeSchoolDocId) {
                                uiState.transportRoutes.filter { it.schoolId == uiState.activeSchoolDocId && it.active }
                            }
                            val pickedRoute = remember(schoolRoutes, transportRouteId) {
                                schoolRoutes.firstOrNull { it.id == transportRouteId }
                            }
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)
                            ) {
                                SectionHeader(
                                    title = p10Label(isHindi, "स्कूल परिवहन", "School Transport"),
                                    isHindi = isHindi
                                )
                                StudentRegisterTransportSection(
                                    isHindi = isHindi,
                                    usesTransport = usesTransport,
                                    onUsesTransportChange = { checked ->
                                        usesTransport = checked
                                        if (checked && transportStartMonth.isBlank()) {
                                            transportStartMonth = defaultStartMonth
                                        }
                                    },
                                    routes = schoolRoutes,
                                    allSchoolStudents = allSchoolStudents,
                                    existingStudentId = existingStudent?.id,
                                    selectedRouteId = transportRouteId,
                                    selectedStopId = transportStopId,
                                    selectedStopName = transportStopName,
                                    routeDisplayFallback = transportRouteName,
                                    onRouteDisplayFallbackChange = { transportRouteName = it },
                                    selectedTripType = transportTripType,
                                    selectedStartMonth = transportStartMonth,
                                    selectedEndMonth = transportEndMonth,
                                    chargedMonths = chargedMonths,
                                    amountText = transportAmountText,
                                    onAmountTextChange = { transportAmountText = it },
                                    feeOverridden = transportFeeOverridden,
                                    overrideRemark = transportOverrideRemark,
                                    onOverrideRemarkChange = { transportOverrideRemark = it },
                                    overCapacityAcknowledged = overCapacityAcknowledged,
                                    onOverCapacityAcknowledgedChange = { overCapacityAcknowledged = it },
                                    onSelectRoute = { rt ->
                                        transportRouteId = rt.id
                                        overCapacityAcknowledged = false
                                        val firstStop = rt.stops.firstOrNull()
                                        transportStopId = firstStop?.stopId.orEmpty()
                                        transportStopName = firstStop?.stopName.orEmpty()
                                        transportRouteName = if (!firstStop?.stopName.isNullOrBlank()) {
                                            "${rt.routeName} - ${firstStop?.stopName.orEmpty()}"
                                        } else {
                                            rt.routeName
                                        }
                                        if (!transportFeeOverridden) {
                                            val computed = rt.effectiveFeeFor(
                                                stopId = transportStopId,
                                                stopName = transportStopName,
                                                tripType = transportTripType
                                            )
                                            transportAmountText = computed.toString()
                                        }
                                    },
                                    onSelectStop = { rt, st ->
                                        transportStopId = st.stopId
                                        transportStopName = st.stopName
                                        transportRouteName = "${rt.routeName} - ${st.stopName}"
                                        if (!transportFeeOverridden) {
                                            val computed = rt.effectiveFeeFor(
                                                stopId = st.stopId,
                                                stopName = st.stopName,
                                                tripType = transportTripType
                                            )
                                            transportAmountText = computed.toString()
                                        }
                                    },
                                    onSelectTripType = { trip ->
                                        transportTripType = trip
                                        if (!transportFeeOverridden && pickedRoute != null) {
                                            val computed = pickedRoute.effectiveFeeFor(
                                                stopId = transportStopId,
                                                stopName = transportStopName,
                                                tripType = trip
                                            )
                                            transportAmountText = computed.toString()
                                        }
                                    },
                                    onSelectStartMonth = { transportStartMonth = it },
                                    onSelectEndMonth = { transportEndMonth = it },
                                    onToggleOverride = { ov ->
                                        transportFeeOverridden = ov
                                        if (!ov && pickedRoute != null) {
                                            val computed = pickedRoute.effectiveFeeFor(
                                                stopId = transportStopId,
                                                stopName = transportStopName,
                                                tripType = transportTripType
                                            )
                                            transportAmountText = computed.toString()
                                            transportOverrideRemark = ""
                                        }
                                    },
                                    onResetToRouteFee = {
                                        if (pickedRoute != null) {
                                            val computed = pickedRoute.effectiveFeeFor(
                                                stopId = transportStopId,
                                                stopName = transportStopName,
                                                tripType = transportTripType
                                            )
                                            transportAmountText = computed.toString()
                                        }
                                        transportFeeOverridden = false
                                        transportOverrideRemark = ""
                                    },
                                    canNavigateToTransport = uiState.canViewTransport,
                                    onCreateRouteShortcut = onNavigateToTransport
                                )
                            }

                            // Section 4: DPDP Consents & Documents (new admission, flat)
                            if (existingStudent == null) {
                                val admissionRequiredDocs = remember(uiState.documentTypesBySchool, uiState.activeSchoolDocId, className, usesTransport) {
                                    uiState.documentTypesForSchool(uiState.activeSchoolDocId)
                                        .filter { it.active && it.required }
                                        .map { it.name }
                                }
                                if (admissionConsentPurposes.isNotEmpty() || admissionRequiredDocs.isNotEmpty()) {
                                    HorizontalDivider(
                                        thickness = 1.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                                    )
                                    StudentDpdpConsentsFormSection(
                                        isHindi = isHindi,
                                        requireConsentBeforeAdmissionComplete = admissionPrivacyProfile.requireConsentBeforeAdmissionComplete,
                                        admissionConsentPurposes = admissionConsentPurposes,
                                        checkedAdmissionConsentKeys = checkedAdmissionConsentKeys,
                                        onToggleConsentKey = { key, checked ->
                                            checkedAdmissionConsentKeys = if (checked) {
                                                checkedAdmissionConsentKeys + key
                                            } else {
                                                checkedAdmissionConsentKeys - key
                                            }
                                        },
                                        admissionRequiredDocs = admissionRequiredDocs
                                    )
                                }
                            }
                        }
                    }

                        // Transparent bottom action row (no filled strip, no elevation band, conditional 1dp divider)
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .onSizeChanged { actionBarHeightPx = it.height }
                                .semantics { dialogActionRowTransparent = true }
                                .testTag("register_dialog_action_row")
                        ) {
                            if (showBottomDivider) {
                                HorizontalDivider(
                                    thickness = 1.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                                    modifier = Modifier.testTag("register_dialog_bottom_scroll_divider")
                                )
                            }
                            BoxWithConstraints(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        start = DesignTokens.Spacing.xl,
                                        end = DesignTokens.Spacing.xl,
                                        top = DesignTokens.Spacing.sm,
                                        bottom = DesignTokens.Spacing.lg
                                    )
                            ) {
                                val stackButtons = maxWidth < 240.dp || (fontScale >= 1.6f && maxWidth < 360.dp)
                                if (stackButtons) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)
                                    ) {
                                        PrimaryButton(
                                            text = p10Label(isHindi, "छात्र सहेजें", "Save Student"),
                                            onClick = { onSubmitForm() },
                                            enabled = canSaveStudent,
                                            leadingIcon = Icons.Default.Check,
                                            isHindi = isHindi,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("register_dialog_save_button")
                                        )
                                        TextButton(
                                            onClick = onDismiss,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = DesignTokens.Spacing.minTouchTarget)
                                                .testTag("register_dialog_cancel_button")
                                        ) {
                                            Text(
                                                text = p10Label(isHindi, "रद्द करें", "Cancel"),
                                                style = DesignTokens.Type.scaledTextStyle(
                                                    MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                                    isHindi = isHindi
                                                )
                                            )
                                        }
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(
                                            DesignTokens.Spacing.sm,
                                            Alignment.End
                                        ),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        TextButton(
                                            onClick = onDismiss,
                                            modifier = Modifier
                                                .heightIn(min = DesignTokens.Spacing.minTouchTarget)
                                                .testTag("register_dialog_cancel_button")
                                        ) {
                                            Text(
                                                text = p10Label(isHindi, "रद्द करें", "Cancel"),
                                                style = DesignTokens.Type.scaledTextStyle(
                                                    MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                                    isHindi = isHindi
                                                )
                                            )
                                        }
                                        PrimaryButton(
                                            text = p10Label(isHindi, "छात्र सहेजें", "Save Student"),
                                            onClick = { onSubmitForm() },
                                            enabled = canSaveStudent,
                                            leadingIcon = Icons.Default.Check,
                                            isHindi = isHindi,
                                            modifier = Modifier.testTag("register_dialog_save_button")
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (pendingDuplicateStudentToSave != null && detectedDuplicates.isNotEmpty()) {
        DuplicateStudentWarningDialog(
            matches = detectedDuplicates,
            isHindi = isHindi,
            onOpenExistingStudent = { matched ->
                pendingDuplicateStudentToSave = null
                detectedDuplicates = emptyList()
                onOpenExistingStudent?.invoke(matched)
                onDismiss()
            },
            onConfirmCreateAnyway = {
                val toSave = pendingDuplicateStudentToSave
                pendingDuplicateStudentToSave = null
                detectedDuplicates = emptyList()
                if (toSave != null) {
                    viewModel.saveStudent(toSave) { ok, err ->
                        if (ok) {
                            appFeedback?.showSuccess(
                                if (isHindi) "छात्र जोड़ा गया।" else "Student added."
                            )
                            onDismiss()
                        } else {
                            errorMsg = err
                            if (!err.isNullOrBlank()) {
                                appFeedback?.showError(err)
                            }
                        }
                    }
                }
            },
            onDismiss = {
                pendingDuplicateStudentToSave = null
                detectedDuplicates = emptyList()
            }
        )
    }
}
