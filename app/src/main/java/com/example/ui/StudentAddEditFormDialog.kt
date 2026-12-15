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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.StudentEntity
import com.example.domain.LeaveSubDateUtils
import com.example.domain.TransportEngine
import com.example.domain.TransportTripType
import com.example.ui.design.Avatar
import com.example.ui.design.ConfigureModalDialogWindow
import com.example.ui.design.DesignTokens
import com.example.ui.design.FloatingActionBar
import com.example.ui.design.FormField
import com.example.ui.design.InfoCard
import com.example.ui.design.LocalAppFeedbackHost
import com.example.ui.design.SecondaryButton
import com.example.ui.design.SectionHeader
import com.example.ui.design.StatusTone
import com.example.ui.design.TextActionButton
import com.example.ui.design.focusFirstInvalidField
import com.example.ui.design.semanticColorsFor
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone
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
                val encoded = ImageUtils.encodeUriToBase64Under150Kb(context, uri)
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
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        ConfigureModalDialogWindow()

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(DesignTokens.Spacing.lg),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(DesignTokens.Radius.dialog),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = DesignTokens.Elevation.dialog,
                shadowElevation = DesignTokens.Elevation.dialog,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .heightIn(max = maxHeight)
                    .testTag("student_add_edit_dialog_surface")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Header row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = DesignTokens.Spacing.lg,
                                end = DesignTokens.Spacing.sm,
                                top = DesignTokens.Spacing.md,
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
                                overflow = TextOverflow.Ellipsis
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
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                            modifier = Modifier.testTag("register_dialog_scroll_divider")
                        )
                    }

                    // Scrollable grouped form sections
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(scrollState)
                            .padding(horizontal = DesignTokens.Spacing.lg, vertical = DesignTokens.Spacing.md),
                        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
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
                            Surface(
                                shape = RoundedCornerShape(DesignTokens.Radius.button),
                                color = errorColors.container,
                                border = BorderStroke(1.dp, errorColors.border),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("register_dialog_error_banner")
                            ) {
                                Text(
                                    text = errorMsg.orEmpty(),
                                    color = errorColors.content,
                                    style = DesignTokens.Type.scaledTextStyle(
                                        MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                        isHindi = isHindi
                                    ),
                                    modifier = Modifier.padding(DesignTokens.Spacing.md)
                                )
                            }
                        }

                        // Section 1: Photo & Basic Details
                        InfoCard {
                            SectionHeader(
                                title = p10Label(isHindi, "बुनियादी विवरण व कक्षा", "Basic & Class Details"),
                                isHindi = isHindi
                            )

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Avatar(
                                    name = name.ifBlank { "S" },
                                    photoBase64 = photoBase64,
                                    size = 64.dp,
                                    contentDescription = p10Label(isHindi, "छात्र फ़ोटो", "Student photo")
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)) {
                                    SecondaryButton(
                                        text = if (photoBase64.isBlank()) {
                                            p10Label(isHindi, "फ़ोटो चुनें", "Choose Photo")
                                        } else {
                                            p10Label(isHindi, "फ़ोटो बदलें", "Change Photo")
                                        },
                                        isHindi = isHindi,
                                        onClick = {
                                            photoPickerLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        }
                                    )
                                    if (photoBase64.isNotBlank()) {
                                        TextActionButton(
                                            text = p10Label(isHindi, "फ़ोटो हटाएँ", "Remove Photo"),
                                            isHindi = isHindi,
                                            onClick = { photoBase64 = "" }
                                        )
                                    }
                                }
                            }

                            FormField(
                                value = name,
                                onValueChange = {
                                    name = it
                                    if (nameError != null && it.isNotBlank()) nameError = null
                                },
                                label = p10Label(isHindi, "छात्र का पूरा नाम *", "Student Full Name *"),
                                errorText = nameError,
                                singleLine = true,
                                focusRequester = nameFocus,
                                fieldTestTag = "register_dialog_name_input",
                                isHindi = isHindi
                            )

                            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                                if (tight) {
                                    Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)) {
                                        FormField(
                                            value = admNo,
                                            onValueChange = {
                                                admNo = it
                                                if (admNoError != null && it.isNotBlank()) admNoError = null
                                            },
                                            label = p10Label(isHindi, "प्रवेश संख्या *", "Admission No. *"),
                                            errorText = admNoError,
                                            singleLine = true,
                                            focusRequester = admNoFocus,
                                            fieldTestTag = "register_dialog_admno_input",
                                            isHindi = isHindi
                                        )
                                        FormField(
                                            value = admissionDate,
                                            onValueChange = { admissionDate = it },
                                            label = p10Label(isHindi, "प्रवेश तिथि", "Admission Date"),
                                            placeholder = "YYYY-MM-DD",
                                            singleLine = true,
                                            isHindi = isHindi
                                        )
                                    }
                                } else {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Box(modifier = Modifier.weight(1f)) {
                                            FormField(
                                                value = admNo,
                                                onValueChange = {
                                                    admNo = it
                                                    if (admNoError != null && it.isNotBlank()) admNoError = null
                                                },
                                                label = p10Label(isHindi, "प्रवेश संख्या *", "Admission No. *"),
                                                errorText = admNoError,
                                                singleLine = true,
                                                focusRequester = admNoFocus,
                                                fieldTestTag = "register_dialog_admno_input",
                                                isHindi = isHindi
                                            )
                                        }
                                        Box(modifier = Modifier.weight(1f)) {
                                            FormField(
                                                value = admissionDate,
                                                onValueChange = { admissionDate = it },
                                                label = p10Label(isHindi, "प्रवेश तिथि", "Admission Date"),
                                                placeholder = "YYYY-MM-DD",
                                                singleLine = true,
                                                isHindi = isHindi
                                            )
                                        }
                                    }
                                }
                            }

                            Text(
                                text = p10Label(isHindi, "कक्षा चुनें *", "Class *"),
                                style = DesignTokens.Type.scaledTextStyle(
                                    MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    isHindi = isHindi
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs),
                                verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)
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
                                    Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Box(modifier = Modifier.weight(1f)) {
                                                FormField(
                                                    value = section,
                                                    onValueChange = {
                                                        section = it.uppercase()
                                                        if (sectionError != null && it.isNotBlank()) sectionError = null
                                                    },
                                                    label = p10Label(isHindi, "सेक्शन *", "Section *"),
                                                    errorText = sectionError,
                                                    singleLine = true,
                                                    focusRequester = sectionFocus,
                                                    isHindi = isHindi
                                                )
                                            }
                                            Box(modifier = Modifier.weight(1f)) {
                                                FormField(
                                                    value = rollNoText,
                                                    onValueChange = {
                                                        rollNoText = it.filter { ch -> ch.isDigit() }
                                                        if (rollError != null && rollNoText.isNotBlank()) rollError = null
                                                    },
                                                    label = p10Label(isHindi, "रोल नं. *", "Roll No. *"),
                                                    errorText = rollError,
                                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                    singleLine = true,
                                                    focusRequester = rollFocus,
                                                    isHindi = isHindi
                                                )
                                            }
                                        }
                                        FormField(
                                            value = dob,
                                            onValueChange = { dob = it },
                                            label = p10Label(isHindi, "जन्म तिथि", "Date of Birth"),
                                            placeholder = "DD/MM/YYYY",
                                            singleLine = true,
                                            isHindi = isHindi
                                        )
                                    }
                                } else {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Box(modifier = Modifier.weight(1f)) {
                                            FormField(
                                                value = section,
                                                onValueChange = {
                                                    section = it.uppercase()
                                                    if (sectionError != null && it.isNotBlank()) sectionError = null
                                                },
                                                label = p10Label(isHindi, "सेक्शन *", "Section *"),
                                                errorText = sectionError,
                                                singleLine = true,
                                                focusRequester = sectionFocus,
                                                isHindi = isHindi
                                            )
                                        }
                                        Box(modifier = Modifier.weight(1f)) {
                                            FormField(
                                                value = rollNoText,
                                                onValueChange = {
                                                    rollNoText = it.filter { ch -> ch.isDigit() }
                                                    if (rollError != null && rollNoText.isNotBlank()) rollError = null
                                                },
                                                label = p10Label(isHindi, "रोल नं. *", "Roll No. *"),
                                                errorText = rollError,
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                singleLine = true,
                                                focusRequester = rollFocus,
                                                isHindi = isHindi
                                            )
                                        }
                                        Box(modifier = Modifier.weight(1.3f)) {
                                            FormField(
                                                value = dob,
                                                onValueChange = { dob = it },
                                                label = p10Label(isHindi, "जन्म तिथि", "Date of Birth"),
                                                placeholder = "DD/MM/YYYY",
                                                singleLine = true,
                                                isHindi = isHindi
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Section 2: Parent / Guardian & Contact
                        InfoCard {
                            SectionHeader(
                                title = p10Label(isHindi, "अभिभावक, संपर्क व पता", "Parent / Guardian & Contact"),
                                isHindi = isHindi
                            )

                            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                                if (tight) {
                                    Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)) {
                                        FormField(
                                            value = fatherName,
                                            onValueChange = { fatherName = it },
                                            label = p10Label(isHindi, "पिता का नाम", "Father Name"),
                                            singleLine = true,
                                            fieldTestTag = "register_dialog_father_input",
                                            isHindi = isHindi
                                        )
                                        FormField(
                                            value = motherName,
                                            onValueChange = { motherName = it },
                                            label = p10Label(isHindi, "माता का नाम", "Mother Name"),
                                            singleLine = true,
                                            fieldTestTag = "register_dialog_mother_input",
                                            isHindi = isHindi
                                        )
                                        FormField(
                                            value = mobile,
                                            onValueChange = { mobile = it },
                                            label = p10Label(isHindi, "अभिभावक मोबाइल", "Guardian Mobile"),
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                            singleLine = true,
                                            fieldTestTag = "register_dialog_mobile_input",
                                            isHindi = isHindi
                                        )
                                        FormField(
                                            value = secondMobile,
                                            onValueChange = { secondMobile = it },
                                            label = p10Label(isHindi, "वैकल्पिक मोबाइल", "Second Mobile"),
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                            singleLine = true,
                                            fieldTestTag = "register_dialog_second_mobile_input",
                                            isHindi = isHindi
                                        )
                                    }
                                } else {
                                    Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Box(modifier = Modifier.weight(1f)) {
                                                FormField(
                                                    value = fatherName,
                                                    onValueChange = { fatherName = it },
                                                    label = p10Label(isHindi, "पिता का नाम", "Father Name"),
                                                    singleLine = true,
                                                    fieldTestTag = "register_dialog_father_input",
                                                    isHindi = isHindi
                                                )
                                            }
                                            Box(modifier = Modifier.weight(1f)) {
                                                FormField(
                                                    value = motherName,
                                                    onValueChange = { motherName = it },
                                                    label = p10Label(isHindi, "माता का नाम", "Mother Name"),
                                                    singleLine = true,
                                                    fieldTestTag = "register_dialog_mother_input",
                                                    isHindi = isHindi
                                                )
                                            }
                                        }
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Box(modifier = Modifier.weight(1f)) {
                                                FormField(
                                                    value = mobile,
                                                    onValueChange = { mobile = it },
                                                    label = p10Label(isHindi, "अभिभावक मोबाइल", "Guardian Mobile"),
                                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                                    singleLine = true,
                                                    fieldTestTag = "register_dialog_mobile_input",
                                                    isHindi = isHindi
                                                )
                                            }
                                            Box(modifier = Modifier.weight(1f)) {
                                                FormField(
                                                    value = secondMobile,
                                                    onValueChange = { secondMobile = it },
                                                    label = p10Label(isHindi, "वैकल्पिक मोबाइल", "Second Mobile"),
                                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                                    singleLine = true,
                                                    fieldTestTag = "register_dialog_second_mobile_input",
                                                    isHindi = isHindi
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            FormField(
                                value = address,
                                onValueChange = { address = it },
                                label = p10Label(isHindi, "निवास का पता", "Residential Address"),
                                singleLine = false,
                                maxLines = 2,
                                isHindi = isHindi
                            )

                            FormField(
                                value = previousSchool,
                                onValueChange = { previousSchool = it },
                                label = p10Label(isHindi, "पिछला स्कूल", "Previous School"),
                                singleLine = true,
                                isHindi = isHindi
                            )

                            FormField(
                                value = siblingGroupId,
                                onValueChange = { siblingGroupId = it },
                                label = p10Label(isHindi, "भाई-बहन फ़ैमिली कोड (वैकल्पिक)", "Sibling Family Code (optional)"),
                                placeholder = p10Label(
                                    isHindi,
                                    "उदा. FAM-SHARMA या Siblings बटन से लिंक करें",
                                    "e.g., FAM-SHARMA or link via Siblings button"
                                ),
                                singleLine = true,
                                isHindi = isHindi
                            )
                        }

                        // Section 3: School Transport
                        val schoolRoutes = remember(uiState.transportRoutes, uiState.activeSchoolDocId) {
                            uiState.transportRoutes.filter { it.schoolId == uiState.activeSchoolDocId && it.active }
                        }
                        val pickedRoute = remember(schoolRoutes, transportRouteId) {
                            schoolRoutes.firstOrNull { it.id == transportRouteId }
                        }

                        InfoCard {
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
                                        "${rt.routeName} - ${firstStop!!.stopName}"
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

                        // Section 4: DPDP Consents & Documents (new admission)
                        if (existingStudent == null) {
                            val admissionRequiredDocs = remember(uiState.documentTypesBySchool, uiState.activeSchoolDocId, className, usesTransport) {
                                uiState.documentTypesForSchool(uiState.activeSchoolDocId)
                                    .filter { it.active && it.required }
                                    .map { it.name }
                            }
                            if (admissionConsentPurposes.isNotEmpty() || admissionRequiredDocs.isNotEmpty()) {
                                InfoCard {
                                    SectionHeader(
                                        title = p10Label(isHindi, "सहमति व दस्तावेज़ (DPDP)", "DPDP Consents & Documents"),
                                        isHindi = isHindi
                                    )
                                    if (admissionConsentPurposes.isNotEmpty()) {
                                        Text(
                                            text = if (admissionPrivacyProfile.requireConsentBeforeAdmissionComplete) {
                                                if (isHindi) "आवश्यक चिह्नित सहमतियाँ प्रवेश के लिए अनिवार्य हैं।"
                                                else "Purposes marked Required must be checked before saving."
                                            } else {
                                                if (isHindi) "वैकल्पिक — आप अभी या बाद में छात्र प्रोफ़ाइल से सहमति दर्ज कर सकते हैं।"
                                                else "Optional (non-blocking) — you can mark consents now or later on Student Profile."
                                            },
                                            style = DesignTokens.Type.scaledTextStyle(
                                                MaterialTheme.typography.bodySmall,
                                                isHindi = isHindi
                                            ),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        admissionConsentPurposes.forEach { purpose ->
                                            val isChecked = purpose.key in checkedAdmissionConsentKeys
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = DesignTokens.Spacing.minTouchTarget),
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
                                                        if (purpose.requiredForAdmission) {
                                                            if (isHindi) " *" else " (Required)"
                                                        } else {
                                                            ""
                                                        },
                                                    style = DesignTokens.Type.scaledTextStyle(
                                                        MaterialTheme.typography.bodySmall,
                                                        isHindi = isHindi
                                                    ),
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                    }
                                    if (admissionRequiredDocs.isNotEmpty()) {
                                        StatusMessageBox(
                                            tone = StatusMessageTone.INFO,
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
                                                .padding(top = DesignTokens.Spacing.xs)
                                                .testTag("admission_documents_checklist_preview")
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Floating action bar at bottom of form (fixed outside scroll, 16dp safe spacing)
                    FloatingActionBar(
                        primaryLabel = p10Label(isHindi, "छात्र सहेजें", "Save Student"),
                        onPrimaryClick = { onSubmitForm() },
                        primaryEnabled = canSaveStudent,
                        primaryIcon = Icons.Default.Check,
                        primaryTestTag = "register_dialog_save_button",
                        secondaryLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
                        onSecondaryClick = onDismiss,
                        secondaryTestTag = "register_dialog_cancel_button",
                        isHindi = isHindi,
                        applyWindowInsets = false,
                        outerPadding = DesignTokens.Spacing.lg
                    )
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
