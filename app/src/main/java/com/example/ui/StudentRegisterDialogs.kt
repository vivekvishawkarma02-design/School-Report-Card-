package com.example.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.StudentEntity
import com.example.domain.LeaveSubDateUtils
import com.example.domain.StudentRegisterStatus
import com.example.domain.TransportEngine
import com.example.domain.TransportRouteRecord
import com.example.domain.TransportStop
import com.example.domain.TransportTripType
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.CollapsibleGlassSection
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.theme.AppTheme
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
    val appFeedback = com.example.ui.design.LocalAppFeedbackHost.current
    val structure = remember(uiState.feeStructures, uiState.activeSchoolDocId, uiState.filter.session, uiState.activeSchoolClassNames) {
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
        mutableStateOf(existingStudent?.admissionDate?.ifBlank { LeaveSubDateUtils.todayIso() } ?: LeaveSubDateUtils.todayIso())
    }
    var dob by remember { mutableStateOf(existingStudent?.dob.orEmpty()) }
    var className by remember {
        mutableStateOf(existingStudent?.className?.ifBlank { uiState.effectiveClassName } ?: uiState.effectiveClassName)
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
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var pendingDuplicateStudentToSave by remember { mutableStateOf<StudentEntity?>(null) }
    var detectedDuplicates by remember { mutableStateOf<List<com.example.domain.DuplicateStudentMatch>>(emptyList()) }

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
                val encoded = ImageUtils.encodeUriToBase64Under150Kb(context, uri)
                if (!encoded.isNullOrBlank()) {
                    photoBase64 = encoded
                }
            }
        }
    }

    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val dialogScrollState = rememberScrollState()
    LaunchedEffect(focusTransportSection) {
        if (focusTransportSection) {
            dialogScrollState.scrollTo(dialogScrollState.maxValue)
        }
    }

    val addLimitCheck = remember(uiState.orgPlanStatus, existingStudent) {
        if (existingStudent == null) viewModel.checkCanAddNewStudentsForPlan(1) else null
    }
    val canSaveStudent = existingStudent != null || (addLimitCheck?.allowed != false)

    GlassDialog(
        onDismissRequest = onDismiss,
        title = if (existingStudent == null) "Add Student to Register" else "Edit Student Register",
        confirmLabel = "Save Student",
        confirmEnabled = canSaveStudent,
        confirmTestTag = "register_dialog_save_button",
        onConfirm = {
            val cleanName = name.trim()
            val cleanAdm = admNo.trim()
            if (cleanName.isBlank() || cleanAdm.isBlank()) {
                errorMsg = "Student Name and Admission Number are required."
                return@GlassDialog
            }
            val transportAmt = if (usesTransport) {
                transportAmountText.toIntOrNull() ?: 0
            } else {
                0
            }
            if (usesTransport && transportAmt < 0) {
                errorMsg = "Transport monthly amount cannot be negative."
                return@GlassDialog
            }
            if (usesTransport && transportFeeOverridden && transportOverrideRemark.trim().isEmpty()) {
                errorMsg = "Please enter an override remark (or reset to route fee)."
                return@GlassDialog
            }
            val schoolRoutes = uiState.transportRoutes.filter { it.schoolId == uiState.activeSchoolDocId && it.active }
            val pickedRoute = schoolRoutes.firstOrNull { it.id == transportRouteId }
            if (usesTransport && pickedRoute != null) {
                val targetId = existingStudent?.id ?: -999999L
                val wouldExceed = TransportEngine.willExceedCapacity(pickedRoute, allSchoolStudents, setOf(targetId))
                if (wouldExceed && !overCapacityAcknowledged) {
                    errorMsg = "Route '${pickedRoute.routeName}' seats are full. Tick 'Confirm over-capacity assignment' to proceed."
                    return@GlassDialog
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
                    return@GlassDialog
                }
            }
            val clsEntity = uiState.classEntityForName(className, uiState.activeSchool.id)
            val studentToSave = (existingStudent ?: StudentEntity(
                schoolId = uiState.activeSchool.id,
                session = uiState.filter.session,
                classId = clsEntity?.id ?: 0L,
                className = className.trim(),
                section = section.trim().uppercase().ifBlank { "A" },
                rollNo = rollNoText.toIntOrNull()?.coerceAtLeast(1) ?: 1,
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
                section = section.trim().uppercase().ifBlank { "A" },
                rollNo = rollNoText.toIntOrNull()?.coerceAtLeast(1) ?: 1,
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
                                    guardianRelation = if (target.fatherName.isNotBlank()) "Father" else if (target.motherName.isNotBlank()) "Mother" else "Guardian"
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
                    return@GlassDialog
                }
            }
            performSave(studentToSave)
        },
        dismissLabel = "Cancel",
        onDismiss = onDismiss
    ) {
        val dupFeedback = com.example.ui.design.LocalAppFeedbackHost.current
        if (pendingDuplicateStudentToSave != null && detectedDuplicates.isNotEmpty()) {
            DuplicateStudentWarningDialog(
                matches = detectedDuplicates,
                isHindi = isHindi,
                onOpenExistingStudent = { matched ->
                    pendingDuplicateStudentToSave = null
                    detectedDuplicates = emptyList()
                    onDismiss()
                    onOpenExistingStudent?.invoke(matched)
                },
                onConfirmCreateAnyway = {
                    val toSave = pendingDuplicateStudentToSave
                    pendingDuplicateStudentToSave = null
                    detectedDuplicates = emptyList()
                    if (toSave != null) {
                        viewModel.saveStudent(toSave) { ok, err ->
                            if (ok) {
                                dupFeedback?.showSuccess(
                                    if (isHindi) "छात्र जोड़ा गया।" else "Student added."
                                )
                                onDismiss()
                            } else {
                                errorMsg = err
                                if (!err.isNullOrBlank()) {
                                    dupFeedback?.showError(err)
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
                text = errorMsg!!,
                color = colors.negativeAmount,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold
            )
        }

        // Photo Row
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.md),
            modifier = Modifier.fillMaxWidth()
        ) {
            val bmp = remember(photoBase64) { decodeBase64Thumbnail(photoBase64) }
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(colors.solidSubtleSurface),
                contentAlignment = Alignment.Center
            ) {
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Student photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(Icons.Default.Person, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(32.dp))
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                GlassButton(
                    text = if (photoBase64.isBlank()) "Choose Photo" else "Change Photo",
                    variant = GlassButtonVariant.Secondary,
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                )
                if (photoBase64.isNotBlank()) {
                    GlassButton(
                        text = "Remove Photo",
                        variant = GlassButtonVariant.Text,
                        isDestructive = true,
                        onClick = { photoBase64 = "" }
                    )
                }
            }
        }

        CollapsibleGlassSection(
            title = "Student & Class Details",
            initiallyExpanded = true
        ) {
            GlassTextField(
                value = name,
                onValueChange = { name = it },
                label = "Student Full Name *",
                singleLine = true,
                modifier = Modifier.testTag("register_dialog_name_input")
            )

            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                if (tight) {
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        GlassTextField(
                            value = admNo,
                            onValueChange = { admNo = it },
                            label = "Admission No. *",
                            singleLine = true,
                            modifier = Modifier.testTag("register_dialog_admno_input")
                        )
                        GlassTextField(
                            value = admissionDate,
                            onValueChange = { admissionDate = it },
                            label = "Admission Date",
                            placeholder = "YYYY-MM-DD",
                            singleLine = true
                        )
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm), modifier = Modifier.fillMaxWidth()) {
                        Box(modifier = Modifier.weight(1f)) {
                            GlassTextField(
                                value = admNo,
                                onValueChange = { admNo = it },
                                label = "Admission No. *",
                                singleLine = true,
                                modifier = Modifier.testTag("register_dialog_admno_input")
                            )
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            GlassTextField(
                                value = admissionDate,
                                onValueChange = { admissionDate = it },
                                label = "Admission Date",
                                placeholder = "YYYY-MM-DD",
                                singleLine = true
                            )
                        }
                    }
                }
            }

            Text("Class *", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                uiState.activeSchoolClassNames.forEach { cls ->
                    GlassChip(
                        label = cls,
                        selected = className.equals(cls, ignoreCase = true),
                        onClick = { className = cls }
                    )
                }
            }

            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                if (tight) {
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm), modifier = Modifier.fillMaxWidth()) {
                            Box(modifier = Modifier.weight(1f)) {
                                GlassTextField(
                                    value = section,
                                    onValueChange = { section = it.uppercase() },
                                    label = "Section *",
                                    singleLine = true
                                )
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                GlassTextField(
                                    value = rollNoText,
                                    onValueChange = { rollNoText = it.filter { ch -> ch.isDigit() } },
                                    label = "Roll No. *",
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true
                                )
                            }
                        }
                        GlassTextField(
                            value = dob,
                            onValueChange = { dob = it },
                            label = "Date of Birth",
                            placeholder = "DD/MM/YYYY",
                            singleLine = true
                        )
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm), modifier = Modifier.fillMaxWidth()) {
                        Box(modifier = Modifier.weight(1f)) {
                            GlassTextField(
                                value = section,
                                onValueChange = { section = it.uppercase() },
                                label = "Section *",
                                singleLine = true
                            )
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            GlassTextField(
                                value = rollNoText,
                                onValueChange = { rollNoText = it.filter { ch -> ch.isDigit() } },
                                label = "Roll No. *",
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true
                            )
                        }
                        Box(modifier = Modifier.weight(1.3f)) {
                            GlassTextField(
                                value = dob,
                                onValueChange = { dob = it },
                                label = "Date of Birth",
                                placeholder = "DD/MM/YYYY",
                                singleLine = true
                            )
                        }
                    }
                }
            }
        }

        CollapsibleGlassSection(
            title = "Guardian, Contact & Family",
            initiallyExpanded = true
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                if (tight) {
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        GlassTextField(
                            value = fatherName,
                            onValueChange = { fatherName = it },
                            label = "Father Name",
                            singleLine = true,
                            modifier = Modifier.testTag("register_dialog_father_input")
                        )
                        GlassTextField(
                            value = motherName,
                            onValueChange = { motherName = it },
                            label = "Mother Name",
                            singleLine = true,
                            modifier = Modifier.testTag("register_dialog_mother_input")
                        )
                        GlassTextField(
                            value = mobile,
                            onValueChange = { mobile = it },
                            label = "Guardian Mobile",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier.testTag("register_dialog_mobile_input")
                        )
                        GlassTextField(
                            value = secondMobile,
                            onValueChange = { secondMobile = it },
                            label = "Second Mobile",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier.testTag("register_dialog_second_mobile_input")
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm), modifier = Modifier.fillMaxWidth()) {
                            Box(modifier = Modifier.weight(1f)) {
                                GlassTextField(
                                    value = fatherName,
                                    onValueChange = { fatherName = it },
                                    label = "Father Name",
                                    singleLine = true,
                                    modifier = Modifier.testTag("register_dialog_father_input")
                                )
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                GlassTextField(
                                    value = motherName,
                                    onValueChange = { motherName = it },
                                    label = "Mother Name",
                                    singleLine = true,
                                    modifier = Modifier.testTag("register_dialog_mother_input")
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm), modifier = Modifier.fillMaxWidth()) {
                            Box(modifier = Modifier.weight(1f)) {
                                GlassTextField(
                                    value = mobile,
                                    onValueChange = { mobile = it },
                                    label = "Guardian Mobile",
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                    singleLine = true,
                                    modifier = Modifier.testTag("register_dialog_mobile_input")
                                )
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                GlassTextField(
                                    value = secondMobile,
                                    onValueChange = { secondMobile = it },
                                    label = "Second Mobile",
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                    singleLine = true,
                                    modifier = Modifier.testTag("register_dialog_second_mobile_input")
                                )
                            }
                        }
                    }
                }
            }

            GlassTextField(
                value = address,
                onValueChange = { address = it },
                label = "Residential Address",
                singleLine = false,
                maxLines = 2
            )

            GlassTextField(
                value = previousSchool,
                onValueChange = { previousSchool = it },
                label = "Previous School",
                singleLine = true
            )

            GlassTextField(
                value = siblingGroupId,
                onValueChange = { siblingGroupId = it },
                label = "Sibling Family Code (optional)",
                placeholder = "e.g., FAM-SHARMA or link via Siblings button",
                singleLine = true
            )
        }

        val schoolRoutes = remember(uiState.transportRoutes, uiState.activeSchoolDocId) {
            uiState.transportRoutes.filter { it.schoolId == uiState.activeSchoolDocId && it.active }
        }
        val pickedRoute = remember(schoolRoutes, transportRouteId) {
            schoolRoutes.firstOrNull { it.id == transportRouteId }
        }

        CollapsibleGlassSection(
            title = "School Transport",
            initiallyExpanded = usesTransport || focusTransportSection
        ) {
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
                        "${rt.routeName} - ${firstStop!!.stopName}"
                    } else rt.routeName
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

        if (existingStudent == null) {
            if (admissionConsentPurposes.isNotEmpty()) {
                CollapsibleGlassSection(
                    title = if (isHindi) "अभिभावक सहमति चेकलिस्ट (DPDP)" else "Guardian Consent Checklist (DPDP)",
                    initiallyExpanded = admissionPrivacyProfile.requireConsentBeforeAdmissionComplete
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = if (admissionPrivacyProfile.requireConsentBeforeAdmissionComplete) {
                                if (isHindi) "आवश्यक चिह्नित सहमतियाँ प्रवेश के लिए अनिवार्य हैं।" else "Purposes marked Required must be checked before saving."
                            } else {
                                if (isHindi) "वैकल्पिक — आप अभी या बाद में छात्र प्रोफ़ाइल से सहमति दर्ज कर सकते हैं।" else "Optional (non-blocking) — you can mark consents now or later on Student Profile."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        admissionConsentPurposes.forEach { purpose ->
                            val isChecked = purpose.key in checkedAdmissionConsentKeys
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = { checked ->
                                        checkedAdmissionConsentKeys = if (checked) {
                                            checkedAdmissionConsentKeys + purpose.key
                                        } else {
                                            checkedAdmissionConsentKeys - purpose.key
                                        }
                                    },
                                    modifier = Modifier.testTag("admission_consent_cb_${purpose.key}")
                                )
                                Text(
                                    text = purpose.displayName(isHindi) +
                                        if (purpose.requiredForAdmission) (if (isHindi) " *" else " (Required)") else "",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }
            val admissionRequiredDocs = remember(uiState.documentTypesBySchool, uiState.activeSchoolDocId, className, usesTransport) {
                uiState.documentTypesForSchool(uiState.activeSchoolDocId)
                    .filter { it.active && it.required }
                    .map { it.name }
            }
            if (admissionRequiredDocs.isNotEmpty()) {
                com.example.ui.designsystem.StatusMessageBox(
                    tone = com.example.ui.designsystem.StatusMessageTone.INFO,
                    title = p10Label(
                        isHindi,
                        "प्रवेश दस्तावेज़ चेकलिस्ट (${admissionRequiredDocs.size})",
                        "Admission Document Checklist (${admissionRequiredDocs.size})"
                    ),
                    message = p10Label(
                        isHindi,
                        "आवश्यक दस्तावेज़: ${admissionRequiredDocs.joinToString(", ")} — प्रवेश के बाद छात्र प्रोफ़ाइल के 'दस्तावेज़' टैब में स्थिति चिह्नित करें।",
                        "Required documents: ${admissionRequiredDocs.joinToString(", ")} — mark received status under Student Profile → Documents after saving."
                    ),
                    modifier = Modifier
                        .padding(top = spacing.sm)
                        .testTag("admission_documents_checklist_preview")
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StudentRegisterTransportSection(
    isHindi: Boolean,
    usesTransport: Boolean,
    onUsesTransportChange: (Boolean) -> Unit,
    routes: List<TransportRouteRecord>,
    allSchoolStudents: List<StudentEntity>,
    existingStudentId: Long?,
    selectedRouteId: String,
    selectedStopId: String,
    selectedStopName: String,
    routeDisplayFallback: String,
    onRouteDisplayFallbackChange: (String) -> Unit,
    selectedTripType: TransportTripType,
    selectedStartMonth: String,
    selectedEndMonth: String,
    chargedMonths: List<String>,
    amountText: String,
    onAmountTextChange: (String) -> Unit,
    feeOverridden: Boolean,
    overrideRemark: String,
    onOverrideRemarkChange: (String) -> Unit,
    overCapacityAcknowledged: Boolean,
    onOverCapacityAcknowledgedChange: (Boolean) -> Unit,
    onSelectRoute: (TransportRouteRecord) -> Unit,
    onSelectStop: (TransportRouteRecord, TransportStop) -> Unit,
    onSelectTripType: (TransportTripType) -> Unit,
    onSelectStartMonth: (String) -> Unit,
    onSelectEndMonth: (String) -> Unit,
    onToggleOverride: (Boolean) -> Unit,
    onResetToRouteFee: () -> Unit,
    canNavigateToTransport: Boolean,
    onCreateRouteShortcut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("register_transport_section"),
        verticalArrangement = Arrangement.spacedBy(spacing.sm)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = p10Label(isHindi, "स्कूल वाहन (Transport)", "Uses School Transport"),
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                Text(
                    text = p10Label(
                        isHindi,
                        "शुल्क चार्ट में मासिक वाहन शुल्क जोड़ेगा",
                        "Adds monthly Transport fee column for this student"
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
            Switch(
                checked = usesTransport,
                onCheckedChange = onUsesTransportChange,
                modifier = Modifier.testTag("register_dialog_transport_switch")
            )
        }

        if (usesTransport) {
            if (routes.isEmpty()) {
                GlassSurface(
                    shape = RoundedCornerShape(radii.md),
                    intensity = GlassIntensity.Subtle,
                    tintOverride = colors.warningMoneyDueContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("register_no_routes_banner")
                ) {
                    Column(
                        modifier = Modifier.padding(spacing.md),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        Text(
                            text = p10Label(
                                isHindi,
                                "अभी कोई सक्रिय रूट नहीं बना है। पहले वाहन रूट बनाएं या मैन्युअल लिखें।",
                                "No transport routes exist yet. Create a route first or enter details below."
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.warningMoneyDue
                        )
                        if (canNavigateToTransport) {
                            GlassButton(
                                text = p10Label(isHindi, "रूट बनाएं (Transport खोलें)", "Create Transport Route"),
                                variant = GlassButtonVariant.Secondary,
                                onClick = onCreateRouteShortcut,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("register_create_route_shortcut")
                            )
                        }
                    }
                }
            } else {
                val pickedRoute = routes.firstOrNull { it.id == selectedRouteId }
                Text(
                    text = p10Label(isHindi, "रूट चुनें *", "Select Transport Route *"),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.primaryAccent,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    routes.forEach { rt ->
                        val seatsUsed = allSchoolStudents.count { TransportEngine.studentMatchesRoute(it, rt) }
                        GlassChip(
                            label = "${rt.routeName} (₹${rt.monthlyFeeRs} • $seatsUsed/${rt.seatCapacity})",
                            selected = selectedRouteId == rt.id,
                            onClick = { onSelectRoute(rt) }
                        )
                    }
                }

                if (pickedRoute != null) {
                    val targetIds = if (existingStudentId != null && existingStudentId > 0L) {
                        setOf(existingStudentId)
                    } else {
                        setOf(-999999L)
                    }
                    val wouldExceed = TransportEngine.willExceedCapacity(pickedRoute, allSchoolStudents, targetIds)
                    if (wouldExceed) {
                        GlassSurface(
                            shape = RoundedCornerShape(radii.sm),
                            intensity = GlassIntensity.Subtle,
                            tintOverride = colors.negativeAmountContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(spacing.sm)) {
                                Text(
                                    text = p10Label(
                                        isHindi,
                                        "⚠ रूट '${pickedRoute.routeName}' की सीटें (${pickedRoute.seatCapacity}) भर चुकी हैं।",
                                        "⚠ Seats on '${pickedRoute.routeName}' (${pickedRoute.seatCapacity}) are full."
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.negativeAmount,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Checkbox(
                                        checked = overCapacityAcknowledged,
                                        onCheckedChange = onOverCapacityAcknowledgedChange
                                    )
                                    Text(
                                        text = p10Label(isHindi, "क्षमता से अधिक जोड़ने की पुष्टि करें", "Confirm over-capacity assignment"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textPrimary
                                    )
                                }
                            }
                        }
                    }

                    if (pickedRoute.stops.isNotEmpty()) {
                        Text(
                            text = p10Label(isHindi, "स्टॉप चुनें", "Select Stop"),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                            verticalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            pickedRoute.stops.forEach { st ->
                                val stopFee = pickedRoute.effectiveFeeFor(
                                    stopId = st.stopId,
                                    stopName = st.stopName,
                                    tripType = selectedTripType
                                )
                                val isSel = (selectedStopId.isNotBlank() && st.stopId == selectedStopId) ||
                                    selectedStopName.equals(st.stopName, ignoreCase = true)
                                GlassChip(
                                    label = "${st.stopName} (₹$stopFee)",
                                    selected = isSel,
                                    onClick = { onSelectStop(pickedRoute, st) }
                                )
                            }
                        }
                    }
                }

                Text(
                    text = p10Label(isHindi, "यात्रा प्रकार", "Trip Type"),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    TransportTripType.entries.forEach { trip ->
                        GlassChip(
                            label = if (isHindi) trip.labelHi else trip.labelEn,
                            selected = selectedTripType == trip,
                            onClick = { onSelectTripType(trip) },
                            modifier = Modifier.testTag("register_trip_${trip.wireValue}")
                        )
                    }
                }

                Text(
                    text = p10Label(isHindi, "शुरुआती महीना (Start Month)", "Start Month *"),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    chargedMonths.forEach { m ->
                        GlassChip(
                            label = m,
                            selected = selectedStartMonth.equals(m, ignoreCase = true),
                            onClick = { onSelectStartMonth(m) }
                        )
                    }
                }

                Text(
                    text = p10Label(isHindi, "समाप्ति महीना (वैकल्पिक)", "End Month (Optional)"),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    GlassChip(
                        label = p10Label(isHindi, "पूरा सत्र", "Full Session"),
                        selected = selectedEndMonth.isBlank(),
                        onClick = { onSelectEndMonth("") }
                    )
                    chargedMonths.forEach { m ->
                        GlassChip(
                            label = m,
                            selected = selectedEndMonth.equals(m, ignoreCase = true),
                            onClick = { onSelectEndMonth(m) }
                        )
                    }
                }

                if (pickedRoute != null) {
                    val computedFee = pickedRoute.effectiveFeeFor(
                        stopId = selectedStopId,
                        stopName = selectedStopName,
                        tripType = selectedTripType
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = p10Label(
                                    isHindi,
                                    "स्वचालित फीस: ₹$computedFee/माह",
                                    "Route/Stop Rate: ₹$computedFee/mo"
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.primaryAccent
                            )
                            Text(
                                text = p10Label(isHindi, "व्यक्तिगत शुल्क बदलें (Override)", "Override Amount Manually"),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary
                            )
                        }
                        Switch(
                            checked = feeOverridden,
                            onCheckedChange = onToggleOverride,
                            modifier = Modifier.testTag("register_transport_override_switch")
                        )
                    }
                    if (feeOverridden) {
                        GlassButton(
                            text = p10Label(isHindi, "रूट फीस (₹$computedFee) पर रीसेट करें", "Reset to Route Fee (₹$computedFee)"),
                            variant = GlassButtonVariant.Secondary,
                            onClick = onResetToRouteFee,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("register_transport_reset_fee_btn")
                        )
                    }
                }
            }

            GlassTextField(
                value = routeDisplayFallback,
                onValueChange = onRouteDisplayFallbackChange,
                label = "Route / Stop Label",
                singleLine = true,
                modifier = Modifier.testTag("register_dialog_route_input")
            )
            GlassTextField(
                value = amountText,
                onValueChange = {
                    val digits = it.filter { ch -> ch.isDigit() }
                    onAmountTextChange(digits)
                    if (!feeOverridden && routes.isNotEmpty()) {
                        onToggleOverride(true)
                    }
                },
                label = "Monthly Rs. *",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.testTag("register_dialog_transport_amount_input")
            )
            if (feeOverridden) {
                GlassTextField(
                    value = overrideRemark,
                    onValueChange = onOverrideRemarkChange,
                    label = "Override Remark *",
                    placeholder = "e.g., Sibling discount / half-route concession",
                    singleLine = true,
                    modifier = Modifier.testTag("register_transport_override_remark_input")
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StudentClassSectionChangeDialog(
    viewModel: SchoolViewModel,
    student: StudentEntity,
    availableClasses: List<String>,
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    var selectedClass by remember { mutableStateOf(student.className) }
    var selectedSection by remember { mutableStateOf(student.section.ifBlank { "A" }) }
    var rollNoText by remember { mutableStateOf(student.rollNo.toString()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(selectedClass, selectedSection) {
        if (!selectedClass.equals(student.className, ignoreCase = true) ||
            !selectedSection.equals(student.section, ignoreCase = true)
        ) {
            val nextRoll = viewModel.suggestRollNo(
                schoolId = student.schoolId,
                session = student.session,
                className = selectedClass,
                section = selectedSection
            )
            rollNoText = nextRoll.toString()
        }
    }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = "Change Class & Section",
        subtitle = "${student.name} • Current: Class ${student.className}-${student.section} (Roll ${student.rollNo})",
        confirmLabel = "Update Class / Section",
        onConfirm = {
            viewModel.changeStudentClassAndSection(
                student = student,
                newClassName = selectedClass,
                newSection = selectedSection,
                newRollNo = rollNoText.toIntOrNull() ?: student.rollNo
            ) { ok, err ->
                if (ok) onDismiss() else errorMsg = err
            }
        },
        dismissLabel = "Cancel",
        onDismiss = onDismiss
    ) {
        if (!errorMsg.isNullOrBlank()) {
            Text(errorMsg!!, color = colors.negativeAmount, style = MaterialTheme.typography.bodySmall)
        }
        Text("New Class:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            availableClasses.forEach { cls ->
                GlassChip(
                    label = cls,
                    selected = selectedClass.equals(cls, ignoreCase = true),
                    onClick = { selectedClass = cls }
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm), modifier = Modifier.fillMaxWidth()) {
            Box(modifier = Modifier.weight(1f)) {
                GlassTextField(
                    value = selectedSection,
                    onValueChange = { selectedSection = it.uppercase() },
                    label = "New Section",
                    singleLine = true
                )
            }
            Box(modifier = Modifier.weight(1f)) {
                GlassTextField(
                    value = rollNoText,
                    onValueChange = { rollNoText = it.filter { ch -> ch.isDigit() } },
                    label = "New Roll No.",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
            }
        }
    }
}

@Composable
internal fun StudentStatusChangeDialog(
    viewModel: SchoolViewModel,
    student: StudentEntity,
    onUpgradePlan: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val uiState = viewModel.uiState.value
    val isHindi = uiState.phase10HindiLabels
    val schoolDocId = uiState.activeSchoolDocId
    val stuDocId = uiState.studentDocIdFor(student.id)
    val tcIndex = remember(uiState.schoolCertificates) {
        com.example.domain.StudentLifecycle.buildTcIssuedIndex(uiState.schoolCertificates)
    }
    val isCurrentlyActive = com.example.domain.StudentLifecycle.isActive(
        student = student,
        studentDocId = stuDocId,
        tcIndex = tcIndex,
        schoolDocId = schoolDocId
    )
    var planLimitError by remember { mutableStateOf<String?>(null) }

    if (isCurrentlyActive) {
        LaunchedEffect(stuDocId, schoolDocId) {
            if (stuDocId.isNotBlank()) {
                viewModel.loadStudentDocumentsForStudent(stuDocId, schoolDocId)
                viewModel.loadLibraryLoansForLeavingCheckIfNeeded(schoolDocId)
            }
        }
        val todayIso = remember { LeaveSubDateUtils.todayIso() }
        val activePickups = uiState.authorizedPickups.count {
            it.schoolId == schoolDocId && it.studentId == stuDocId && it.active
        }
        val openPasses = uiState.gatePasses.count {
            it.schoolId == schoolDocId && it.studentId == stuDocId && !it.isCancelled && it.dateIso >= todayIso
        }
        val originalsToReturn = uiState.originalDocumentsToReturnForStudent(stuDocId, schoolDocId)
        val libraryClearance = uiState.libraryClearanceForStudent(stuDocId, schoolDocId)
        LeaveSchoolConfirmDialog(
            student = student,
            issueTc = false,
            initialDateIso = student.leftDate.ifBlank { todayIso },
            initialReason = student.leftReason,
            activePickupsCount = activePickups,
            openGatePassesCount = openPasses,
            originalDocumentsToReturn = originalsToReturn,
            libraryClearance = libraryClearance,
            isHindi = isHindi,
            onConfirm = { dateIso, reason ->
                viewModel.executeAtomicStudentLeave(
                    student = student,
                    leftDateIso = dateIso,
                    leftReason = reason,
                    issueTc = false
                ) { ok, _, _ ->
                    if (ok) onDismiss()
                }
            },
            onDismiss = onDismiss
        )
    } else {
        val availableSessions = remember(uiState.allStudents, uiState.filter.session) {
            (listOf(uiState.filter.session) + uiState.allStudents.map { it.session })
                .filter { it.isNotBlank() }
                .distinct()
        }
        ReadmitStudentDialog(
            student = student,
            availableSessions = availableSessions,
            availableClasses = uiState.activeSchoolClassNames,
            defaultSession = uiState.filter.session,
            isHindi = isHindi,
            planLimitBlockedMessage = planLimitError,
            onUpgradePlan = onUpgradePlan,
            onConfirm = { targetSession, targetClass, targetSec, reason ->
                viewModel.readmitLeftStudent(
                    student = student,
                    targetSession = targetSession,
                    targetClassName = targetClass,
                    targetSection = targetSec,
                    reason = reason,
                    onPlanLimitBlocked = { blockedMsg -> planLimitError = blockedMsg }
                ) { ok, _ ->
                    if (ok) onDismiss()
                }
            },
            onDismiss = onDismiss
        )
    }
}

@Composable
internal fun SiblingLinkDialog(
    viewModel: SchoolViewModel,
    primaryStudent: StudentEntity,
    allSchoolStudents: List<StudentEntity>,
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    var search by remember { mutableStateOf(primaryStudent.fatherName.ifBlank { primaryStudent.mobile }) }
    val selectedSiblingIds = remember {
        mutableStateListOf<Long>().apply {
            if (primaryStudent.siblingGroupId.isNotBlank()) {
                allSchoolStudents
                    .filter { it.id != primaryStudent.id && it.siblingGroupId.equals(primaryStudent.siblingGroupId, ignoreCase = true) }
                    .forEach { add(it.id) }
            }
        }
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val candidates = remember(allSchoolStudents, primaryStudent.id, search) {
        val q = search.trim().lowercase()
        allSchoolStudents
            .filter { it.id != primaryStudent.id }
            .filter {
                q.isBlank() ||
                    it.name.lowercase().contains(q) ||
                    it.fatherName.lowercase().contains(q) ||
                    it.motherName.lowercase().contains(q) ||
                    it.mobile.lowercase().contains(q) ||
                    it.admNo.lowercase().contains(q)
            }
            .take(30)
    }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = "Link Siblings",
        subtitle = primaryStudent.name,
        confirmLabel = "Link Selected (${selectedSiblingIds.size})",
        onConfirm = {
            viewModel.linkStudentsAsSiblings(primaryStudent, selectedSiblingIds.toList()) { ok, err ->
                if (ok) onDismiss() else errorMsg = err
            }
        },
        dismissLabel = "Cancel",
        onDismiss = onDismiss
    ) {
        if (!errorMsg.isNullOrBlank()) {
            Text(errorMsg!!, color = colors.negativeAmount, style = MaterialTheme.typography.bodySmall)
        }
        GlassTextField(
            value = search,
            onValueChange = { search = it },
            label = "Search by father name, mobile, student name",
            leadingIcon = Icons.Default.Search,
            singleLine = true
        )
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            candidates.forEach { cand ->
                val checked = cand.id in selectedSiblingIds
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable {
                            if (checked) selectedSiblingIds.remove(cand.id) else selectedSiblingIds.add(cand.id)
                        }
                        .padding(vertical = spacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = {
                            if (checked) selectedSiblingIds.remove(cand.id) else selectedSiblingIds.add(cand.id)
                        }
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "${cand.name} (${cand.className}-${cand.section}, Adm ${cand.admNo})",
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textPrimary
                        )
                        Text(
                            "Father: ${cand.fatherName.ifBlank { "—" }} • Mob: ${cand.mobile.ifBlank { "—" }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary
                        )
                    }
                }
            }
        }
        if (primaryStudent.siblingGroupId.isNotBlank()) {
            GlassButton(
                text = "Unlink ${primaryStudent.name} from family group",
                variant = GlassButtonVariant.Text,
                isDestructive = true,
                onClick = {
                    viewModel.unlinkStudentFromSiblings(primaryStudent) { ok, err ->
                        if (ok) onDismiss() else errorMsg = err
                    }
                }
            )
        }
    }
}
